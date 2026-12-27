#!/usr/bin/env python3
"""v1.13 hand-drawn (Japanese sketch) weather assets.

Regenerates every decor_*.png scene and ic_* weather icon in a jittery
double-stroke sketch style (same drawing language as preview_v7.py).
Filenames are unchanged except new decor_sun + ic_*_day variants, so
the GitHub repo only needs the changed PNGs re-uploaded.
"""
import math, os, random
from PIL import Image, ImageDraw, ImageFilter

os.chdir(os.path.dirname(os.path.abspath(__file__)))
OUT = "res/drawable-nodpi"
SS = 3  # supersample factor for smooth sketch lines


def jline(d, pts, col, w=2.0, seed=1, jit=0.9, passes=2, scale=SS):
    rnd = random.Random(seed)
    for p in range(passes):
        pp = []
        for i, (x, y) in enumerate(pts):
            j = 0 if i in (0, len(pts) - 1) else jit
            pp.append(((x + rnd.uniform(-j, j)) * scale,
                       (y + rnd.uniform(-j, j)) * scale))
        c = col if p == 0 else col[:3] + (int(col[3] * 0.45),)
        d.line(pp, fill=c, width=max(1, int((w - p * 0.7) * scale)),
               joint="curve")


def cloud_mask(cw, ch, scale=SS):
    m = Image.new("L", (int(cw * scale), int(ch * scale)), 0)
    md = ImageDraw.Draw(m)
    md.ellipse([cw * 0.02 * scale, ch * 0.38 * scale,
                cw * 0.52 * scale, ch * 0.92 * scale], fill=255)
    md.ellipse([cw * 0.24 * scale, ch * 0.08 * scale,
                cw * 0.72 * scale, ch * 0.88 * scale], fill=255)
    md.ellipse([cw * 0.52 * scale, ch * 0.34 * scale,
                cw * 0.98 * scale, ch * 0.92 * scale], fill=255)
    md.rectangle([cw * 0.10 * scale, ch * 0.55 * scale,
                  cw * 0.90 * scale, ch * 0.92 * scale], fill=255)
    return m


def hand_cloud(layer, cx, cy, size, ink, fill_alpha, scale=SS):
    """Sketchy double-outline cloud centred at (cx, cy), width ~size."""
    cw, ch = size * 0.94, size * 0.60
    m = cloud_mask(cw, ch, scale)
    fill = Image.new("RGBA", m.size, (255, 255, 255, 255))
    fill.putalpha(m.point(lambda a: int(a * fill_alpha / 255)))
    layer.alpha_composite(fill, (int(cx * scale - cw * scale / 2),
                                 int(cy * scale - ch * scale / 2)))
    edge = m.filter(ImageFilter.MaxFilter(int(max(1.6, size * 0.05) * scale) | 1))
    ring = Image.new("L", m.size, 0)
    ring.paste(edge, (0, 0))
    rp, ip = ring.load(), m.load()
    for yy in range(m.size[1]):
        for xx in range(m.size[0]):
            if ip[xx, yy] > 0:
                rp[xx, yy] = 0
    for dx, dy, alpha in [(0, 0, 255), (1.2, 0.8, 110), (-1.0, 1.0, 80)]:
        rl = Image.new("RGBA", m.size, ink[:3] + (alpha,))
        rl.putalpha(ring.point(lambda a, al=alpha: int(a * al / 255)))
        layer.alpha_composite(rl, (int(cx * scale - cw * scale / 2 + dx * scale),
                                   int(cy * scale - ch * scale / 2 + dy * scale)))


def hand_sun(d, cx, cy, size, col=(232, 150, 28, 255), scale=SS):
    r = size * 0.24
    pts = []
    for i in range(37):
        a = i / 36 * 2 * math.pi
        rr = r * (1 + 0.05 * math.sin(a * 5))
        pts.append((cx + math.cos(a) * rr, cy + math.sin(a) * rr))
    d.polygon([(x * scale, y * scale) for x, y in pts],
              fill=(255, 205, 90, 95))
    jline(d, pts, col, w=max(1.4, size * 0.045), seed=7,
          jit=size * 0.02, scale=scale)
    for k in range(8):
        a = math.radians(k * 45 + 8)
        x0, y0 = cx + math.cos(a) * r * 1.45, cy + math.sin(a) * r * 1.45
        x1, y1 = cx + math.cos(a) * r * 2.0, cy + math.sin(a) * r * 2.0
        mid = ((x0 + x1) / 2 + math.cos(a + 1.57) * size * 0.02,
               (y0 + y1) / 2 + math.sin(a + 1.57) * size * 0.02)
        jline(d, [(x0, y0), mid, (x1, y1)], col,
              w=max(1.4, size * 0.045), seed=20 + k,
              jit=size * 0.02, scale=scale)


