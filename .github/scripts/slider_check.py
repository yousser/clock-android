"""Checks that the blue fill of the ring volume slider starts at the thumb and runs to the side the
layout direction says (right in right-to-left, left in left-to-right).

Reads the thumb centre from the white disc on the track row and the blue fill from the same row.
Usage: python3 -I slider_check.py right|left GEOMETRY IMAGE [GEOMETRY IMAGE ...]
GEOMETRY is the file written by shots.py: "x1 y1 x2 y2 density fraction".
Exits 1 when a fill is on the wrong side, does not touch the thumb, or is missing at mid and above.
"""
import sys

from PIL import Image


def is_blue(p):
    r, g, b = p[:3]
    return b - r > 120 and b > 180


def is_white(p):
    return min(p[:3]) >= 250


def check(side, geometry_path, image_path):
    x1, y1, x2, y2, density, fraction = open(geometry_path).read().split()
    x1, y1, x2, y2 = int(x1), int(y1), int(x2), int(y2)
    density, fraction = float(density), float(fraction)
    rtl = side == "right"
    img = Image.open(image_path).convert("RGB")
    px = img.load()
    cy = (y1 + y2) // 2
    band = range(cy - round(2 * density), cy + round(2 * density) + 1)

    # Thumb: the widest run of white on the track centre row, inside the slider.
    runs, start = [], None
    for x in range(x1, x2 + 1):
        if is_white(px[x, cy]):
            start = x if start is None else start
        elif start is not None:
            runs.append((start, x - 1))
            start = None
    if start is not None:
        runs.append((start, x2))
    if not runs:
        return f"{image_path}: thumb not found"
    lo, hi = max(runs, key=lambda r: r[1] - r[0])
    if hi - lo < 8 * density:
        return f"{image_path}: thumb too small to read ({hi - lo}px)"
    cx = (lo + hi) / 2

    # Fill: blue columns outside the thumb (its blue ring and shadow sit within 14dp of the centre).
    width = x2 - x1
    blue = []
    for x in range(x1, x2 + 1):
        if abs(x - cx) <= 14 * density:
            continue
        hits = sum(1 for y in band if is_blue(px[x, y]))
        if hits * 2 > len(band):
            blue.append(x)

    if not blue:
        if fraction >= 0.5:
            return f"{image_path}: no blue fill at {fraction:.2f}"
        print(f"ok   {image_path}: thumb {cx:.0f}, no fill at {fraction:.2f}")
        return None
    bmin, bmax = min(blue), max(blue)
    edge = cx + 14 * density if rtl else cx - 14 * density
    # The fill must run from the thumb to the side the layout direction gives (right in right-to-left).
    if rtl and bmin < edge:
        return f"{image_path}: fill runs left of the thumb (thumb {cx:.0f}, fill from {bmin})"
    if not rtl and bmax > edge:
        return f"{image_path}: fill runs right of the thumb (thumb {cx:.0f}, fill to {bmax})"
    if rtl and bmin > edge + 8 * density:
        return f"{image_path}: fill does not reach the thumb (thumb {cx:.0f}, fill from {bmin})"
    if not rtl and bmax < edge - 8 * density:
        return f"{image_path}: fill does not reach the thumb (thumb {cx:.0f}, fill to {bmax})"
    # The track ends sit 15dp in from the slider's edges; the fill reaches them at max.
    if fraction >= 0.5:
        if rtl and bmax < x2 - 17 * density:
            return f"{image_path}: fill stops short of the right edge (to {bmax}, edge {x2})"
        if not rtl and bmin > x1 + 17 * density:
            return f"{image_path}: fill stops short of the left edge (from {bmin}, edge {x1})"
    print(f"ok   {image_path}: thumb {cx:.0f}, fill {bmin}..{bmax} of {width}px, fraction {fraction:.2f}")
    return None


def main(argv):
    side = argv[1]
    if side not in ("right", "left"):
        print("side must be right or left")
        return 2
    failures = []
    args = argv[2:]
    for i in range(0, len(args) - 1, 2):
        problem = check(side, args[i], args[i + 1])
        if problem:
            print("FAIL " + problem)
            failures.append(problem)
    return 1 if failures else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
