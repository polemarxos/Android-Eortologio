#!/usr/bin/env python3
"""Store screenshot 3: the widgets on a phone-sized background, from the renders of the Screens test
(app/build/layout/widget-*.png). Run after: ./gradlew testDebugUnitTest -Pscreenshots"""
import sys
from PIL import Image, ImageDraw, ImageFilter, ImageFont

src = "app/build/layout"
out = sys.argv[1] if len(sys.argv) > 1 else "store/screenshots/3.png"
W, H = 1080, 2340
bg = Image.new("RGB", (W, H))
d = ImageDraw.Draw(bg)
for y in range(H):  # wallpaper-like gradient
    t = y / H
    d.line([(0, y), (W, y)], fill=(int(40 + 20 * t), int(62 - 20 * t), int(92 - 40 * t)))
bg = bg.filter(ImageFilter.GaussianBlur(2))
d = ImageDraw.Draw(bg)
try:
    font = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSerif-Bold.ttf", 54)
    small = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf", 34)
except OSError:
    font = small = ImageFont.load_default()
d.text((W // 2, 120), "Widgets", font=font, fill=(232, 200, 120), anchor="mm")
d.text((W // 2, 185), "όλες οι γιορτές του χρόνου, στο χρώμα που θέλεις", font=small, fill=(235, 235, 235), anchor="mm")

def put(name, x, y, w):
    im = Image.open(f"{src}/widget-{name}.png").convert("RGBA")
    # the renders have a background colour: cut it away at the rounded corners
    px = im.load(); bgc = px[0, 0]
    for yy in range(im.height):
        for xx in range(im.width):
            if px[xx, yy][:3] == bgc[:3]: px[xx, yy] = (0, 0, 0, 0)
    im = im.resize((w, int(im.height * w / im.width)), Image.LANCZOS)
    bg.paste(im, (x, y), im)
    return y + im.height

m = 40
y = 240
put("full_square", m, y, 480); y = put("people_square", m + 520, y, 480) + 34
y = put("full_large", m, y, 1000) + 34
put("people_small", m, y, 1000)
bg.save(out)
print(out)
