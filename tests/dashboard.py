"""Exercise the web app in Chromium. Needs Playwright for Python."""
import functools
import os
import threading
import time
import xml.etree.ElementTree as ET
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

from playwright.sync_api import sync_playwright

root = Path(__file__).resolve().parents[1]
handler = functools.partial(SimpleHTTPRequestHandler, directory=root.parent)
server = ThreadingHTTPServer(("127.0.0.1", 0), handler)
threading.Thread(target=server.serve_forever, daemon=True).start()
origin = f"http://127.0.0.1:{server.server_port}"
url = f"{origin}/{root.name}/"

FAKE_GPS = """Object.defineProperty(navigator, 'geolocation', {value: {
    watchPosition(ok, error) { window.fix = ok; window.failure = error; return 1; },
    clearWatch() { window.fix = null; }
}})"""


def send(page, lat, lon, speed, accuracy=5, heading=90, at="Date.now()"):
    page.evaluate(f"""fix({{timestamp: {at}, coords: {{latitude: {lat}, longitude: {lon},
        accuracy: {accuracy}, speed: {speed}, altitude: 110, heading: {heading}}}}})""")


def until(page, script):
    """Polls in real time: the page clock is faked, but IndexedDB and history are not."""
    for _ in range(100):
        if page.evaluate(script):
            return
        time.sleep(0.05)
    raise AssertionError(f"Never true: {script}")


def hold_stop(page):
    box = page.locator("#cta").bounding_box()
    page.mouse.move(box["x"] + box["width"] / 2, box["y"] + box["height"] / 2)
    page.mouse.down()
    page.clock.run_for(900)
    page.mouse.up()