def hand_moon(layer, cx, cy, r, scale=SS):
    lay = Image.new("RGBA", layer.size, (0, 0, 0, 0))
    d = ImageDraw.Draw(lay)
    d.ellipse([(cx - r) * scale, (cy - r) * scale,
               (cx + r) * scale, (cy + r) * scale],
              fill=(250, 240, 205, 235))
    mask = Image.new("L", layer.size, 0)
    ImageDraw.Draw(mask).ellipse(
        [(cx - r + r * 0.75) * scale, (cy - r - r * 0.3) * scale,
         (cx + r + r * 0.75) * scale, (cy + r - r * 0.3) * scale], fill=255)
    lay.putalpha(Image.composite(Image.new("L", layer.size, 0),
                                 lay.getchannel("A"), mask))
    layer.alpha_composite(lay)
    d = ImageDraw.Draw(layer, "RGBA")
    pts = []
    for i in range(25):
        a = math.radians(115 - i * (230 / 24))
        pts.append((cx + math.cos(a) * r, cy - math.sin(a) * r))
    jline(d, pts, (232, 200, 120, 255), w=max(1.3, r * 0.09), seed=9,
          jit=r * 0.04, scale=scale)


def bolt(d, cx, cy, size, scale=SS):
    bp = [(cx + size * 0.06, cy + size * 0.12),
          (cx - size * 0.14, cy + size * 0.34),
          (cx + size * 0.01, cy + size * 0.34),
          (cx - size * 0.07, cy + size * 0.54),
          (cx + size * 0.18, cy + size * 0.28),
          (cx + size * 0.03, cy + size * 0.28)]
    d.polygon([(x * scale, y * scale) for x, y in bp], fill=(240, 170, 30, 255))
    jline(d, bp + [bp[0]], (200, 130, 20, 255), w=1.2, seed=55, scale=scale)


def hand_icon(size, kind, dark):
    """Square weather icon, hand-drawn. dark=True -> dark ink (light card)."""
    img = Image.new("RGBA", (size * SS, size * SS), (0, 0, 0, 0))
    d = ImageDraw.Draw(img, "RGBA")
    ink = (70, 92, 112, 255) if dark else (240, 247, 252, 255)
    cx = cy = size / 2
    s = size * 0.86
    if kind == "clear":
        hand_sun(d, cx, cy, s)
    elif kind == "moon":
        hand_moon(img, cx, cy, s * 0.30)
        d = ImageDraw.Draw(img, "RGBA")
        rnd = random.Random(3)
        for _ in range(7):
            x, y = cx + rnd.uniform(0.05, 0.42) * s, cy - rnd.uniform(0.05, 0.42) * s
            r = s * 0.035
            jline(d, [(x - r, y), (x + r, y)], (250, 240, 205, 220), w=1.2, seed=int(x))
            jline(d, [(x, y - r), (x, y + r)], (250, 240, 205, 220), w=1.2, seed=int(y))
    elif kind in ("partly", "partly_night"):
        if kind == "partly":
            hand_sun(d, cx - s * 0.18, cy - s * 0.18, s * 0.62)
        else:
            hand_moon(img, cx - s * 0.20, cy - s * 0.20, s * 0.17)
        hand_cloud(img, cx + s * 0.08, cy + s * 0.14, s * 0.78, ink,
                   46 if dark else 34)
    else:
        ccy = cy - s * 0.10 if kind != "cloudy" else cy
        hand_cloud(img, cx, ccy, s, ink, 46 if dark else 34)
        d = ImageDraw.Draw(img, "RGBA")
        if kind == "rain":
            for i, dx in enumerate((-0.28, -0.09, 0.10, 0.29)):
                x = cx + dx * s
                jline(d, [(x, cy + s * 0.20), (x - s * 0.05, cy + s * 0.34),
                          (x - s * 0.09, cy + s * 0.46)],
                      (70, 140, 210, 255), w=max(1.3, s * 0.04), seed=30 + i)
        elif kind == "snow":
            for i, dx in enumerate((-0.28, -0.09, 0.10, 0.29)):
                x, y, r = cx + dx * s, cy + s * 0.34, s * 0.07
                for a in (0, 60, 120):
                    ar = math.radians(a)
                    jline(d, [(x - math.cos(ar) * r, y - math.sin(ar) * r),
                              (x + math.cos(ar) * r, y + math.sin(ar) * r)],
                          (140, 195, 240, 255), w=1.3, seed=40 + i)
        elif kind == "storm":
            bolt(d, cx, cy, s)
        elif kind == "fog":
            for i, ww in enumerate((0.70, 0.52, 0.62)):
                yy = cy + s * (0.20 + i * 0.14)
                jline(d, [(cx - ww * s / 2, yy), (cx, yy + s * 0.015),
                          (cx + ww * s / 2, yy)], ink,
                      w=max(1.3, s * 0.04), seed=60 + i)
    return img.resize((size, size), Image.LANCZOS)


