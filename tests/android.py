"""Exercise the APK on a booted Android emulator: python3 tests/android.py drive|upgrade|looks|safety
The source checks need no emulator: python3 tests/android.py rules"""
import math
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

APK, OLD = "build/android/velox-universal.apk", "build/old/velox-universal.apk"
package = "com.hassanahmad.velox.preview"
SOURCES = "android/app/src/main/kotlin/com/hassanahmad/velox/"
DRIVE = ("Start", "Hold to stop", "HUD mode", "Velox")  # what only the drive screen shows


def adb(*args, timeout=40):
    return subprocess.run(["adb", *args], capture_output=True, text=True, timeout=timeout, check=True).stdout


def nodes():
    path = "/data/local/tmp/velox-window.xml"
    adb("shell", "uiautomator", "dump", path)
    found = []
    for node in ET.fromstring(adb("shell", "cat", path)).iter("node"):
        value = " | ".join(filter(None, [node.get("text"), node.get("content-desc")]))
        if value:
            found.append((value, [int(n) for n in re.findall(r"\d+", node.get("bounds"))]))
    return found


def wait_for(label, exact=False, seconds=60):
    deadline = time.monotonic() + seconds
    seen = []
    while time.monotonic() < deadline:
        try:
            seen = nodes()
            for value, bounds in seen:
                if label.lower() in ([v.lower() for v in value.split(" | ")] if exact else value.lower()):
                    return bounds
        except (ET.ParseError, subprocess.SubprocessError):
            pass
        time.sleep(.5)
    shot("missing")
    raise AssertionError(f"Missing {label!r} on Android. Last screen: {[v for v, _ in seen]}\n{crashes()}")


def visible(*labels):
    """Which of these whole labels are on screen."""
    for attempt in range(5):
        try:
            return {v for value, _ in nodes() for v in value.split(" | ")} & set(labels)
        except (ET.ParseError, subprocess.SubprocessError):
            if attempt == 4:
                raise
            time.sleep(.5)


def crashes():
    return adb("logcat", "-d", "-b", "crash", "-t", "60")


def centre(box):
    left, top, right, bottom = box
    return (left + right) // 2, (top + bottom) // 2


def press(x, y):
    adb("shell", "input", "tap", str(x), str(y))


