"""Tap through the tabs, the add-alarm sheet, multi-select, settings, dark mode and the home screen.

Usage: python3 -I shots.py OUT_DIR
Elements are found through a UI Automator dump, so no pixel coordinates are hard-coded.
Every label is looked up in Arabic and in English, because the emulator may show either language.
Each step starts from a fresh launch of the app, so a failed step cannot leave a sheet or a
settings page open for the next one.
"""
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

PKG = "com.yousser.clock"
MAIN_ACTIVITY = f"{PKG}/.ui.MainActivity"
TABS = [
    ("1-alarm", ("المنبه",)),
    ("2-world-clock", ("الساعة العالمية",)),
    ("3-stopwatch", ("ساعة الإيقاف",)),
    ("4-timer", ("المؤقت",)),
]
ALARM_TAB = ("المنبه",)
SEED_ALARM = "منبه تجريبي 1"
# The second seeded alarm repeats on weekdays; it is switched on first so that switching it off shows the sheet.
SEED_REPEAT_ALARM = "منبه تجريبي 2"
SEED_REPEAT_TIME = "07:15"
# Labels of the switch-off sheet, in the app's Arabic and in its English resources.
SHEET_CANCEL = ("إلغاء", "Cancel")
SHEET_TITLE = ("تحديد", "Choose")
SETTINGS_LINK_EXTRA = ("إعدادات التنبيهات الإضافية",)
SETTINGS_LINK_BATTERY = ("البطارية والتنبيهات",)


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


ARABIC_DIGITS = str.maketrans("٠١٢٣٤٥٦٧٨٩", "0123456789")


def ascii_digits(text):
    return text.translate(ARABIC_DIGITS)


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


def find_any(root, texts):
    """The first alternative that is on screen, as a node; None when none of them is."""
    for text in texts:
        node = find(root, text=text)
        if node is not None:
            return node
    return None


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
    # The time may be drawn with Arabic-Indic digits when the app runs in Arabic, so compare digit-normalised text.
    times = [n for n in root.iter("node") if ascii_digits(n.get("text") or "") == SEED_REPEAT_TIME]
    time_node = max(times, key=lambda n: center(n.get("bounds"))[1]) if times else None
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
    right edge (the layout is right-to-left). 0 is the minimum, 1 the maximum. Returns the slider bounds."""
    root = dump_nodes()
    node = next((n for n in root.iter("node") if n.get("class") == "android.widget.SeekBar"), None)  # reported as a SeekBar
    if node is None:
        raise SystemExit("slider not shown")
    m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.get("bounds"))
    x1, y1, x2, y2 = map(int, m.groups())
    # The track ends sit 15dp in from the slider's edges (see VolumeSlider), so the tap maps to the same fraction.
    inset = 15 * density()
    x = round(x2 - inset - (x2 - x1 - 2 * inset) * from_right)
    adb("shell", "input", "tap", str(x), str((y1 + y2) // 2))
    time.sleep(1.5)
    return x1, y1, x2, y2


def slider_shots(out_dir, prefix):
    """Mid, minimum and maximum volume shots of the slider. The app starts at the maximum, so the
    last shot is the maximum and the slider is left there. The mid shot also writes the slider's
    geometry (bounds, density, set fraction) for the pixel check that compares the fill with the thumb."""
    for name, fraction in (("mid", 0.5), ("min", 0.0), ("max", 1.0)):
        try:
            x1, y1, x2, y2 = slider_at(fraction)
            screenshot(os.path.join(out_dir, f"{prefix}-{name}.png"))
            # Geometry for the pixel check: slider bounds, density and the fraction the thumb was set to.
            with open(os.path.join(out_dir, f"{prefix}-{name}-geometry.txt"), "w") as f:
                f.write(f"{x1} {y1} {x2} {y2} {density()} {fraction}\n")
        except (SystemExit, subprocess.CalledProcessError) as exc:
            # Reported and skipped, so the settings page still gets its other captures.
            print(f"slider shot {prefix}-{name} failed: {exc}")


def long_press_node(node):
    x, y = center(node.get("bounds"))
    adb("shell", "input", "swipe", str(x), str(y), str(x), str(y), "900")
    time.sleep(1.5)


def screenshot(path):
    with open(path, "wb") as f:
        f.write(subprocess.run(["adb", "exec-out", "screencap", "-p"], check=True, capture_output=True).stdout)
    print("saved", path)


def relaunch():
    """Starts the app from the beginning: the alarm tab, no sheet, no settings page."""
    subprocess.run(["adb", "shell", "am", "force-stop", PKG], capture_output=True)
    subprocess.run(["adb", "shell", "am", "start", "-n", MAIN_ACTIVITY], capture_output=True)
    time.sleep(3)


def step(name, fn):
    """Runs one capture step from a fresh launch; a failure is reported and the other steps still run.
    After a failure the app is started again from the home page, so no sheet or settings page is left open."""
    try:
        relaunch()
        fn()
    except (SystemExit, subprocess.CalledProcessError) as exc:
        print(f"step {name} failed: {exc}")
        relaunch()


def tap_text(texts, desc=None):
    """Taps the first of the texts (Arabic or English alternatives) that is on screen, or the content description."""
    root = dump_nodes()
    if desc is not None:
        node = find(root, desc=desc)
        shown = desc
    else:
        texts = (texts,) if isinstance(texts, str) else tuple(texts)
        node = find_any(root, texts)
        shown = " / ".join(texts)
    if node is None:
        raise SystemExit(f"not found: {shown}")
    tap_node(node)


def sheet_shown():
    """The switch-off sheet is on screen when its title and its Cancel row are both there."""
    root = dump_nodes()
    return find_any(root, SHEET_TITLE) is not None and find_any(root, SHEET_CANCEL) is not None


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


def switch_off_sheet(out_dir, shot):
    """Switches the repeating alarm off, which must show the choose sheet, then cancels it (the alarm stays on).
    A switched-off alarm needs two taps (on, then off); a switched-on one shows the sheet on the first tap.
    The second tap is only sent when the sheet is not up yet, so it never lands on the sheet's dimmed backdrop."""
    tap_text(ALARM_TAB)
    tap_seed_switch()
    if not sheet_shown():
        tap_seed_switch()
    if not sheet_shown():
        raise SystemExit("switch-off sheet not shown")
    time.sleep(1)
    screenshot(os.path.join(out_dir, shot))
    tap_text(SHEET_CANCEL)  # cancel keeps the alarm on
    time.sleep(1.5)


