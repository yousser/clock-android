"""Tap through the tabs, the add-alarm sheet, multi-select, settings, dark mode and the home screen.

Usage: python3 -I shots.py OUT_DIR
Elements are found through a UI Automator dump, so no pixel coordinates are hard-coded.
Each step is independent: a step that cannot find its element is reported and skipped.
"""
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

PKG = "com.yousser.clock"
TABS = [
    ("1-alarm", "المنبه"),
    ("2-world-clock", "الساعة العالمية"),
    ("3-stopwatch", "ساعة الإيقاف"),
    ("4-timer", "المؤقت"),
]
SEED_ALARM = "منبه تجريبي 1"
# The second seeded alarm repeats on weekdays; it is switched on first so that switching it off shows the sheet.
SEED_REPEAT_ALARM = "منبه تجريبي 2"
SEED_REPEAT_TIME = "07:15"


def adb(*args):
    return subprocess.run(["adb", *args], check=True, capture_output=True).stdout


def dump_nodes():
    """Dump the UI tree, retrying while the window is busy; returns the parsed root."""
    last = b""
    for _ in range(8):
        subprocess.run(["adb", "shell", "uiautomator", "dump", "/sdcard/window.xml"], capture_output=True)
        time.sleep(1)
        last = subprocess.run(["adb", "shell", "cat", "/sdcard/window.xml"], capture_output=True).stdout
        start = last.find(b"<?xml")
        if start < 0:
            start = last.find(b"<hierarchy")
        if start >= 0:
            try:
                return ET.fromstring(last[start:].strip())
            except ET.ParseError:
                pass
        time.sleep(1)
    raise SystemExit("UI dump failed; first bytes: " + repr(last[:200]))


def center(bounds):
    m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", bounds)
    x1, y1, x2, y2 = map(int, m.groups())
    return (x1 + x2) // 2, (y1 + y2) // 2


def find(root, text=None, desc=None):
    """Return the lowest matching node (the bottom tab bar sits at the bottom of the screen)."""
    hits = []
    for node in root.iter("node"):
        if text is not None and node.get("text") == text:
            hits.append(node)
        if desc is not None and node.get("content-desc") == desc:
            hits.append(node)
    if not hits:
        return None
    return max(hits, key=lambda n: center(n.get("bounds"))[1])


def find_containing(root, fragment):
    """Lowest node whose text contains the fragment (the alarm label is shown with its repeat text)."""
    hits = [n for n in root.iter("node") if fragment in (n.get("text") or "")]
    if not hits:
        return None
    return max(hits, key=lambda n: center(n.get("bounds"))[1])


def seed_alarm_node():
    """The seeded alarm row. Checked against None: an element with no children is falsy, so `or` would wrongly fail."""
    node = find_containing(dump_nodes(), SEED_ALARM)
    if node is None:
        raise SystemExit("seed alarm not shown")
    return node


def rect(node):
    m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.get("bounds"))
    return tuple(map(int, m.groups()))


def density():
    """Screen density from the device, as dpi / 160."""
    out = subprocess.run(["adb", "shell", "wm", "density"], capture_output=True, text=True).stdout
    numbers = re.findall(r"\d+", out)  # the override, when set, is printed last
    return int(numbers[-1]) / 160 if numbers else 2.625