with sync_playwright() as playwright:
    browser = playwright.chromium.launch(executable_path=os.getenv("CHROME_BINARY"))
    context = browser.new_context(viewport={"width": 412, "height": 850})
    page = context.new_page()
    errors, outside = [], []
    page.on("pageerror", lambda error: errors.append(str(error)))
    page.on("request", lambda r: outside.append(r.url) if not r.url.startswith(origin) else None)
    page.add_init_script(FAKE_GPS)
    page.clock.install()
    page.goto(url)
    page.clock.run_for(1000)
    go = page.locator("#go")
    assert not page.locator("#last").is_visible() and not page.locator("#pin-row").is_visible()
    assert not page.locator("#cta").is_visible()

    # Live speed reaches the dial quickly, no GPS-interval lag
    go.click()
    send(page, 31.5, 74.0, 20)
    page.clock.run_for(600)
    assert page.locator("#speed").text_content() == "72", page.locator("#speed").text_content()
    assert "GPS" in page.locator("#status-text").text_content()

    # Units
    page.clock.run_for(600)
    page.locator("#unit").click()
    page.clock.run_for(600)
    assert page.locator("#speed").text_content() == "45"
    page.locator("#unit").click()
    page.locator("#unit").click()
    page.clock.run_for(600)
    assert page.locator("#unit-label").text_content() == "km/h"

    # Distance: 22 m north
    send(page, 31.5002, 74.0, 22)
    page.clock.run_for(600)
    assert page.locator("#stat-dist").text_content() == "0.02"

    # GPS pill opens the details panel
    page.locator("#status").click()
    page.clock.run_for(600)
    assert "open" in page.locator("#gps-sheet").get_attribute("class")
    grid = page.locator("#gps-grid").text_content()
    assert "Accuracy" in grid and "±5" in grid and "31.50020" in grid, grid
    page.keyboard.press("Escape")
    until(page, "!document.querySelector('.sheet.open')")
    page.clock.run_for(600)

    # A vague fix does not keep an old speed alive: it clears after 15 s
    send(page, 31.5004, 74.0, 25, accuracy=90)
    page.clock.run_for(16000)
    assert page.locator("#speed").text_content() == "0", page.locator("#speed").text_content()
    # Vague fixes still coming in read as a weak signal; silence means lost
    assert page.locator("#status-text").text_content() == "Weak signal"
    page.clock.run_for(16000)
    assert page.locator("#status-text").text_content() == "Signal lost"

    # Hold to stop, then restart at once: the dial must stay open
    hold_stop(page)
    assert "tracking" not in page.locator("body").get_attribute("class")
    until(page, "document.getElementById('note').textContent.includes('Too short to save')")
    page.clock.run_for(700)
    go.evaluate("e => e.click()")
    page.clock.run_for(4000)
    assert "live" in page.locator("#meter").get_attribute("class")

    # Auto pause: 20 s of driving at 20 m/s, 60 s standing, 10 s of driving
    lat = 31.5
    t0 = page.evaluate("Date.now()")
    for second in range(91):
        moving = second <= 20 or second > 80
        lat += 20 / 111195 if moving and second else 0
        send(page, lat, 74.0, 20 if moving else 0, at=t0 + second * 1000)
        if second == 60:
            assert "paused" in page.locator("body").get_attribute("class")
            assert page.locator("#cta-time").text_content() == "00:20"
        page.clock.run_for(1000)
    assert page.locator("#cta-time").text_content() == "00:30"
    assert page.locator("#stat-dist").text_content() == "0.60"
    assert page.locator("#stat-avg").text_content() == "72"

    # Stopping saves the trip and opens it
    hold_stop(page)
    until(page, "document.getElementById('trip').classList.contains('open')")
    page.clock.run_for(600)
    stats = page.locator("#trip-stats").text_content()
    assert "0.60" in stats and "00:30" in stats and "01:3" in stats, stats
    assert page.locator("#trip-route polyline").count() >= 1
    gpx = page.evaluate("""async () => {
        let blob; const make = URL.createObjectURL; URL.createObjectURL = b => { blob = b; return make(b); };
        document.getElementById('trip-export').click(); URL.createObjectURL = make; return blob.text(); }""")
    root_tag = ET.fromstring(gpx)
    points = root_tag.findall(".//{http://www.topografix.com/GPX/1/1}trkpt")
    assert len(points) >= 30 and points[0].get("lat") == "31.5", len(points)

    # Rename, then find it in the list after a reload
    page.locator("#trip-name").fill("Home <b> & work")
    page.keyboard.press("Enter")
    page.keyboard.press("Escape")
    until(page, "!document.querySelector('.page.open')")
    page.reload()
    page.clock.run_for(1000)
    until(page, "document.getElementById('last').textContent.includes('Home <b> & work')")
    page.locator("#open-history").click()
    page.clock.run_for(600)
    assert "1 trip · 0.60 km" in page.locator("#history-sum").text_content()

    # Delete needs a second tap
    page.locator(".trip").click()
    until(page, "document.getElementById('trip').classList.contains('open')")
    page.clock.run_for(600)
    page.locator("#trip-delete").click()
    page.locator("#trip-delete").click()
    until(page, "document.querySelector('.empty') && !document.getElementById('trip').classList.contains('open')")
    page.clock.run_for(600)
    page.locator("#history [data-back]").click()
    until(page, "!document.querySelector('.page.open')")
    page.clock.run_for(600)

    # A trip cut short by a closed page is recovered on the next launch
    go.click()
    lat = 31.5
    for _ in range(25):
        lat += 20 / 111195
        send(page, lat, 74.0, 20)
        page.clock.run_for(1000)
    until(page, """new Promise(ok => { const r = indexedDB.open('velox'); r.onsuccess = () => {
        const q = r.result.transaction('points').objectStore('points').get('draft');
        q.onsuccess = () => { r.result.close(); ok(!!q.result); }; }; })""")
    page.reload()
    page.clock.run_for(1000)
    until(page, "document.getElementById('note').textContent.includes('cut short')")
    until(page, "document.getElementById('last').textContent.includes('Last trip')")

    # Denied permission
    go.click()
    page.clock.run_for(300)
    page.evaluate("failure({code: 1})")
    assert "Location is blocked" in page.locator("#note").text_content()
    assert "tracking" not in page.locator("body").get_attribute("class")
    page.clock.run_for(4000)

    # Settings persist
    page.locator("#open-settings").click()
    page.locator('[data-setting="theme"] [data-v="light"]').click()
    page.locator('[data-setting="font"] [data-v="system"]').click()
    page.reload()
    page.clock.run_for(500)
    assert page.locator("html").get_attribute("data-theme") == "light"
    assert page.locator("html").get_attribute("data-font") == "system"

    # Nothing overlaps or leaves the screen while driving, upright or sideways
    go.click()
    page.clock.run_for(3000)
    send(page, 31.5, 74.0, 60)
    page.clock.run_for(1500)
    assert page.locator("#speed").text_content() == "216"
    time.sleep(1)  # CSS transitions run in real time
    # The Android app reports the space of its hidden status and gesture bars
    page.set_viewport_size({"width": 412, "height": 915})
    page.evaluate("veloxInsets(50, 0, 24, 0)")
    page.clock.run_for(100)
    assert page.locator(".top").bounding_box()["y"] >= 58
    note = page.locator("#note").bounding_box()
    assert note["y"] + note["height"] <= 915 - 24
    page.evaluate("veloxInsets(0, 0, 0, 0)")
    for width, height in [(320, 568), (360, 640), (393, 851), (412, 915), (768, 1024), (1024, 850), (568, 320), (740, 360), (915, 412)]:
        page.set_viewport_size({"width": width, "height": height})
        page.clock.run_for(100)
        problem = page.evaluate("""() => {
            // Widest stop button: paused, over an hour in
            document.body.classList.add('paused'); document.getElementById('cta-time').textContent = '4:44:44';
            const cta = document.getElementById('cta'), inner = [...cta.children].reduce((w, c) => w + c.getBoundingClientRect().width, 0);
            const room = cta.clientWidth - 2 * parseFloat(getComputedStyle(cta).paddingLeft) - inner;
            if (room < 10) return 'stop button is too tight: ' + room;
            const box = s => document.querySelector(s).getBoundingClientRect();
            const boxes = ['.top', '#meter', '.panel', '#note'].map(s => [s, box(s)]);
            for (const [s, r] of boxes) if (r.left < -1 || r.top < -1 || r.right > innerWidth + 1 || r.bottom > innerHeight + 1) return s + ' leaves the screen ' + [r.left, r.top, r.right, r.bottom];
            for (const [s, a] of boxes) for (const [t, b] of boxes)
                if (s < t && a.left < b.right - 1 && b.left < a.right - 1 && a.top < b.bottom - 1 && b.top < a.bottom - 1) return s + ' overlaps ' + t;
            return document.documentElement.scrollWidth > innerWidth ? 'scrolls sideways' : box('#meter').width < 200 ? 'tiny dial' : '';
        }""")
        assert not problem, (width, height, problem)
    assert not outside, outside
    assert not errors, errors
    context.close()

    # Offline reload after the first visit
    context = browser.new_context(viewport={"width": 412, "height": 850})
    page = context.new_page()
    page.goto(url)
    page.evaluate("navigator.serviceWorker.ready")
    page.wait_for_function("Boolean(navigator.serviceWorker.controller)")
    context.set_offline(True)
    page.reload()
    assert page.locator("#go").text_content() == "Start"
    browser.close()
server.shutdown()
print("Speed, units, GPS panel, signal loss, auto pause, trip save, GPX, rename, delete, recovery, denial, settings, layout and offline passed.")
