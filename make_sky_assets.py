#!/usr/bin/env python3
"""Generate three-layer sky assets: gradient card backgrounds + decor PNGs.
Colours from preview_design.py KINDS. Card alpha D8 (216), decor faint,
top-right, never covering the city name area heavily."""
import math, os, random
from PIL import Image, ImageDraw, ImageFilter

os.chdir(os.path.dirname(os.path.abspath(__file__)))

GRADIENTS = {
    # sky phases
    "dawn": ("A8B6DE", "FFCEAA"), "morning": ("BCE2F6", "FFF8E0"),
    "noon": ("9ED4FA", "EEFAFF"), "afternoon": ("FFF1CE", "FFD59E"),
    "golden": ("FFBA7A", "F28070"), "dusk": ("484884", "985C7A"),
    "deepnight": ("141A38", "080C20"),
    # weather / combos
    "drizzle": ("CEDDE9", "A8BDD0"), "heavyrain": ("465C78", "283A54"),
    "nightstorm": ("34305C", "1A1A38"), "hail": ("D3E5F1", "A8C2DC"),
    "frost": ("F1F9FF", "C6E0F5"), "heat": ("FFEDCE", "FFBC94"),
    "noonheat": ("FFE8BE", "FFA880"), "windy": ("DDF1F6", "BCE0E6"),
    "rainbow": ("D1E9F9", "FFF2DC"), "aurora": ("0F1F36", "173E48"),
    "dawnrain": ("9898B6", "D6A4A2"), "goldensnow": ("FFCEAA", "DAEAF8"),
    "duskfog": ("6C6C96", "ACA0B0"),
    # home warm variants by phase
    "home_dawn": ("FFE3C2", "F7BE96"), "home_golden": ("FFDBA8", "F0A868"),
}
for name, (top, bot) in GRADIENTS.items():
    with open(f"res/drawable/bg_card_{name}.xml", "w") as f:
        f.write('<?xml version="1.0" encoding="utf-8"?>\n'
                '<shape xmlns:android="http://schemas.android.com/apk/res/android" android:shape="rectangle">\n'
                f'<gradient android:angle="270" android:startColor="#D8{top}" android:endColor="#D8{bot}"/>'
                '<corners android:radius="20dp"/></shape>\n')
print("gradients:", len(GRADIENTS))

W, H = 270, 144  # 90x48dp @3x
CX = 196         # decor centre x

def canvas():
    img = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    return img, ImageDraw.Draw(img, "RGBA")

def save(img, name):
    img.save(f"res/drawable-nodpi/decor_{name}.png")
    print("decor", name)

def streaks(d, rng, n, alpha, length):
    for _ in range(n):
        x = W - 150 + rng.randrange(132); y = rng.randrange(96)
        d.line([(x, y), (x - 8, y + length)], fill=(255, 255, 255, alpha), width=4)

def dots(d, rng, n, alpha, choices=(3, 4, 5)):
    for _ in range(n):
        x = W - 160 + rng.randrange(142); y = rng.randrange(104)
        r = rng.choice(choices)
        d.ellipse([x - r, y - r, x + r, y + r], fill=(255, 255, 255, alpha))

def stars(d, rng, n, alpha=190):
    dots(d, rng, n, alpha, (2, 2, 3, 4))

def moon(img, cx=CX + 34, cy=52, r=26):
    lay = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(lay)
    d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=(250, 240, 205, 242))
    mask = Image.new("L", (W, H), 0)
    ImageDraw.Draw(mask).ellipse([cx - r + 20, cy - r - 8, cx + r + 20, cy + r - 8], fill=255)
    lay.putalpha(Image.composite(Image.new("L", (W, H), 0), lay.getchannel("A"), mask))
    img.alpha_composite(lay)

rng = random.Random(7)

img, d = canvas()  # partly / cloudy cloud layers
for dx, dy, rx, ry, a in [(-70, 52, 66, 28, 56), (0, 38, 78, 34, 72), (62, 58, 58, 26, 50)]:
    d.ellipse([CX + dx - rx, dy - ry, CX + dx + rx, dy + ry], fill=(255, 255, 255, a))