def tap_seed_switch():
    """The switch of the seeded repeating alarm, on the left edge of its card (RTL), at the card's vertical centre."""
    root = dump_nodes()
    time_node = find(root, text=SEED_REPEAT_TIME)
    sub_node = find_containing(root, SEED_REPEAT_ALARM)
    if time_node is None or sub_node is None:
        raise SystemExit("seed repeating alarm not shown")
    top = rect(time_node)[1]
    bottom = rect(sub_node)[3]
    x = round(64 * density())  # 16dp card margin + 20dp padding + half of the 56dp switch
    adb("shell", "input", "tap", str(x), str((top + bottom) // 2))
    time.sleep(1.5)


def tap_node(node):
    x, y = center(node.get("bounds"))
    adb("shell", "input", "tap", str(x), str(y))
    time.sleep(1.5)


def slider_at(from_right):
    """Taps the ring volume slider so the thumb sits at a fraction of the track, counted from the
    right edge (the layout is right-to-left). 0 is the minimum, 1 the maximum."""
    root = dump_nodes()
    node = next((n for n in root.iter("node") if n.get("class") == "android.widget.SeekBar"), None)
    if node is None:
        raise SystemExit("slider not shown")
    m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.get("bounds"))
    x1, y1, x2, y2 = map(int, m.groups())
    x = round(x2 - 3 - (x2 - x1 - 6) * from_right)
    adb("shell", "input", "tap", str(x), str((y1 + y2) // 2))
    time.sleep(1.5)


def slider_shots(out_dir, prefix):
    """Mid and minimum volume shots of the slider, then back to the maximum the app starts with."""
    try:
        slider_at(0.5)
        screenshot(os.path.join(out_dir, f"{prefix}-mid.png"))
        slider_at(0.0)
        screenshot(os.path.join(out_dir, f"{prefix}-min.png"))
    except (SystemExit, subprocess.CalledProcessError) as exc:
        # Reported and skipped, so the settings pages still get their back-navigation.
        print(f"slider shots {prefix} failed: {exc}")
    finally:
        try:
            slider_at(1.0)
        except (SystemExit, subprocess.CalledProcessError) as exc:
            print(f"slider reset failed: {exc}")


def long_press_node(node):
    x, y = center(node.get("bounds"))
    adb("shell", "input", "swipe", str(x), str(y), str(x), str(y), "900")
    time.sleep(1.5)


def screenshot(path):
    with open(path, "wb") as f:
        f.write(subprocess.run(["adb", "exec-out", "screencap", "-p"], check=True, capture_output=True).stdout)
    print("saved", path)


def step(name, fn):
    """Runs one capture step; a failure is reported and the other steps still run."""
    try:
        fn()
    except (SystemExit, subprocess.CalledProcessError) as exc:
        print(f"step {name} failed: {exc}")


def tap_text(text, desc=None):
    node = find(dump_nodes(), text=text) if desc is None else find(dump_nodes(), desc=desc)
    if node is None:
        raise SystemExit(f"not found: {text or desc}")
    tap_node(node)


def leave_selection():
    """The system back key clears the multi-select bar; the settings steps need the normal top bar back."""
    subprocess.run(["adb", "shell", "input", "keyevent", "KEYCODE_BACK"], capture_output=True)
    time.sleep(1.5)


def open_settings():
    # The dots button on each page's header opens the settings page directly.
    tap_text(None, desc="القائمة")


def back():
    """Use the on-screen back button when the page has one, otherwise the system back key (sheets)."""
    try:
        tap_text(None, desc="رجوع")
    except SystemExit:
        subprocess.run(["adb", "shell", "input", "keyevent", "KEYCODE_BACK"], capture_output=True)
        time.sleep(1.5)


def main(out_dir):
    os.makedirs(out_dir, exist_ok=True)

    for name, label in TABS:
        step(name, lambda name=name, label=label: (tap_text(label), screenshot(os.path.join(out_dir, f"{name}.png"))))

    # Running states of the two control rows, so their buttons can be compared with the idle shots.
    # Each run is stopped again, so the later steps start from the idle screens.
    def timer_running():
        tap_text("المؤقت")
        tap_text(None, desc="تشغيل")
        time.sleep(2)
        screenshot(os.path.join(out_dir, "4b-timer-running.png"))
        tap_text(None, desc="إلغاء المؤقت")
    step("timer-running", timer_running)

    def stopwatch_running():
        tap_text("ساعة الإيقاف")
        tap_text(None, desc="تشغيل")
        time.sleep(2)
        screenshot(os.path.join(out_dir, "3b-stopwatch-running.png"))
        tap_text(None, desc="إيقاف مؤقت")
        tap_text("إعادة")
    step("stopwatch-running", stopwatch_running)

    def add_sheet():
        tap_text("المنبه")
        tap_text(None, desc="إضافة منبه")
        screenshot(os.path.join(out_dir, "5-add-alarm.png"))
        back()
    step("add-alarm", add_sheet)

    def multi_select():
        tap_text("المنبه")
        long_press_node(seed_alarm_node())
        screenshot(os.path.join(out_dir, "6-multi-select.png"))
        leave_selection()
    step("multi-select", multi_select)

    def switch_off_sheet(shot):
        tap_text("المنبه")
        tap_seed_switch()  # on: no sheet
        tap_seed_switch()  # off: the choose sheet
        time.sleep(1)
        screenshot(os.path.join(out_dir, shot))
        tap_text("إلغاء")  # cancel keeps the alarm on
        time.sleep(1.5)
    step("switch-off-sheet", lambda: switch_off_sheet("17-switch-off-sheet.png"))

    def light_settings():
        open_settings()
        screenshot(os.path.join(out_dir, "7-settings.png"))
        slider_shots(out_dir, "7b-settings-slider")
        tap_text("إعدادات التنبيهات الإضافية")
        screenshot(os.path.join(out_dir, "8-extra-settings.png"))
        back()
        back()
    step("settings", light_settings)

    def light_battery():
        open_settings()
        tap_text("البطارية والتنبيهات")
        screenshot(os.path.join(out_dir, "15-battery.png"))
        back()
        back()
    step("battery", light_battery)

    subprocess.run(["adb", "shell", "cmd", "uimode", "night", "yes"], capture_output=True)
    time.sleep(3)

    def dark_alarm():
        tap_text("المنبه")
        screenshot(os.path.join(out_dir, "9-dark-alarm.png"))
    step("dark-alarm", dark_alarm)

    def dark_multi_select():
        long_press_node(seed_alarm_node())
        screenshot(os.path.join(out_dir, "10-dark-multi-select.png"))
        leave_selection()
    step("dark-multi-select", dark_multi_select)

    step("dark-switch-off-sheet", lambda: switch_off_sheet("18-dark-switch-off-sheet.png"))

    def dark_settings():
        open_settings()
        screenshot(os.path.join(out_dir, "11-dark-settings.png"))
        slider_shots(out_dir, "11b-dark-settings-slider")
        tap_text("إعدادات التنبيهات الإضافية")
        screenshot(os.path.join(out_dir, "12-dark-extra-settings.png"))
        back()
        back()
    step("dark-settings", dark_settings)

    def dark_battery():
        open_settings()
        tap_text("البطارية والتنبيهات")
        screenshot(os.path.join(out_dir, "16-dark-battery.png"))
        back()
        back()
    step("dark-battery", dark_battery)

    subprocess.run(["adb", "shell", "cmd", "uimode", "night", "no"], capture_output=True)
    time.sleep(2)

    def home():
        subprocess.run(["adb", "shell", "input", "keyevent", "KEYCODE_HOME"], capture_output=True)
        time.sleep(2)
        screenshot(os.path.join(out_dir, "13-home-screen.png"))
    step("home", home)


if __name__ == "__main__":
    main(sys.argv[1])