def tap(label, exact=False):
    left, top, right, bottom = wait_for(label, exact)
    press((left + right) // 2, (top + bottom) // 2)
    if label in ("Drive", "Trips", "Settings"):
        time.sleep(1)  # a tab takes half a second to slide in


def swipe(x1, y1, x2, y2, ms):
    adb("shell", "input", "swipe", *map(str, (x1, y1, x2, y2, ms)))


def scroll_to(label, exact=True, low=700):
    """Scrolls a page down until the label stands clear of the edges."""
    for step in range(30):
        for value, (_, top, _, bottom) in nodes():
            if label.lower() in ([v.lower() for v in value.split(" | ")] if exact else value.lower()) and 60 < top and bottom < low:
                return
        # Down the page first, then back up
        swipe(20, *((620, 20, 380) if step < 14 else (300, 20, 640)), 500)
        time.sleep(.6)
    shot("missing")
    raise AssertionError(f"Cannot scroll to {label!r}")


def back():
    adb("shell", "input", "keyevent", "KEYCODE_BACK")
    time.sleep(.8)


def key(name):
    adb("shell", "input", "keyevent", "KEYCODE_" + name)


def install(apk):
    adb("install", "--no-incremental", "-r", apk, timeout=120)
    for permission in ("ACCESS_COARSE_LOCATION", "ACCESS_FINE_LOCATION", "POST_NOTIFICATIONS"):
        adb("shell", "pm", "grant", package, "android.permission." + permission)


def in_front(app=package):
    return any(app in line for line in adb("shell", "dumpsys", "activity", "activities").splitlines() if "ResumedActivity" in line)


def launch():
    return adb("shell", "am", "start", "-W", "-n", package + "/com.hassanahmad.velox.MainActivity")


def night(on):
    adb("shell", "cmd", "uimode", "night", "yes" if on else "no")


winding = False


def fix(step, knots):
    lat = 31.5 + .0004 * math.sin(step * .55) if winding else 31.5
    adb("emu", "geo", "fix", f"{74.01 + step * 0.0002:.4f}", f"{lat:.6f}", "130", "12", f"{knots:.0f}")
    time.sleep(1.2)


def drive(first, last, pace=30, crawl=None):
    """One fix every 19 m or so, heading east: straight at one speed in knots, or winding for the pictures.
    A crawl is a slow speed of its own, also when winding."""
    for step in range(first, last + 1):
        fix(step, crawl or (34 + 14 * math.sin(step * .8) if winding else pace))


def stand(step, seconds):
    """Stands still where that step is."""
    end = time.monotonic() + seconds
    while time.monotonic() < end:
        fix(step, 0)


def recording():
    return "isForeground=true" in adb("shell", "dumpsys", "activity", "services", package)


def shot(name):
    os.makedirs("build/screens", exist_ok=True)
    with open(f"build/screens/{name}.png", "wb") as out:
        subprocess.run(["adb", "exec-out", "screencap", "-p"], stdout=out, timeout=40, check=True)


forgiven = []


def swipe_home(app=package):
    """One swipe up from the bottom edge. True once the app has left the front.

    A swipe that Velox keeps from Android never reaches the home screen app. Now and then that app gets the swipe, starts
    going home and cancels it by itself, in any app. That is allowed for Velox once in a run, and the next swipe must work.
    """
    began = adb("shell", "date", "+%m-%d_%H:%M:%S.000").strip().replace("_", " ")
    swipe(206, 847, 206, 400, 120)
    deadline = time.monotonic() + 15  # the home screen can be slow to load, but it gets one swipe only
    while in_front(app) and time.monotonic() < deadline:
        time.sleep(1)
    if not in_front(app):
        return True
    print("Stuck in", app, "\n".join(line.strip() for line in adb("shell", "dumpsys", "window").splitlines() if re.search(r"mCurrentFocus|mFocusedApp|mTopFullscreen", line)))
    print("\n".join(line for line in adb("logcat", "-d", "-t", "1500").splitlines() if re.search(r"TouchInteraction|EdgeBack|InputMonitor|OverviewProxy|SwipeUp|WindowInsets|InsetsController|Launcher|ANR", line))[-6000:])
    log = adb("logcat", "-d", "-T", began)
    if app == package and not forgiven and "LauncherSwipeHandler" in log and "onTransitionCancelled" in log:
        forgiven.append(app)
        print("Android got this swipe and cancelled it by itself. Swiping once more")
        return swipe_home(app)
    return False


def screen():
    """Raw screencap: a 16 byte header, then RGBA."""
    return subprocess.run(["adb", "exec-out", "screencap"], capture_output=True, timeout=40, check=True).stdout


def pixel(x, y, raw=None):
    raw = raw or screen()
    at = 16 + (y * int.from_bytes(raw[:4], "little") + x) * 4
    return tuple(raw[at:at + 3])


def held(label, name, exact=False):
    """Rests a finger on a control, which must change while held. The screen at rest and while held."""
    left, top, right, bottom = box = wait_for(label, exact)
    x, y = centre(box)
    inside = [(i, j) for j in range(top, bottom, 2) for i in range(left, right, 2)]
    rest = screen()
    finger = subprocess.Popen(["adb", "shell", "input", "swipe", *map(str, (x, y, x, y, 4000))])
    deadline = time.monotonic() + 3
    answers = False
    while not answers and time.monotonic() < deadline:
        time.sleep(.3)  # also lets the change settle once the finger is down
        down = screen()
        answers = any(pixel(*at, rest) != pixel(*at, down) for at in inside)
    time.sleep(.2)
    down = screen()
    shot(name)
    finger.wait(timeout=40)
    assert answers, f"{label!r} does not answer a resting finger"
    return rest, down


def accent_share(colour, height=740):
    """How much of the screen above this height is within 12 of the colour, from one screencap."""
    raw = screen()
    width = int.from_bytes(raw[:4], "little")
    end = 16 + width * height * 4
    close = sum(all(abs(raw[at + k] - colour[k]) <= 12 for k in range(3)) for at in range(16, end, 4))
    return close / (width * height)


def tap_scale(dx):
    """Taps the Everything scale dx pixels from its hand. The page is laid out anew, and the scale must stay put."""
    scroll_to("Everything")
    x, y = centre(wait_for("Everything", True))
    press(x + dx, y)
    time.sleep(1.5)
    moved = centre(wait_for("Everything", True))[1] - y
    assert abs(moved) < 40, f"The Everything scale moved {moved} px from under the finger"


def scroll_top():
    for _ in range(4):
        swipe(206, 250, 206, 700, 200)
    time.sleep(1)


def light():
    return min(pixel(8, 700)) > 225  # the left edge, clear of cards


def notification():
    dump = adb("shell", "dumpsys", "notification", "--noredact")
    return [line.strip() for line in dump.splitlines() if re.search(
        r"pkg=com.hassanahmad|android.title=String \(\S+ km/h|[sS]hortCritical|PROMOTED", line)]


def hold_to_stop():
    left, top, right, bottom = wait_for("Hold to stop")
    x, y = (left + right) // 2, (top + bottom) // 2
    swipe(x, y, x, y, 1500)


def bar_hidden():
    """On a dark screen the clock and icons of the status bar are the only bright thing up there."""
    raw = subprocess.run(["adb", "exec-out", "screencap"], capture_output=True, timeout=40, check=True).stdout
    width = int.from_bytes(raw[:4], "little")
    return all(max(raw[16 + (y * width + x) * 4:][:3]) < 120 for y in (9, 12, 15) for x in range(300, 400))


def fresh():
    """The old app is a web page. uiautomator can lose sight of it after typing, until the app starts anew."""
    time.sleep(8)  # the page saves its settings with a delay
    adb("shell", "am", "force-stop", package)
    launch()
    time.sleep(3)


def web(label):
    for _ in range(4):
        try:
            return wait_for(label, seconds=15)
        except AssertionError:
            fresh()
    return wait_for(label)


def record(first, last, start="Start"):
    if start != "Start":
        web(start)
    tap(start, True)
    wait_for("Hold to stop")
    for _ in range(3):
        drive(first, first)
    wait_for("GPS ±")
    drive(first + 1, last)


def prepare():
    adb("shell", "wm", "size", "412x850")
    adb("shell", "wm", "density", "160")
    key("WAKEUP")
    adb("shell", "wm", "dismiss-keyguard")
    # Gesture navigation, as on current phones
    adb("shell", "cmd", "overlay", "enable-exclusive", "--category", "com.android.internal.systemui.navbar.gestural")
    # Android's own one-time "Viewing full screen" message would cover HUD mode
    adb("shell", "settings", "put", "secure", "immersive_mode_confirmations", "confirmed")
    time.sleep(4)
    # Just after booting, Android may not answer a home swipe in any app. Wait until it does in its own Settings,
    # so that a swipe that fails later is a fault of Velox, which always gets a single one.
    missed = 0
    while True:
        adb("shell", "am", "start", "-W", "-a", "android.settings.SETTINGS")
        time.sleep(3)
        if swipe_home("com.android.settings"):
            break
        missed += 1
        assert missed < 6, "Android never answers a home swipe"
    print("Home swipes Android itself missed after booting:", missed)
    adb("shell", "am", "force-stop", "com.android.settings")


def suite_drive():
    install(APK)
    # Theme System follows the phone: at launch, while open, and when it changed in the background
    night(False)
    print(launch())
    wait_for("Settings")
    time.sleep(3)
    # A page over the dial takes the touch: nothing starts from the empty Trips page
    x, y = centre(wait_for("Start", True))
    # While the opening plays, Start cannot be seen yet: a touch there only finishes the opening
    adb("shell", "am", "force-stop", package)
    adb("shell", f"am start -W -n {package}/com.hassanahmad.velox.MainActivity; input tap {x} {y}")
    time.sleep(3)
    assert not recording(), "A touch during the opening started a trip"
    tap("Trips", True)
    time.sleep(1)
    press(x, y)
    time.sleep(2)
    swipe(x - 30, y, x + 30, y, 300)
    assert not recording(), "A tap on the empty Trips page started a trip"
    assert not visible(*DRIVE), "Drive controls reachable under Trips"
    back()
    shot("0-light")
    assert light(), "System stays dark on a light phone"
    night(True)
    time.sleep(3)
    assert not light(), "System stays light after the phone turns dark"
    key("HOME")
    night(False)
    time.sleep(2)
    launch()
    time.sleep(2)
    assert light(), "System missed a change made in the background"
    night(True)
    time.sleep(2)
    shot("1-idle")
    record(0, 3)

    # The trip keeps recording while another app is in front and the screen is off
    assert recording(), adb("shell", "dumpsys", "activity", "services", package)
    # Nor does holding where Stop lies end the trip
    x, y = centre(wait_for("Hold to stop"))
    tap("Trips", True)
    time.sleep(1)
    swipe(x, y, x, y, 1500)
    time.sleep(1)
    assert recording(), "A hold on the Trips page stopped the trip"
    assert not visible(*DRIVE), "Drive controls reachable under Trips"
    tap("Settings", True)
    time.sleep(1)
    assert not visible(*DRIVE), "Drive controls reachable under Settings"
    back()
    shot("2-drive")
    assert in_front()
    stuck = []
    for n in range(8):
        if n:
            launch()
            time.sleep(3)
            assert in_front()
        if not swipe_home():
            stuck.append(n)
            shot(f"stuck-after-swipe-{n}")
            key("HOME")
        time.sleep(2)
    # The same swipe in Android's own Settings, to tell a fault of Velox from one of the emulator
    control = []
    for n in range(8):
        adb("shell", "am", "start", "-W", "-a", "android.settings.SETTINGS")
        time.sleep(3)
        if not swipe_home("com.android.settings"):
            control.append(n)
            key("HOME")
        time.sleep(2)
    print("Swipes that did not leave the app:", stuck, "and Android's Settings:", control)
    assert not stuck, f"One swipe up does not leave the app: {stuck} of 8"
    shot("3-status-bar-chip")
    print("\n".join(notification()))
    assert any("km/h" in line for line in notification()), "The notification does not show the speed"
    key("SLEEP")
    drive(4, 10)
    key("WAKEUP")
    adb("shell", "wm", "dismiss-keyguard")
    launch()
    wait_for("0.19")

    # GPS details
    tap("GPS ±")
    wait_for("Update rate")
    time.sleep(2)
    shot("4-gps")
    # The sheet drags from its middle too: a short, slow pull comes back, a quick long one closes it
    x, y = centre(wait_for("Update rate", True))
    swipe(x, y, x, y + 60, 500)
    time.sleep(1)
    assert visible("Update rate"), "A short pull closes the sheet"
    swipe(x, y, x, y + 400, 200)
    time.sleep(1)
    assert not visible("Update rate"), "A quick pull from the middle of the sheet does not close it"
    tap("GPS ±")
    wait_for("Update rate")
    back()

    # HUD turns the screen sideways; back returns to the dial
    tap("HUD mode")
    wait_for("HUD speed")
    drive(10, 10)
    shot("6-hud")
    back()
    wait_for("Hold to stop")

    # Without the overlay permission, Float is a small window that opens on leaving the app
    pinned = lambda: re.search(r"[mM]ode=pinned", adb("shell", "dumpsys", "activity", "activities"))
    tap("Settings")
    scroll_to("Float")
    tap("Float", True)
    wait_for("In a small window")
    back()
    key("HOME")
    drive(10, 11)
    shot("7-small-window")
    assert pinned(), "No small window"
    launch()
    wait_for("Hold to stop")
    assert not pinned()

    # The floating pill shows over other apps only, and tapping it opens Velox
    adb("shell", "appops", "set", package, "SYSTEM_ALERT_WINDOW", "allow")
    pill = lambda: "Velox speed" in adb("shell", "dumpsys", "window", "windows")
    key("HOME")
    time.sleep(2)
    launch()
    tap("Settings")
    scroll_to("Float")
    wait_for("Over other apps")
    assert not pill()
    back()
    key("HOME")
    drive(10, 10)
    assert pill(), "No floating speed"
    shot("5-floating-speed")
    # uiautomator leaves overlay windows out, so tap where the pill starts: centred under the 24 px status bar
    press(206, 44)
    wait_for("Hold to stop")
    assert not pill()

    # Hold to stop saves the trip, opens it and ends the service; back closes the page
    hold_to_stop()
    wait_for("Tap to rename")
    assert not recording()
    time.sleep(1)
    shot("8-trip")
    assert not visible(*DRIVE), "Drive controls reachable under the trip page"
    scroll_to("Total", low=815)
    back()
    wait_for("Last trip")

    # A new name stays, also after a restart
    tap("Trips", True)
    time.sleep(1)
    shot("9-trips")
    # A double tap opens one page, so one back is back at the list
    x, y = centre(wait_for("M · "))
    adb("shell", f"input tap {x} {y}; input tap {x} {y}")
    wait_for("Tap to rename")
    back()
    wait_for("1 trip ·")
    assert not any("Tap to rename" in v for v, _ in nodes()), "A double tap on a trip leaves a page open after one back"
    tap("M · ")  # the time in the row, "11:21 AM · 1 min"
    left, top, right, bottom = wait_for("Tap to rename")
    press(right - 10, (top + bottom) // 2)
    time.sleep(1)
    adb("shell", "input", "text", "X9")
    key("ENTER")
    time.sleep(1)
    adb("shell", "am", "force-stop", package)
    launch()
    wait_for("X9")
    time.sleep(3)  # the opening takes the first touch

    # A trip cut short by the app being killed is saved on the next launch
    record(12, 19)
    adb("shell", "am", "force-stop", package)
    launch()
    wait_for("cut short")
    tap("Trips", True)
    wait_for("2 trips")

    # Deleting takes two taps
    tap("X9")
    scroll_to("Delete trip", low=815)
    tap("Delete trip", True)
    tap("Tap again to delete")
    wait_for("1 trip ·")


def suite_upgrade():
    """From the last web based version to this one: trips, names and settings come along."""
    night(True)
    install(OLD)
    launch()
    record(0, 6, "Start tracking")
    hold_to_stop()
    wait_for("Total")
    left, top, right, bottom = wait_for(" trip")
    press(right - 10, (top + bottom) // 2)
    time.sleep(1)
    adb("shell", "input", "text", "Q7")
    key("ENTER")
    time.sleep(1)
    back()
    fresh()
    record(7, 16, "Start tracking")
    hold_to_stop()
    wait_for("Total")
    fresh()
    tap("Settings")
    tap("mph")
    time.sleep(1)
    tap("Trips", True)
    time.sleep(1)
    shot("old-trips")
    miles = lambda: sorted(m for v, _ in nodes() for m in re.findall(r"\d\.\d\d(?!\d)", v))
    before = miles()
    # The app can be closed while a trip still records
    fresh()
    web("Start tracking")
    tap("Start tracking")
    wait_for("Hold to stop")
    drive(20, 27)

    install(APK)
    launch()
    wait_for("cut short")
    shot("new-drive")
    tap("Trips", True)
    wait_for("3 trips")
    wait_for("Q7")
    time.sleep(1)
    shot("new-trips")
    after = miles()
    print("Distances before and after:", before, after)
    assert len(before) == 3 and all(m in after for m in before[:-1]), "Distances changed"  # the largest is the total
    tap("Q7")
    wait_for("mph")
    stats = wait_for("Distance", True)[1]
    left, top, right, bottom = wait_for("Route of the trip")
    assert wait_for("Distance", True)[1] == stats, "The page moved when the route arrived"
    time.sleep(1)
    shot("new-trip")
    raw = screen()
    bare = pixel(left, top, raw)
    inked = [x for x in range(left, right) for y in range(top, bottom) if pixel(x, y, raw) != bare]
    first, fifth = left + (right - left) / 10, (right - left) * .8 / 5
    slices = [sum(first + n * fifth <= x < first + (n + 1) * fifth for x in inked) for n in range(5)]
    assert len(inked) > 300 and all(slices), f"The route is empty: {len(inked)} pixels, {slices} in its fifths"
    back()

    # Deleted trips stay deleted: the old copy is only read once
    tap("Q7")
    scroll_to("Delete trip", low=815)
    tap("Delete trip", True)
    tap("Tap again to delete")
    wait_for("2 trips")
    adb("shell", "am", "force-stop", package)
    launch()
    tap("Trips", True)
    wait_for("2 trips")


def suite_rules():
    """Text sizes, durations, distances and springs stay as designed. Reads the sources, needs no device."""
    number = re.compile(r"(?<![\w.])(\d+(?:\.\d+)?|\.\d+)")
    ignored = r'''"""[\s\S]*?"""|"(?:\\.|[^"\\\n])*"|'(?:\\.|[^'\\\n])+'|//[^\n]*|/\*[\s\S]*?\*/'''
    sizes = lambda n: n in (14, 16, 18, 22, 26, 32, 40, 64)
    durations = lambda n: n in (100, 150, 250, 300)
    grid = lambda n: n == 2 or n % 4 == 0
    wrong = []
    for name in ("Settings.kt", "Controls.kt", "Customize.kt", "TripPage.kt"):
        with open(SOURCES + name, encoding="utf-8") as file:
            # Comments and strings become blanks, so that line numbers stay
            code = re.sub(ignored, lambda m: re.sub(r"[^\n]", " ", m[0]), file.read())

        def check(start, end, allowed, what):
            for m in number.finditer(code, start, end):
                if not allowed(float(m[1])):
                    line = code.count("\n", 0, m.start()) + 1
                    wrong.append(f"{SOURCES}{name}:{line}: {what} {m[1]}")

        for m in re.finditer(number.pattern + r"f?\.sp\b", code):
            check(m.start(), m.end(), sizes, "text size")
        calls = r"(?<!\w)(T|Bold|Num|numberStyle|soft|tween|animate|padding|PaddingValues|spacedBy|Gap)(?:<[\w<>, ]*>)?\("
        for m in re.finditer(calls, code):
            call, args, depth, start = m[1], [], 0, m.end()
            # Where each argument of the call begins and ends
            for i in range(m.end(), len(code)):
                if code[i] in "([{":
                    depth += 1
                elif depth:
                    depth -= code[i] in ")]}"
                elif code[i] in ",)":
                    args.append((start, i))
                    start = i + 1
                    if code[i] == ")":
                        break
            if call in ("soft", "tween", "animate"):
                for arg in args:
                    check(*arg, durations, f"{call} duration")
            elif call in ("padding", "PaddingValues", "spacedBy", "Gap"):
                for arg in args:
                    check(*arg, grid, f"{call} distance")
            else:
                named = [(a, b) for a, b in args if re.match(r"\s*size\s*=", code[a:b])]
                at = 0 if call == "numberStyle" else 1
                for arg in named or args[at:at + 1]:
                    check(*arg, sizes, f"{call} size")
    # Springs are named in Parts.kt. Only the two edges of the nav's fill set their own
    edges = {("Ui.kt", ".75f, 600f"), ("Ui.kt", ".85f, 300f")}
    for name in sorted(os.listdir(SOURCES)):
        if name == "Parts.kt" or not name.endswith(".kt"):
            continue
        with open(SOURCES + name, encoding="utf-8") as file:
            code = re.sub(ignored, lambda m: re.sub(r"[^\n]", " ", m[0]), file.read())
        for m in re.finditer(r"(?<!\w)spring(?:<[\w<>, ]*>)?\(", code):
            end, depth = m.end(), 1
            while depth and end < len(code):
                depth += (code[end] == "(") - (code[end] == ")")
                end += 1
            args = code[m.end():end - 1]
            if number.search(args) and (name, args) not in edges:
                wrong.append(f"{SOURCES}{name}:{code.count(chr(10), 0, m.start()) + 1}: spring({args}) outside Parts.kt")
    if wrong:
        print("\n".join(wrong))
    assert not wrong, f"{len(wrong)} values off the design's scale"


def suite_looks():
    """A picture of every page and style."""
    global winding
    suite_rules()
    winding = True
    install(APK)
    night(True)
    launch()
    wait_for("Settings")
    # Cold starts race with Android's own launch screen, so look more than once
    shown, stuck = [], []
    for n in range(8):
        time.sleep(3)
        if not bar_hidden():
            shown.append(n)
            shot(f"status-bar-{n}")
        if not swipe_home():
            stuck.append(n)
        adb("shell", "am", "force-stop", package)
        launch()
    time.sleep(3)
    print("Cold starts with a status bar:", shown, "and stuck on one swipe:", stuck)
    assert not shown, f"The status bar shows after launch {shown}"
    assert not stuck, f"One swipe up does not leave the app after launch {stuck}"
    # A drive with a stop and a crawl, for the trip page
    record(0, 8)
    stand(8, 14)
    drive(9, 30)
    drive(31, 50, crawl=8)
    drive(51, 53)
    shot("dial-classic")
    assert bar_hidden(), "The status bar shows while driving"
    tap("Speed ")
    time.sleep(1)
    shot("dial-minimal")
    tap("Speed ")
    hold_to_stop()
    wait_for("Tap to rename")
    time.sleep(1)
    shot("trip-dark")
    wait_for("Where ")
    wait_for("Flowing", True)
    wait_for("1 stop", True)
    wait_for("Longest stop")
    scroll_to("Speed over time", exact=False, low=815)
    left, top, right, bottom = wait_for("Speed over time")
    y, start, end = (top + bottom) // 2, left + (right - left) // 2, left + (right - left) * 7 // 10  # clear of the stop
    finger = lambda action, x: adb("shell", "input", "motionevent", action, str(x), str(y))
    # The finger rests after its move: the screen can't be read while things change
    finger("DOWN", start)
    try:
        for x in ((start + end) // 2, end):
            finger("MOVE", x)
        time.sleep(1)
        shot("graph-held")
        assert any(" \u00b7 " in v for v, _ in nodes()), "No readout under the finger"
    finally:
        finger("UP", end)
    wait_for("Longest stop")
    scroll_top()
    # A held button fills; at rest it is bare page. Letting go goes back
    left, top, _, bottom = wait_for("Back", True)
    inside, middle = left + 8, (top + bottom) // 2  # in the circle, clear of the icon
    rest, down = held("Back", "held-back", True)
    assert pixel(inside, middle, rest) == pixel(8, middle, rest), "Back is filled at rest"
    assert pixel(inside, middle, down) != pixel(8, middle, down), "Back does not fill while held"
    tap("Last trip")
    wait_for("Tap to rename")
    time.sleep(1)
    swipe(206, 700, 206, 100, 900)
    time.sleep(1)
    shot("trip-dark-2")
    back()
    time.sleep(1)
    shot("idle-last-trip")
    held("Trips", "held-tab", True)
    time.sleep(1)
    shot("trips-dark")

    tap("Settings")
    time.sleep(1)
    shot("settings-1")
    assert bar_hidden(), "The status bar shows in Settings"
    # The daily settings need no scrolling
    for label in ("Speed alert", "Units", "Auto pause", "Speed in other apps", "Customize"):
        assert wait_for(label, True)[3] < 745, f"{label!r} is below the first screen"
    # The accent stays on small parts, in dark and in light
    share = accent_share((255, 106, 43))
    assert 0 < share < .01, f"The accent covers {share:.2%} of Settings"
    night(False)
    time.sleep(2)
    assert light(), "Settings stays dark on a light phone"
    shot("settings-light")
    share = accent_share((224, 74, 10))
    assert 0 < share < .01, f"The accent covers {share:.2%} of light Settings"
    night(True)
    time.sleep(2)
    # A tab is left as it was
    swipe(206, 700, 206, 150, 900)
    time.sleep(1)
    if not visible("Reduce motion"):
        swipe(206, 700, 206, 150, 900)
        time.sleep(1)
    top = wait_for("Reduce motion", True)[1]
    back()
    tap("Settings", True)
    assert abs(wait_for("Reduce motion", True)[1] - top) <= 4, "Settings lost its place"
    scroll_top()
    # A page that is sliding out takes no touch. The slide is slowed down to some seconds, so the second tap lands well
    # within it, and half a second leaves even a slow emulator time to have taken the first one
    row = centre(wait_for("Customize", True))[1]
    x, y = centre(wait_for("Drive", True))
    adb("shell", "settings", "put", "global", "animator_duration_scale", "10")
    try:
        time.sleep(1)
        adb("shell", f"input tap {x} {y}; sleep 0.5; input tap 370 {row}")
    finally:
        adb("shell", "settings", "put", "global", "animator_duration_scale", "1")
    time.sleep(2)
    if visible("Accent"):
        shot("slid-out-tap")
        back()
        assert visible("Start", "Last trip"), "The tap on the Drive tab was missed, so Settings never slid out"
        raise AssertionError("A tap reached Settings while it slid out")
    tap("Settings", True)
    for n in (2, 3):
        swipe(206, 700, 206, 150, 900)
        time.sleep(1)
        shot(f"settings-{n}")
    assert wait_for("Version")[3] < 790, "Settings ends more than two swipes down"
    # Size: the four text samples, then the flat scale
    scroll_top()
    scroll_to("Extra large", low=500)  # larger text pushes the row down
    shot("text-menu")
    tap("Extra large", True)
    time.sleep(1)
    shot("text-larger")
    scroll_to("Normal")
    tap("Normal", True)
    time.sleep(1)
    # One step of the scale is 12 px at 100%, 18 at 150%
    tap_scale(36)
    wait_for("115%", True)
    shot("scale-115")
    scroll_to("Back to 100%")
    tap("Back to 100%", True)
    wait_for("100%", True)
    assert not visible("Back to 100%"), "Back to 100% shows at 100%"
    for size, dx in ((150, 120), (200, 180)):
        tap_scale(dx)
        wait_for(f"{size}%", True)
        shot(f"scale-{size}")
        scroll_to("Units")
        shot(f"scale-{size}-settings")
        back()
        time.sleep(1)
        shot(f"scale-{size}-drive")
        tap("Settings")
    scroll_to("Back to 100%")
    tap("Back to 100%", True)
    wait_for("100%", True)
    scroll_top()

    tap("Customize")
    wait_for("Accent", True)  # only the open page has these, not the row under it
    wait_for("Classic", True)
    assert not any("Search options" in v for v, _ in nodes()), "The search field is still there"
    time.sleep(1)
    shot("customize-1")
    for n in range(2, 7):
        swipe(206, 760, 206, 160, 1200)
        time.sleep(1)
        shot(f"customize-{n}")
        if n == 3:  # two swipes from the top
            assert wait_for("Last trip", True)[3] < 830, "Customize ends more than two swipes down"
    for label in ("Accent", "Theme", "Background", "Font", "Corners", "Glow", "Dial up to", "Start", "Trip stats"):
        scroll_to(label)
    for _ in range(9):
        swipe(206, 250, 206, 780, 150)
    time.sleep(1)
    shot("search")  # the search field is gone: the top of the page
    tap("Lime")
    time.sleep(1)
    shot("lime")
    tap("Custom colour")
    time.sleep(1)
    shot("custom-colour")
    tap("Lime")
    scroll_to("Ink")
    tap("Ink", True)
    for name in ("Arc", "Slide"):
        scroll_to(name)
        tap(name, True)
    time.sleep(1)
    back()
    tap("Drive", True)
    time.sleep(1)
    shot("lime-ink-idle")
    left, top, right, bottom = wait_for("Slide to start")
    press((left + right) // 2, (top + bottom) // 2)
    time.sleep(1)
    assert not recording(), "A tap on Slide to start started a trip"
    swipe(45, (top + bottom) // 2, 400, (top + bottom) // 2, 500)
    wait_for("Hold to stop")
    for _ in range(3):
        drive(10, 10)
    drive(11, 14)
    shot("dial-arc")
    adb("shell", "wm", "size", "850x412")
    time.sleep(3)
    shot("sideways")
    adb("shell", "wm", "size", "412x850")
    time.sleep(2)
    night(False)
    time.sleep(2)
    shot("arc-light")
    tap("Settings")
    tap("Customize")
    scroll_to("Ticks")
    tap("Ticks", True)
    scroll_to("Pill")
    tap("Pill", True)
    back()
    tap("Drive", True)
    drive(15, 17)
    shot("dial-ticks-light")
    hold_to_stop()
    wait_for("Tap to rename")
    time.sleep(1)
    shot("trip-light")
    back()
    time.sleep(1)
    shot("pill-light")
    # The theme can be fixed too
    tap("Settings")
    tap("Customize")
    scroll_to("Dark")
    tap("Dark", True)
    time.sleep(1.5)
    assert not light(), "Dark does not win over a light phone"
    shot("theme-dark")
    adb("shell", "am", "force-stop", package)
    launch()
    wait_for("Settings")
    time.sleep(2)
    assert not light(), "The chosen theme is forgotten"
    # Icon on the home screen
    key("HOME")
    time.sleep(2)
    key("ALL_APPS")
    time.sleep(3)
    shot("app-list")


def suite_safety():
    """What must hold while driving. Looks at everything first, then reports all that is wrong."""
    wrong = []

    def check(ok, message):
        if not ok:
            wrong.append(message)
            print("WRONG:", message)

    def shows(label, seconds=12, exact=False):
        try:
            return bool(wait_for(label, exact, seconds))
        except AssertionError:
            return False

    def alerts():
        """Vibrations Android has on record for Velox with the urgency of an alarm."""
        lines = [l.strip() for l in adb("shell", "dumpsys", "vibrator_manager").splitlines() if package in l]
        print("\n".join(lines[-6:]))
        return sum("ALARM" in l for l in lines)

    def off_figure():
        """The speed alert figure reading Off. A choice under the scale says Off too, so it must stand above."""
        top = wait_for("Speed alert", True)[1]
        deadline = time.monotonic() + 30
        while time.monotonic() < deadline:
            try:
                for value, box in nodes():
                    if "Off" in value.split(" | ") and box[3] <= top:
                        return box
            except (ET.ParseError, subprocess.SubprocessError):
                pass
            time.sleep(.5)
        shot("missing")
        raise AssertionError("The speed alert does not read Off")

    install(APK)
    night(True)
    launch()
    wait_for("Settings")
    tap("Settings")
    press(*centre(off_figure()))
    wait_for("60", True)
    assert sum("Speed alert" in value.split(" | ") for value, _ in nodes()) == 1, "The speed alert is spoken twice"
    # A tap one step left of the hand lowers by one step
    x, y = centre(wait_for("Speed alert", True))
    press(x - 24, y)
    wait_for("50", True)
    line, figure = wait_for("Vibrates and warns above it"), wait_for("50", True)
    assert 0 < line[1] < line[3] <= y and figure[1] < line[3] and figure[3] > line[1], f"The title leaves its figure: {line} and {figure}"
    # Down to the first step and once more it reads Off
    for _ in range(5):
        press(x - 24, y)
    press(*centre(off_figure()))
    wait_for("60", True)
    press(x - 24, y)
    wait_for("50", True)
    back()
    record(0, 4)  # at 56 km/h

    # Above the limit it says so in words, not by colour alone
    check(shows("Over 50"), "No words above the speed limit")
    shot("over-dark")
    tap("HUD mode")
    wait_for("HUD speed")
    drive(5, 5)
    check(shows("Over 50"), "HUD has no words above the speed limit")
    shot("over-hud")
    back()
    wait_for("Hold to stop")
    night(False)
    drive(6, 6)
    shot("over-light")
    night(True)

    # A stray touch on the dial leaves the unit alone
    tap("Over 50 km/h")
    time.sleep(1)
    check(shows("Over 50 km/h", 5), "A tap on the unit changes it during a trip")
    swipe(110, 300, 310, 300, 200)
    time.sleep(1)
    check(shows("Over 50 km/h", 5), "A swipe over the dial changes the unit during a trip")

    # The alert also reaches you in another app
    key("HOME")
    drive(7, 9, 10)
    before = alerts()
    drive(10, 12)
    check(any("over 50" in line for line in notification()), "The notification does not mention the speed limit")
    check(alerts() > before, "No vibration above the speed limit in another app")
    shot("over-status-bar")
    launch()
    wait_for("Hold to stop")

    # Without GPS the speed is unknown, not zero
    adb("shell", "cmd", "location", "set-location-enabled", "false")
    check(shows("Speed unknown", 25), "Without GPS the dial shows a speed")
    check(shows("No signal", 5), "Without GPS the status does not say so")
    shot("no-signal")
    key("HOME")
    time.sleep(2)
    print("\n".join(notification()))
    check(any("-- km/h" in line for line in notification()), "Without GPS the notification shows an old speed")
    adb("shell", "cmd", "location", "set-location-enabled", "true")
    launch()
    wait_for("Hold to stop")
    drive(13, 17)
    check(shows("Speed 5"), "The speed does not come back with GPS")
    shot("signal-back")
    assert not wrong, "; ".join(wrong)


suite = sys.argv[1]
if suite == "rules":
    suite_rules()  # no device: nothing to prepare, no picture to take
else:
    prepare()
    try:
        globals()["suite_" + suite]()
    except BaseException:
        shot("failed")
        print(crashes())
        raise
    assert package not in crashes(), crashes()
print("Passed:", suite)