save(img.filter(ImageFilter.GaussianBlur(3)), "clouds")

img, d = canvas()  # fog bands
for i, y in enumerate([30, 62, 94]):
    d.rounded_rectangle([W - 196, y, W - 18, y + 17], radius=8, fill=(255, 255, 255, 52 + i * 22))
save(img.filter(ImageFilter.GaussianBlur(2)), "fog")

img, d = canvas(); dots(d, rng, 34, 130, (2, 3)); save(img, "drizzle")
img, d = canvas(); streaks(d, rng, 10, 60, 26); save(img, "rain_light")
img, d = canvas(); streaks(d, rng, 18, 72, 30); save(img, "rain")
img, d = canvas(); streaks(d, rng, 34, 88, 40); save(img, "rain_heavy")

img, d = canvas()  # storm: rain + lightning bolt
streaks(d, rng, 18, 66, 32)
bx, by = CX + 40, 8
d.polygon([(bx, by), (bx - 26, by + 56), (bx - 4, by + 56), (bx - 18, by + 102),
           (bx + 24, by + 42), (bx + 4, by + 42)], fill=(255, 205, 60, 238))
save(img, "storm")

img, d = canvas(); dots(d, rng, 26, 232, (5, 6, 7)); save(img, "hail")
img, d = canvas(); dots(d, rng, 24, 178); save(img, "snow")

img, d = canvas()  # frost crystal edges (right + top)
for _ in range(22):
    x = W - rng.choice([4, 10, 18]); y = rng.randrange(120); ln = rng.randrange(20, 62)
    d.line([(x, y), (x - ln, y + ln // 2)], fill=(255, 255, 255, 112), width=3)
    d.line([(x - ln // 2, y + ln // 4), (x - ln // 2 - 10, y + ln // 4 - 12)],
           fill=(255, 255, 255, 88), width=2)
dots(d, rng, 12, 150)
save(img, "frost")

img, d = canvas()  # heat shimmer waves
for i in range(3):
    pts = [(W - 190 + j * 12, 66 + i * 26 + int(7 * math.sin(j / 2.2 + i))) for j in range(16)]
    d.line(pts, fill=(240, 110, 60, 92), width=5)
save(img, "heat")

img, d = canvas()  # wind arcs
for y in [36, 72, 108]:
    d.arc([W - 210, y - 26, W - 16, y + 34], start=195, end=342, fill=(90, 150, 170, 158), width=5)
save(img, "wind")

img, d = canvas()  # rainbow arcs
for i, col in enumerate([(240, 110, 100), (245, 180, 80), (120, 200, 130), (100, 160, 230)]):
    r = 92 - i * 14
    d.arc([CX - r, 128 - r, CX + r, 128 + r], start=180, end=360, fill=col + (138,), width=11)
save(img, "rainbow")

img, d = canvas()  # aurora ribbons + stars + moon
for band, col in [(0, (90, 230, 170)), (34, (130, 120, 240))]:
    pts = [(W - 240 + j * 13, 30 + band + int(18 * math.sin(j / 3.1 + band))) for j in range(19)]
    pts2 = [(px, py + 34) for px, py in reversed(pts)]
    d.polygon(pts + pts2, fill=col + (52,))
stars(d, rng, 16)
moon(img)
save(img, "aurora")

img, d = canvas(); stars(d, rng, 14); moon(img); save(img, "moon_stars")
img, d = canvas(); stars(d, rng, 34, 205); moon(img); save(img, "stars_dense")
img, d = canvas(); stars(d, rng, 18); save(img, "stars")

# sun dot (positioned by padding at render time)
img = Image.new("RGBA", (42, 42), (0, 0, 0, 0)); d = ImageDraw.Draw(img, "RGBA")
d.ellipse([2, 2, 40, 40], fill=(255, 196, 80, 62))
d.ellipse([10, 10, 32, 32], fill=(255, 190, 80, 238))
save(img, "sundot")
print("done")