def main(out_dir):
    os.makedirs(out_dir, exist_ok=True)

    for name, labels in TABS:
        step(name, lambda name=name, labels=labels: (tap_text(labels), screenshot(os.path.join(out_dir, f"{name}.png"))))

    # Running states of the two control rows, so their buttons can be compared with the idle shots.
    # Each run is stopped again; the next step relaunches the app anyway.
    def timer_running():
        tap_text(("المؤقت",))
        tap_text(None, desc="تشغيل")
        time.sleep(2)
        screenshot(os.path.join(out_dir, "4b-timer-running.png"))
        tap_text(None, desc="إلغاء المؤقت")
    step("timer-running", timer_running)

    def stopwatch_running():
        tap_text(("ساعة الإيقاف",))
        tap_text(None, desc="تشغيل")
        time.sleep(2)
        screenshot(os.path.join(out_dir, "3b-stopwatch-running.png"))
        tap_text(None, desc="إيقاف مؤقت")
        tap_text(("إعادة",))
    step("stopwatch-running", stopwatch_running)

    def add_sheet():
        tap_text(ALARM_TAB)
        tap_text(None, desc="إضافة منبه")
        screenshot(os.path.join(out_dir, "5-add-alarm.png"))
        back()
    step("add-alarm", add_sheet)

    def multi_select():
        tap_text(ALARM_TAB)
        long_press_node(seed_alarm_node())
        screenshot(os.path.join(out_dir, "6-multi-select.png"))
        leave_selection()
    step("multi-select", multi_select)

    step("switch-off-sheet", lambda: switch_off_sheet(out_dir, "17-switch-off-sheet.png"))

    def light_settings():
        tap_text(ALARM_TAB)
        open_settings()
        screenshot(os.path.join(out_dir, "7-settings.png"))
        slider_shots(out_dir, "7b-settings-slider")
        tap_text(SETTINGS_LINK_EXTRA)
        screenshot(os.path.join(out_dir, "8-extra-settings.png"))
    step("settings", light_settings)

    def light_battery():
        tap_text(ALARM_TAB)
        open_settings()
        tap_text(SETTINGS_LINK_BATTERY)
        screenshot(os.path.join(out_dir, "15-battery.png"))
    step("battery", light_battery)

    subprocess.run(["adb", "shell", "cmd", "uimode", "night", "yes"], capture_output=True)
    time.sleep(3)

    def dark_alarm():
        tap_text(ALARM_TAB)
        screenshot(os.path.join(out_dir, "9-dark-alarm.png"))
    step("dark-alarm", dark_alarm)

    def dark_multi_select():
        tap_text(ALARM_TAB)
        long_press_node(seed_alarm_node())
        screenshot(os.path.join(out_dir, "10-dark-multi-select.png"))
        leave_selection()
    step("dark-multi-select", dark_multi_select)

    step("dark-switch-off-sheet", lambda: switch_off_sheet(out_dir, "18-dark-switch-off-sheet.png"))

    def dark_settings():
        tap_text(ALARM_TAB)
        open_settings()
        screenshot(os.path.join(out_dir, "11-dark-settings.png"))
        slider_shots(out_dir, "11b-dark-settings-slider")
        tap_text(SETTINGS_LINK_EXTRA)
        screenshot(os.path.join(out_dir, "12-dark-extra-settings.png"))
    step("dark-settings", dark_settings)

    def dark_battery():
        tap_text(ALARM_TAB)
        open_settings()
        tap_text(SETTINGS_LINK_BATTERY)
        screenshot(os.path.join(out_dir, "16-dark-battery.png"))
    step("dark-battery", dark_battery)

    subprocess.run(["adb", "shell", "cmd", "uimode", "night", "no"], capture_output=True)
    time.sleep(2)

    def home():
        relaunch()
        subprocess.run(["adb", "shell", "input", "keyevent", "KEYCODE_HOME"], capture_output=True)
        time.sleep(2)
        screenshot(os.path.join(out_dir, "13-home-screen.png"))
    step("home", home)


if __name__ == "__main__":
    main(sys.argv[1])