# ---- icons (192px) ----
ICONS = [("ic_sun", "clear", False), ("ic_sun_day", "clear", True),
         ("ic_moon", "moon", False), ("ic_moon_day", "moon", True),
         ("ic_partly", "partly", False), ("ic_partly_day", "partly", True),
         ("ic_partly_night", "partly_night", False),
         ("ic_cloud", "cloudy", False), ("ic_cloud_day", "cloudy", True),
         ("ic_rain", "rain", False), ("ic_rain_day", "rain", True),
         ("ic_snow", "snow", False), ("ic_snow_day", "snow", True),
         ("ic_storm", "storm", False), ("ic_storm_day", "storm", True),
         ("ic_fog", "fog", False), ("ic_fog_day", "fog", True)]
for name, kind, dark in ICONS:
    hand_icon(192, kind, dark).save(f"{OUT}/{name}.png")
    print("icon", name)

# ---- decor scenes (270x144, right-top strip) ----
W, H = 270, 144
CX = 196  # decor centre x (px, final size)


def canvas():
    return Image.new("RGBA", (W * SS, H * SS), (0, 0, 0, 0))


def save(img, name):
    img.resize((W, H), Image.LANCZOS).save(f"{OUT}/decor_{name}.png")
    print("decor", name)


INK_L = (240, 247, 252, 255)      # light ink: readable on dark + mid cards
INK_M = (120, 138, 155, 255)      # mid ink for light cards' cloud outline
rng = random.Random(7)


def streaks(d, n, alpha, length, col=(150, 200, 245)):
    for i in range(n):
        x = W - 150 + rng.randrange(132)
        y = rng.randrange(88)
        jline(d, [(x, y), (x - 4, y + length * 0.55), (x - 8, y + length)],
              col + (alpha,), w=2.2, seed=100 + i, jit=1.4)


def dots(d, n, alpha, choices=(3, 4, 5), col=(255, 255, 255)):
    for _ in range(n):
        x = W - 160 + rng.randrange(142)
        y = rng.randrange(104)
        r = rng.choice(choices)
        d.ellipse([(x - r) * SS, (y - r) * SS, (x + r) * SS, (y + r) * SS],
                  fill=col + (alpha,))


def flakes(d, n, alpha=215):
    for i in range(n):
        x = W - 155 + rng.randrange(138)
        y = 8 + rng.randrange(104)
        r = rng.choice((5, 6, 7, 8))
        for a in (0, 60, 120):
            ar = math.radians(a)
            jline(d, [(x - math.cos(ar) * r, y - math.sin(ar) * r),
                      (x + math.cos(ar) * r, y + math.sin(ar) * r)],
                  (190, 225, 250, alpha), w=1.6, seed=200 + i)


def stars(d, n, alpha=200):
    for i in range(n):
        x = W - 170 + rng.randrange(155)
        y = rng.randrange(105)
        r = rng.choice((3, 4, 5))
        jline(d, [(x - r, y), (x + r, y)], (250, 244, 214, alpha),
              w=1.4, seed=300 + i)
        jline(d, [(x, y - r), (x, y + r)], (250, 244, 214, alpha),
              w=1.4, seed=400 + i)


img = canvas()  # cloudy: one hand cloud, single layer
hand_cloud(img, CX, 62, 150, INK_M, 40)
save(img, "clouds")

img = canvas()  # clear: hand sun
hand_sun(ImageDraw.Draw(img, "RGBA"), CX + 18, 60, 104)
save(img, "sun")

img = canvas(); d = ImageDraw.Draw(img, "RGBA")
for i, y in enumerate((34, 66, 98)):  # fog: hand wavy bands
    pts = [(W - 198 + j * 14, y + int(3 * math.sin(j / 2.4 + i))) for j in range(14)]
    jline(d, pts, (255, 255, 255, 120 + i * 34), w=5.5, seed=70 + i, jit=1.6)
save(img, "fog")

img = canvas(); dots(d := ImageDraw.Draw(img, "RGBA"), 34, 150, (2, 3),
                     (170, 210, 245)); save(img, "drizzle")
img = canvas(); streaks(ImageDraw.Draw(img, "RGBA"), 10, 110, 26); save(img, "rain_light")
img = canvas(); streaks(ImageDraw.Draw(img, "RGBA"), 18, 140, 30); save(img, "rain")
img = canvas(); streaks(ImageDraw.Draw(img, "RGBA"), 34, 175, 40); save(img, "rain_heavy")

img = canvas(); d = ImageDraw.Draw(img, "RGBA")
streaks(d, 16, 120, 32)
bolt(d, CX + 34, 6, 128)
save(img, "storm")

