#!/usr/bin/env python3
"""What an APK's size is made of. scripts/apk-size.py APK..."""
import collections
import os
import sys
import zipfile

for apk in sys.argv[1:]:
    parts = collections.Counter()
    with zipfile.ZipFile(apk) as z:
        for i in z.infolist():
            n = i.filename
            kind = "code" if n.endswith(".dex") else "fonts" if n.endswith((".ttf", ".otf")) else n.split("/")[0]
            parts[kind if kind in ("code", "fonts", "assets", "res", "lib", "resources.arsc") else "other"] += i.compress_size
    print(f"{os.path.basename(apk)}: {os.path.getsize(apk) / 1e6:.1f} MB  " + "  ".join(f"{k} {v / 1e6:.2f}" for k, v in parts.most_common()))
