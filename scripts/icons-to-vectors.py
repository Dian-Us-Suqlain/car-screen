#!/usr/bin/env python3
"""Writes Lucide line icons (flattened to one SVG path each, in scripts/icons.json) as Android vector
drawables app/res/drawable/ic_l_<name>.xml: 24x24, white round strokes, tinted at runtime.
Lucide is ISC-licensed (see THIRD_PARTY.md). Usage: python3 scripts/icons-to-vectors.py"""
import json, os, sys
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ICONS = ["map-pin", "locate-fixed", "navigation", "wifi", "bluetooth", "moon-star", "moon", "sun",
         "cloud", "cloud-sun", "cloud-moon", "cloud-rain", "cloud-drizzle", "cloud-snow",
         "cloud-lightning", "cloud-fog",
         # Media page
         "shuffle", "repeat", "volume-2", "volume-x", "list-music", "radio", "usb", "sliders-vertical", "music", "clapperboard",
         # Apps page
         "layout-grid", "power"]
# No brand logos: they are trademarks, so streaming sources use generic Lucide glyphs.
src = json.load(open(os.path.join(ROOT, "scripts", "icons.json")))
out = os.path.join(ROOT, "app", "res", "drawable")
for name in ICONS:
    d = src["lucide:" + name]
    xml = ('<?xml version="1.0" encoding="utf-8"?>\n'
           '<!-- Lucide "%s" (ISC licence) -->\n'
           '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
           '    android:width="24dp" android:height="24dp" android:viewportWidth="24" android:viewportHeight="24">\n'
           '    <path android:pathData="%s" android:fillColor="#00000000" android:strokeColor="#FFFFFFFF"\n'
           '        android:strokeWidth="2" android:strokeLineCap="round" android:strokeLineJoin="round" />\n'
           '</vector>\n') % (name, d)
    open(os.path.join(out, "ic_l_" + name.replace("-", "_") + ".xml"), "w").write(xml)
print("wrote", len(ICONS), "icons")