img = canvas(); dots(ImageDraw.Draw(img, "RGBA"), 26, 240, (5, 6, 7)); save(img, "hail")
img = canvas(); flakes(ImageDraw.Draw(img, "RGBA"), 20); save(img, "snow")

img = canvas(); d = ImageDraw.Draw(img, "RGBA")  # frost crystal branches
for i in range(16):
    x = W - rng.choice((6, 14, 24)); y = rng.randrange(118)
    ln = rng.randrange(22, 58)
    jline(d, [(x, y), (x - ln, y + ln // 2)], (255, 255, 255, 150),
          w=2.0, seed=500 + i)
    jline(d, [(x - ln // 2, y + ln // 4), (x - ln // 2 - 11, y + ln // 4 - 13)],
          (255, 255, 255, 115), w=1.6, seed=600 + i)
flakes(d, 8, 170)
save(img, "frost")

img = canvas(); d = ImageDraw.Draw(img, "RGBA")  # heat: hand sun + wavy lines
hand_sun(d, CX + 42, 40, 62)
for i in range(3):
    pts = [(W - 196 + j * 13, 84 + i * 24 + int(6 * math.sin(j / 2.2 + i)))
           for j in range(15)]
    jline(d, pts, (240, 110, 60, 165), w=3.4, seed=80 + i, jit=1.5)
save(img, "heat")

img = canvas(); d = ImageDraw.Draw(img, "RGBA")  # wind hand arcs
for i, y in enumerate((38, 74, 110)):
    pts = [(W - 212 + j * 13, y - int(15 * math.sin(j / 15 * math.pi)))
           for j in range(16)]
    jline(d, pts, (90, 150, 170, 200), w=3.2, seed=90 + i, jit=1.4)
save(img, "wind")

img = canvas(); d = ImageDraw.Draw(img, "RGBA")  # rainbow hand arcs
for i, col in enumerate([(240, 110, 100), (245, 180, 80),
                         (120, 200, 130), (100, 160, 230)]):
    r = 92 - i * 14
    pts = [(CX + r * math.cos(math.radians(180 - j * 7.5)),
            128 - r * math.sin(math.radians(180 - j * 7.5)))
           for j in range(25)]
    jline(d, pts, col + (185,), w=6.5, seed=700 + i, jit=1.2)
save(img, "rainbow")

img = canvas(); d = ImageDraw.Draw(img, "RGBA")  # aurora ribbons + moon
for band, col in [(0, (90, 230, 170)), (34, (130, 120, 240))]:
    pts = [(W - 242 + j * 13, 30 + band + int(18 * math.sin(j / 3.1 + band)))
           for j in range(19)]
    pts2 = [(px, py + 32) for px, py in reversed(pts)]
    d.polygon([(x * SS, y * SS) for x, y in pts + pts2], fill=col + (58,))
    jline(d, pts, col + (190,), w=2.6, seed=800 + band, jit=1.6)
stars(d, 14)
hand_moon(img, CX + 40, 48, 24)
save(img, "aurora")

img = canvas(); stars(ImageDraw.Draw(img, "RGBA"), 13)
hand_moon(img, CX + 40, 50, 25); save(img, "moon_stars")
img = canvas(); stars(ImageDraw.Draw(img, "RGBA"), 30, 220)
hand_moon(img, CX + 40, 50, 25); save(img, "stars_dense")
img = canvas(); stars(ImageDraw.Draw(img, "RGBA"), 18); save(img, "stars")

img = Image.new("RGBA", (42 * SS, 42 * SS), (0, 0, 0, 0))  # sun dot, sketch ring
d = ImageDraw.Draw(img, "RGBA")
d.ellipse([2 * SS, 2 * SS, 40 * SS, 40 * SS], fill=(255, 196, 80, 62))
d.ellipse([10 * SS, 10 * SS, 32 * SS, 32 * SS], fill=(255, 190, 80, 238))
pts = [(21 + 10 * math.cos(i / 24 * 2 * math.pi),
        21 + 10 * math.sin(i / 24 * 2 * math.pi)) for i in range(25)]
jline(d, pts, (232, 150, 28, 255), w=1.8, seed=11, jit=0.5)
img.resize((42, 42), Image.LANCZOS).save(f"{OUT}/decor_sundot.png")
print("decor sundot")
print("done")

# Quantize sketch PNGs (128 colours) to keep the APK small; the jittery
# strokes otherwise triple the PNG size. widget_preview is handled apart.
import glob as _glob
for _f in _glob.glob(f"{OUT}/*.png"):
    if "widget_preview" in _f:
        continue
    Image.open(_f).convert("RGBA").quantize(
        colors=128, method=Image.FASTOCTREE).save(_f, optimize=True)
print("quantized")
