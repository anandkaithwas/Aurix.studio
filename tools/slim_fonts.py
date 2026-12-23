#!/usr/bin/env python3
"""Makes the bundled fonts smaller without changing how any text looks in the app.

Every character stays, and every feature Android applies by itself or the app asks for ("tnum"). What goes is what nothing
can reach: letters only optional features show (small caps, stylistic sets), hints Android doesn't read, and axes the app
never moves, held where it has them (AppFonts in ui/theme/Tokens.kt). A font whose licence reserves its name is left as it
came. Run it on a font as its makers ship it: tools/slim_fonts.py FONT...
"""
import io
import os
import sys

from fontTools import subset
from fontTools.ttLib import TTFont
from fontTools.varLib import instancer

KEEP = ["calt", "ccmp", "clig", "curs", "dnom", "frac", "kern", "liga", "locl", "mark", "mkmk", "numr", "rclt", "rlig", "rvrn", "tnum"]
# Where the app holds each axis it never moves: a font's own default, except where Tokens.kt sets one.
PINNED = {
    "inter.ttf": {"opsz": None},
    "dm_sans.ttf": {"opsz": None},
    "fraunces.ttf": {"SOFT": None, "WONK": 0},
}


def slim(path):
    font = TTFont(path)
    names = " ".join(str(font["name"].getDebugName(i)) for i in (0, 13))
    if "eserved" in names:
        return None
    pin = PINNED.get(os.path.basename(path))
    if pin and "fvar" in font:
        have = {a.axisTag for a in font["fvar"].axes}
        pin = {k: v for k, v in pin.items() if k in have}
        if pin:
            # Written out and read again: the subsetter wants every glyph listed, also those that no longer vary.
            buf = io.BytesIO()
            instancer.instantiateVariableFont(font, pin).save(buf)
            buf.seek(0)
            font = TTFont(buf)
    o = subset.Options()
    o.layout_features = KEEP
    o.hinting = False
    o.glyph_names = False
    o.notdef_outline = True
    o.name_IDs = ["*"]
    o.name_languages = ["*"]
    o.legacy_kern = True
    s = subset.Subsetter(o)
    s.populate(unicodes=list(font.getBestCmap()))
    s.subset(font)
    return font


if __name__ == "__main__":
    for p in sys.argv[1:]:
        before = os.path.getsize(p)
        f = slim(p)
        if f is None:
            print(f"{os.path.basename(p):36} left as it is (reserved name)")
            continue
        f.save(p + ".new")
        after = os.path.getsize(p + ".new")
        if after < before:
            os.replace(p + ".new", p)
        else:
            os.remove(p + ".new")
        print(f"{os.path.basename(p):36} {before // 1024:5} KB -> {min(after, before) // 1024:5} KB")
