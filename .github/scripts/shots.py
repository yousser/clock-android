"""Tap through the four tabs (and the add-alarm sheet) and save a screenshot of each.

Usage: python3 shots.py OUT_DIR
Elements are found through a UI Automator dump, so no pixel coordinates are hard-coded.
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


def adb(*args):
    return subprocess.run(["adb", *args], check=True, capture_output=True).stdout


def dump_nodes():
    """Dump the UI tree, retrying while the window is busy; returns the parsed root."""
    last = b""
    for _ in range(8):
        subprocess.run(["adb", "shell", "uiautomator", "dump", "/sdcard/window.xml"],
                       capture_output=True)
        time.sleep(1)
        last = subprocess.run(["adb", "shell", "cat", "/sdcard/window.xml"],
                              capture_output=True).stdout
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


def tap_node(node):
    x, y = center(node.get("bounds"))
    adb("shell", "input", "tap", str(x), str(y))
    time.sleep(1.5)


def screenshot(path):
    with open(path, "wb") as f:
        f.write(subprocess.run(["adb", "exec-out", "screencap", "-p"], check=True, capture_output=True).stdout)
    print("saved", path)


def main(out_dir):
    os.makedirs(out_dir, exist_ok=True)
    for name, label in TABS:
        node = find(dump_nodes(), text=label)
        if node is None:
            raise SystemExit(f"tab not found: {label}")
        tap_node(node)
        screenshot(os.path.join(out_dir, f"{name}.png"))

    # Back to the alarm tab, then open the add-alarm sheet.
    tap_node(find(dump_nodes(), text="المنبه"))
    add = find(dump_nodes(), desc="إضافة منبه")
    if add is None:
        raise SystemExit("add-alarm button not found")
    tap_node(add)
    screenshot(os.path.join(out_dir, "5-add-alarm.png"))


if __name__ == "__main__":
    main(sys.argv[1])
