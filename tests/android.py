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


def launch():
    adb("shell", "am", "start", "-W", "-n", package + "/com.hassanahmad.velox.MainActivity")


def drive(first, last):
    """One fix every 19 m or so, heading east."""
    for step in range(first, last + 1):
        adb("emu", "geo", "fix", f"{74.01 + step * 0.0002:.4f}", "31.5", "130", "12", "30")
        time.sleep(1.2)


def recording():
    return "isForeground=true" in adb("shell", "dumpsys", "activity", "services", package)


launch()
tap("Start")
wait_for("Hold to stop")
for _ in range(3):
    drive(0, 0)
wait_for("GPS ±")
drive(1, 3)

# The trip keeps recording while another app is in front and the screen is off
assert recording(), adb("shell", "dumpsys", "activity", "services", package)
adb("shell", "input", "keyevent", "KEYCODE_HOME")
adb("shell", "input", "keyevent", "KEYCODE_SLEEP")
drive(4, 10)
adb("shell", "input", "keyevent", "KEYCODE_WAKEUP")
adb("shell", "wm", "dismiss-keyguard")
launch()
wait_for("0.19")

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
drive(11, 18)
adb("shell", "am", "force-stop", package)
launch()
wait_for("cut short")
print("Verified cold launch, live fixes, background recording, trip save, back and recovery on Android.")
