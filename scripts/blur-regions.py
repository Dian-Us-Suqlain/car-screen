#!/usr/bin/env python3
"""Hides personal details in a screenshot before it goes into the repo: each box is pixelated, then
blurred, so the text in it can't be read back. Needs Pillow (pip install pillow).

Usage: python3 scripts/blur-regions.py IN.png OUT.png x0,y0,x1,y1 [x0,y0,x1,y1 ...]
       python3 scripts/blur-regions.py IN.png OUT.png --preset drive

Boxes are in screen pixels (the launcher's 1280x720 design canvas). Always look at the result:
the presets cover the launcher's layout, not whatever else might be on screen."""
import sys

from PIL import Image, ImageFilter

PRESETS = {
    # Drive page: map card below its "LOCATION" label (place name, area, map tiles, GPS pills),
    # then the Wi-Fi network name and the Bluetooth device name in the connectivity card.
    # The map box covers the card's whole inside (map pixels run x 29-466, y to 582; measured).
    "drive": [(29, 72, 467, 583), (994, 484, 1200, 508), (994, 540, 1200, 564)],
    # Drive page pinned to a public place with FAKE_PLACE (README shots): map and place stay sharp,
    # only the Wi-Fi and Bluetooth names are hidden.
    "drive-place": [(994, 484, 1200, 508), (994, 540, 1200, 564)],
    # Drive page now-playing bar text and artwork (use when something is playing).
    "drive-playing": [(40, 616, 340, 682)],
    # Media page: artwork, title, artist and album (use when something is playing).
    "media-playing": [(30, 100, 346, 416), (370, 108, 1110, 232)],
    "none": [],
}


def hide(img, box):
    region = img.crop(box)
    w, h = region.size
    small = region.resize((max(1, w // 16), max(1, h // 16)), Image.BILINEAR)
    region = small.resize((w, h), Image.NEAREST).filter(ImageFilter.GaussianBlur(radius=12))
    img.paste(region, box)


CANVAS = (1280, 720)


def parse_box(text):
    try:
        box = tuple(int(v) for v in text.split(","))
    except ValueError:
        box = ()
    if len(box) != 4 or box[0] >= box[2] or box[1] >= box[3]:
        sys.exit("Bad box %r: expected x0,y0,x1,y1 with x0 < x1 and y0 < y1.\n\n%s" % (text, __doc__))
    return box


def main(argv):
    if len(argv) < 3:
        sys.exit(__doc__)
    src, dst, rest = argv[0], argv[1], argv[2:]
    boxes = []
    used_preset = False
    i = 0
    while i < len(rest):
        if rest[i] == "--preset":
            name = rest[i + 1] if i + 1 < len(rest) else None
            if name not in PRESETS:
                sys.exit("Unknown preset %r. Presets: %s" % (name, ", ".join(sorted(PRESETS))))
            boxes += PRESETS[name]
            used_preset = True
            i += 2
        else:
            boxes.append(parse_box(rest[i]))
            i += 1
    img = Image.open(src).convert("RGB")
    # Presets are positions on the launcher's design canvas: on any other size they would miss.
    if used_preset and img.size != CANVAS:
        sys.exit("%s is %dx%d; presets only fit %dx%d screenshots. Pass boxes by hand instead."
                 % (src, img.size[0], img.size[1], CANVAS[0], CANVAS[1]))
    for box in boxes:
        hide(img, box)
    img.save(dst, optimize=True)
    print("%s -> %s (%d boxes)" % (src, dst, len(boxes)))


if __name__ == "__main__":
    main(sys.argv[1:])
