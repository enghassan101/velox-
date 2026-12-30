"""Exercise the downloadable universal APK on a booted Android emulator."""
import os
import re
import subprocess
import time
import xml.etree.ElementTree as ET


def adb(*args):
    result = subprocess.run(["adb", *args], capture_output=True, text=True, timeout=40, check=True)
    return result.stdout


def wait_for(label):
    deadline = time.monotonic() + 80
    labels = []
    while time.monotonic() < deadline:
        try:
            path = "/data/local/tmp/velox-window.xml"
            adb("shell", "uiautomator", "dump", path)
            nodes = ET.fromstring(adb("shell", "cat", path)).iter("node")
            labels = []
            for node in nodes:
                value = node.get("text") or node.get("content-desc") or ""
                labels.append(value)
                if label.lower() in value.lower():
                    return [int(n) for n in re.findall(r"\d+", node.get("bounds"))]
        except (ET.ParseError, subprocess.SubprocessError):
            pass
        time.sleep(1)
    raise AssertionError(f"Missing {label!r} on Android. Last screen: {labels}")


def tap(label):
    left, top, right, bottom = wait_for(label)
    adb("shell", "input", "tap", str((left + right) // 2), str((top + bottom) // 2))


package = "com.hassanahmad.velox.preview"
adb("install", "--no-incremental", "-r", os.getenv("VELOX_APK", "build/android/velox-universal.apk"))
adb("shell", "pm", "grant", package, "android.permission.ACCESS_COARSE_LOCATION")
adb("shell", "pm", "grant", package, "android.permission.ACCESS_FINE_LOCATION")
adb("shell", "pm", "grant", package, "android.permission.POST_NOTIFICATIONS")
adb("shell", "wm", "size", "412x850")
adb("shell", "wm", "density", "160")
adb("shell", "input", "keyevent", "KEYCODE_WAKEUP")
adb("shell", "wm", "dismiss-keyguard")


# Gesture navigation, as on current phones
adb("shell", "cmd", "overlay", "enable-exclusive", "--category", "com.android.internal.systemui.navbar.gestural")
# Android's own one-time "Viewing full screen" message would cover HUD mode
adb("shell", "settings", "put", "secure", "immersive_mode_confirmations", "confirmed")
time.sleep(4)


def in_front():
    return any(package in line for line in adb("shell", "dumpsys", "activity", "activities").splitlines() if "ResumedActivity" in line)


def launch():
    adb("shell", "am", "start", "-W", "-n", package + "/com.hassanahmad.velox.MainActivity")


def drive(first, last):
    """One fix every 19 m or so, heading east."""
    for step in range(first, last + 1):
        adb("emu", "geo", "fix", f"{74.01 + step * 0.0002:.4f}", "31.5", "130", "12", "30")
        time.sleep(1.2)


def recording():
    return "isForeground=true" in adb("shell", "dumpsys", "activity", "services", package)


def shot(name):
    os.makedirs("build/screens", exist_ok=True)
    with open(f"build/screens/{name}.png", "wb") as out:
        subprocess.run(["adb", "exec-out", "screencap", "-p"], stdout=out, timeout=40, check=True)


def notification():
    dump = adb("shell", "dumpsys", "notification", "--noredact")
    return [line.strip() for line in dump.splitlines() if re.search(
        r"pkg=com.hassanahmad|android.title=String \(\S+ km/h|[sS]hortCritical|PROMOTED", line)]


def white(x, y):
    """Whether a screen pixel is white. Raw screencap: a 16 byte header, then RGBA."""
    raw = subprocess.run(["adb", "exec-out", "screencap"], capture_output=True, timeout=40, check=True).stdout
    width = int.from_bytes(raw[:4], "little")
    at = 16 + (y * width + x) * 4
    return min(raw[at:at + 3]) > 240


# Auto theme follows the phone, at launch and while the app is open
adb("shell", "cmd", "uimode", "night", "no")
launch()
left, top, right, bottom = wait_for("Settings")
time.sleep(3)
shot("0-light")
assert white(206, 600), "Auto stays dark on a light phone"
adb("shell", "cmd", "uimode", "night", "yes")
time.sleep(3)
assert not white(206, 600), "Auto stays light after the phone turns dark"
print("Settings button:", top, bottom)
shot("1-idle")
tap("Start")
wait_for("Hold to stop")
for _ in range(3):
    drive(0, 0)
wait_for("GPS ±")
drive(1, 3)

# The trip keeps recording while another app is in front and the screen is off
assert recording(), adb("shell", "dumpsys", "activity", "services", package)
shot("2-drive")
assert in_front()
print("\n".join(sorted({l.strip() for l in adb("shell", "dumpsys", "window").splitlines() if "type=navigationBars" in l})))
adb("shell", "input", "swipe", "206", "847", "206", "400", "120")
deadline = time.monotonic() + 15  # the home screen can be slow to load, but it gets one swipe only
while in_front() and time.monotonic() < deadline:
    time.sleep(1)
if in_front():
    shot("stuck-after-swipe")
    raise AssertionError("One swipe up does not leave the app")
time.sleep(2)
shot("3-status-bar-chip")
print("\n".join(notification()))
assert any("km/h" in line for line in notification()), "The notification does not show the speed"
adb("shell", "input", "keyevent", "KEYCODE_SLEEP")
drive(4, 10)
adb("shell", "input", "keyevent", "KEYCODE_WAKEUP")
adb("shell", "wm", "dismiss-keyguard")
launch()
wait_for("0.19")

# HUD turns the screen sideways; back returns to the dial
tap("HUD mode")
wait_for("HUD speed")
drive(10, 10)
shot("6-hud")
adb("shell", "input", "keyevent", "KEYCODE_BACK")
wait_for("Hold to stop")

# Without the overlay permission, Float is a small window that opens on leaving the app
pinned = lambda: re.search(r"[mM]ode=pinned", adb("shell", "dumpsys", "activity", "activities"))
tap("Settings")
tap("Float")
wait_for("In a small window")
adb("shell", "input", "keyevent", "KEYCODE_BACK")
adb("shell", "input", "keyevent", "KEYCODE_HOME")
drive(10, 11)
shot("7-small-window")
assert pinned(), "No small window"
launch()
wait_for("Hold to stop")
assert not pinned()

# The floating pill shows over other apps only, and tapping it opens Velox
adb("shell", "appops", "set", package, "SYSTEM_ALERT_WINDOW", "allow")
pill = lambda: "Velox speed" in adb("shell", "dumpsys", "window", "windows")
adb("shell", "input", "keyevent", "KEYCODE_HOME")
time.sleep(2)
launch()
tap("Settings")
wait_for("Over other apps")
shot("4-settings")
adb("shell", "input", "swipe", "206", "600", "206", "250", "400")
time.sleep(1)
shot("8-scrolled")
assert not pill()
adb("shell", "input", "keyevent", "KEYCODE_BACK")
adb("shell", "input", "keyevent", "KEYCODE_HOME")
drive(10, 10)
assert pill(), "No floating speed"
shot("5-floating-speed")
# uiautomator leaves overlay windows out, so tap where the pill starts: centred under the 24 px status bar
adb("shell", "input", "tap", "206", "44")
wait_for("Hold to stop")
assert not pill()

# Hold to stop saves the trip, opens it and ends the service; back closes the page
left, top, right, bottom = wait_for("Hold to stop")
x, y = str((left + right) // 2), str((top + bottom) // 2)
adb("shell", "input", "swipe", x, y, x, y, "1500")
wait_for("Total")
assert not recording()
adb("shell", "input", "keyevent", "KEYCODE_BACK")
wait_for("Last trip")

# A trip cut short by the app being killed is saved on the next launch
tap("Start")
wait_for("Hold to stop")
drive(12, 19)
adb("shell", "am", "force-stop", package)
launch()
wait_for("cut short")
print("Verified cold launch, one swipe home, auto theme, live fixes, HUD, small window, background recording, status bar speed, floating speed, trip save, back and recovery on Android.")
