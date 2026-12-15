#!/usr/bin/env python3
"""Copies the saint icons of the Ατζέντα app (https://github.com/DMCode9/Agenda, folder daily_icons/home,
CC BY-NC-SA 4.0) into the app's assets, smaller: app/src/main/assets/icons/<key>.webp
Fixed days: iconDDMM.webp → MMDD.webp. Movable feasts: by name → P<offset from Pascha>.webp
Usage: python3 tools/import_icons.py <clone of DMCode9/Agenda>"""
import os, sys
from PIL import Image

src = os.path.join(sys.argv[1], "daily_icons", "home")   # the HD set (800×1000)
out = "app/src/main/assets/icons"
os.makedirs(out, exist_ok=True)
movable = {
    -70: "telonou", -63: "asotou", -43: "theodoron", -42: "anist", -35: "bnist", -28: "cnist", -21: "dnist",
    -16: "akathist", -14: "enist", -8: "lazarou", -7: "baion", -6: "pasxaplin6", -5: "pasxaplin5", -4: "pasxaplin4",
    -3: "pasxaplin3", -2: "pasxaplin2", -1: "pasxaplin1", 0: "pasxa", 2: "rafail", 5: "zpigis", 7: "thoma",
    14: "miroforon", 21: "paralitou", 24: "mesopentikosti", 28: "samarit", 35: "tyflou", 39: "analipsi",
    42: "aoikoum", 49: "pentikosti", 50: "agpneuma", 56: "ag_pantes",
}
jobs = []
for d in range(1, 32):
    for m in range(1, 13):
        f = os.path.join(src, f"icon{d:02d}{m:02d}.webp")
        if os.path.exists(f): jobs.append((f, f"{m:02d}{d:02d}"))
for off, name in movable.items():
    jobs.append((os.path.join(src, name + ".webp"), f"P{off}"))
total = 0
for f, key in jobs:
    im = Image.open(f).convert("RGB")
    h = 900
    if im.height > h: im = im.resize((round(im.width * h / im.height), h), Image.LANCZOS)
    dst = os.path.join(out, key + ".webp")
    im.save(dst, "WEBP", quality=78, method=6)
    total += os.path.getsize(dst)
with open(os.path.join(out, "LICENSE.md"), "w") as fh:
    fh.write("""# Εικόνες αγίων

Οι εικόνες αυτού του φακέλου προέρχονται από την εφαρμογή **Ατζέντα** του DMCode9
(https://github.com/DMCode9/Agenda, φάκελος `daily_icons/home`) και διατίθενται με την άδεια
**Creative Commons Attribution-NonCommercial-ShareAlike 4.0 (CC BY-NC-SA 4.0)**
— https://creativecommons.org/licenses/by-nc-sa/4.0/

Αλλαγές: μικρότερο μέγεθος (ύψος 900 px) και μετονομασία ανά ημέρα (MMDD) ή κινητή εορτή (P<ημέρες από το Πάσχα).
Οι εικόνες αυτές (και μόνο αυτές) διανέμονται με την ίδια άδεια, μόνο για μη εμπορική χρήση.
""")
print(len(jobs), "icons,", round(total / 1048576, 1), "MB")
