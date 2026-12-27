#!/usr/bin/env python3
"""v1.14 decor style generator: styles 1-9 x 18 weather keys.

Writes res/drawable-nodpi/decor_s{1..9}_{key}.png (270x144, transparent,
128-colour quantized). Style 10 (hand-drawn) keeps the existing decor_*.png
from make_hand_assets.py and is NOT regenerated.

One shared scene description (primitives, geometry aligned with
make_sky_assets.py / make_hand_assets.py: decor centred ~x196, right-top,
left city-name area kept light) is rendered nine ways:

 1 original  semi-transparent natural decor
 2 vivid     saturated, near-opaque, slightly bolder
 3 whisper   same shapes at ~1/4 alpha (barely there)
 4 fine line every fill becomes a thin outline / hairline stroke
 5 watercolor soft blurred washes, double-pass bleed
 6 neon      cyan/magenta/yellow glowing lines (halo + bright core)
 7 paper cut solid flat shapes with offset drop-shadow layer
 8 glow      soft radial glow top-right, alpha fading to lower-left
 9 particles shapes rebuilt from dotted particle trails / dot grids

Also writes two previews to ~/workspace/your_files/:
  WorldClockFlip-v114-styles-preview.png  (10 styles x storm/rain/sun)
  WorldClockFlip-v114-widget-styles.png   (v7 widget layout, 3 styles)
"""
import math, os, random
from PIL import Image, ImageDraw, ImageFilter, ImageChops, ImageFont

os.chdir(os.path.dirname(os.path.abspath(__file__)))
OUT = "res/drawable-nodpi"
PREVIEW_DIR = os.path.expanduser("~/workspace/your_files")
W, H, CX = 270, 144, 196
SS = 3  # supersample

KEYS = ["sun", "clouds", "rain", "rain_light", "rain_heavy", "drizzle",
        "snow", "storm", "hail", "fog", "heat", "wind", "rainbow",
        "aurora", "moon_stars", "stars", "stars_dense", "frost"]

STYLE_NAMES = {1: ("原版組合", "Original"), 2: ("鮮明版", "Vivid"),
               3: ("極淡版", "Whisper"), 4: ("細線版", "Fine Line"),
               5: ("水彩暈染", "Watercolor"), 6: ("霓虹夜光", "Neon Night"),
               7: ("剪紙拼貼", "Paper Cut"), 8: ("漸層光暈", "Gradient Glow"),
               9: ("點陣粒子", "Particles"), 10: ("日系手繪", "Hand Drawn")}

# ---------------------------------------------------------------- palettes
# role -> RGB per style. Roles: white cloud rain sun sunline bolt fog heat
# wind moon star frost snow hail aurora_g aurora_p rb1..rb4
BASE = dict(white=(255, 255, 255), cloud=(255, 255, 255), rain=(165, 205, 245),
            sun=(255, 205, 95), sunline=(232, 150, 28), bolt=(255, 205, 60),
            fog=(255, 255, 255), heat=(240, 110, 60), wind=(90, 150, 170),
            moon=(250, 240, 205), star=(250, 244, 214), frost=(255, 255, 255),
            snow=(255, 255, 255), hail=(255, 255, 255),
            aurora_g=(90, 230, 170), aurora_p=(130, 120, 240),
            rb1=(240, 110, 100), rb2=(245, 180, 80), rb3=(120, 200, 130),
            rb4=(100, 160, 230))
VIVID = dict(BASE, rain=(35, 140, 255), sun=(255, 175, 20), sunline=(245, 120, 0),
             bolt=(255, 195, 0), heat=(255, 75, 25), wind=(0, 165, 195),
             moon=(255, 230, 150), star=(255, 225, 90), snow=(210, 240, 255),
             hail=(190, 230, 255), frost=(190, 235, 255),
             aurora_g=(0, 235, 155), aurora_p=(155, 80, 255),
             rb1=(245, 60, 55), rb2=(255, 165, 0), rb3=(30, 205, 90),
             rb4=(30, 130, 255))
FINE = dict(BASE, white=(150, 172, 190), cloud=(130, 155, 175),
            rain=(85, 150, 215), sun=(255, 215, 130), sunline=(225, 140, 25),
            fog=(150, 168, 182), snow=(140, 185, 225), hail=(130, 180, 220),
            frost=(150, 195, 225), star=(235, 195, 95), moon=(235, 205, 130),
            aurora_g=(60, 200, 150), aurora_p=(140, 120, 235))
WATER = dict(BASE, rain=(110, 165, 220), sun=(255, 185, 85),
             sunline=(240, 150, 55), bolt=(250, 185, 55), heat=(245, 125, 70),
             wind=(110, 175, 195), aurora_g=(95, 220, 175),
             aurora_p=(150, 135, 240), snow=(255, 255, 255),
             hail=(255, 255, 255), frost=(255, 255, 255))
NEON = dict(white=(0, 240, 255), cloud=(0, 225, 255), rain=(0, 225, 255),
            sun=(255, 235, 0), sunline=(255, 0, 200), bolt=(255, 235, 0),
            fog=(190, 250, 255), heat=(255, 110, 0), wind=(0, 240, 255),
            moon=(255, 240, 120), star=(255, 0, 200), frost=(0, 240, 255),
            snow=(120, 245, 255), hail=(0, 240, 255),
            aurora_g=(0, 255, 170), aurora_p=(255, 0, 220),
            rb1=(255, 45, 120), rb2=(255, 190, 0), rb3=(0, 255, 140),
            rb4=(0, 190, 255))
PAPER = dict(VIVID, cloud=(255, 255, 255), fog=(255, 255, 255),
             snow=(255, 255, 255), hail=(235, 248, 255), rain=(70, 155, 240),
             wind=(70, 170, 195), star=(255, 215, 80), moon=(255, 238, 180),
             frost=(235, 248, 255))
PARTICLE = dict(VIVID, white=(255, 255, 255), cloud=(255, 255, 255),
                fog=(255, 255, 255), snow=(255, 255, 255),
                hail=(220, 242, 255), frost=(220, 245, 255),
                star=(255, 240, 190), moon=(255, 240, 200))

PALETTES = {1: BASE, 2: VIVID, 3: BASE, 4: FINE, 5: WATER, 6: NEON,
            7: PAPER, 8: BASE, 9: PARTICLE}
ALPHA_SCALE = {1: 1.0, 2: 1.45, 3: 0.32, 4: 1.05, 5: 0.95, 6: 1.5,
               7: 2.2, 8: 0.95, 9: 1.35}
WIDTH_SCALE = {1: 1.0, 2: 1.3, 3: 0.9, 4: 1.0, 5: 1.55, 6: 1.0,
               7: 1.55, 8: 1.05, 9: 1.0}
# dominant glow colour per key (style 8)
GLOW = dict(sun=(255, 190, 80), clouds=(200, 225, 250), rain=(140, 190, 240),
            rain_light=(140, 190, 240), rain_heavy=(110, 165, 230),
            drizzle=(160, 205, 240), snow=(210, 238, 255), storm=(255, 205, 80),
            hail=(200, 232, 255), fog=(235, 242, 248), heat=(255, 150, 80),
            wind=(140, 210, 225), rainbow=(255, 190, 130),
            aurora=(90, 230, 170), moon_stars=(250, 235, 180),
            stars=(250, 240, 200), stars_dense=(250, 240, 200),
            frost=(210, 240, 255))

# ---------------------------------------------------------------- scenes
# Primitive tuples (final-size coordinates):
#  line   (pts, width, role, alpha)
#  poly   (pts, role, alpha)                 filled polygon (bolt/aurora band)
#  arc    (bbox, start, end, width, role, alpha)
#  rrect  (bbox, radius, role, alpha)        fog band
#  dot    (x, y, r, role, alpha, ring?)      ring=True -> hollow ring (hail)
#  star   (x, y, r, role, alpha)             4-point sparkle
#  flake  (x, y, r, role, alpha)             6-arm snowflake
#  cloud  (cx, cy, w, h, alpha)
#  moon   (cx, cy, r, alpha)
#  sun    (cx, cy, r, alpha)                 disc + 8 rays

def scene(key):
    rng = random.Random("decor-" + key)  # same layout in every style
    P = []

    def streaks(n, alpha, length):
        for _ in range(n):
            x = W - 148 + rng.randrange(130)
            y = rng.randrange(86)
            P.append(("line", [(x, y), (x - 8, y + length)], 3.2, "rain", alpha))

    def dots(n, alpha, radii, role, ring=False):
        for _ in range(n):
            x = W - 158 + rng.randrange(140)
            y = rng.randrange(104)
            P.append(("dot", x, y, rng.choice(radii), role, alpha, ring))

    def flakes(n, alpha=215):
        for _ in range(n):
            x = W - 152 + rng.randrange(134)
            y = 10 + rng.randrange(100)
            P.append(("flake", x, y, rng.choice((5, 6, 7)), "snow", alpha))

    def stars(n, alpha=200, x0=100):
        for _ in range(n):
            x = x0 + rng.randrange(W - 14 - x0)
            y = rng.randrange(102)
            P.append(("star", x, y, rng.choice((3.5, 4.5, 5.5)), "star", alpha))

    def bolt(cx, cy, size):
        bp = [(cx + size * .06, cy + size * .02), (cx - size * .16, cy + size * .36),
              (cx + size * .005, cy + size * .36), (cx - size * .08, cy + size * .62),
              (cx + size * .20, cy + size * .27), (cx + size * .03, cy + size * .27)]
        P.append(("poly", bp, "bolt", 240))

    if key == "sun":
        P.append(("sun", CX + 18, 60, 25, 235))
    elif key == "clouds":
        P.append(("cloud", CX, 62, 148, 88, 150))
        P.append(("cloud", CX - 52, 88, 92, 54, 90))
    elif key == "drizzle":
        dots(36, 165, (2, 2.6, 3.2), "rain")
    elif key == "rain_light":
        streaks(10, 130, 26)
    elif key == "rain":
        streaks(18, 160, 30)
    elif key == "rain_heavy":
        streaks(34, 195, 40)
    elif key == "storm":
        streaks(16, 145, 32)
        bolt(CX + 34, 8, 128)
    elif key == "hail":
        dots(26, 245, (4.6, 5.6, 6.6), "hail", ring=True)
    elif key == "snow":
        flakes(20)
        dots(14, 170, (2, 2.6), "snow")
    elif key == "fog":
        for i, y in enumerate((26, 58, 90)):
            P.append(("rrect", (W - 192 + i * 14, y, W - 16, y + 17), 8,
                      "fog", 95 + i * 38))
    elif key == "heat":
        P.append(("sun", CX + 42, 38, 16, 235))
        for i in range(3):
            pts = [(84 + j * 12.5, 82 + i * 24 + 6 * math.sin(j / 2.2 + i))
                   for j in range(15)]
            P.append(("line", pts, 3.6, "heat", 175))
    elif key == "wind":
        for i, y in enumerate((38, 74, 110)):
            pts = [(78 + j * 12.2, y - 15 * math.sin(j / 15 * math.pi))
                   for j in range(16)]
            P.append(("line", pts, 3.4, "wind", 200))
            # curl at the right end
            cx, cy = 78 + 15 * 12.2, y - 2
            curl = [(cx + 9 * math.cos(math.radians(a)),
                     cy - 9 + 9 * math.sin(math.radians(a)))
                    for a in range(90, 391, 30)]
            P.append(("line", curl, 3.0, "wind", 185))
    elif key == "rainbow":
        for i, role in enumerate(("rb1", "rb2", "rb3", "rb4")):
            r = 92 - i * 14
            P.append(("arc", (CX - r, 128 - r, CX + r, 128 + r), 180, 360,
                      11, role, 165))
        P.append(("cloud", CX - 74, 122, 74, 42, 120))
        P.append(("cloud", CX + 72, 122, 74, 42, 120))
    elif key == "aurora":
        for band, role in ((0, "aurora_g"), (34, "aurora_p")):
            top = [(92 + j * 9.4, 26 + band + 16 * math.sin(j / 3.1 + band))
                   for j in range(19)]
            P.append(("poly", top + [(x, y + 30) for x, y in reversed(top)],
                      role, 105))
            P.append(("line", top, 2.8, role, 215))
        stars(13, 190, x0=104)
        P.append(("moon", CX + 40, 46, 23, 240))
    elif key == "moon_stars":
        stars(13)
        P.append(("moon", CX + 40, 50, 25, 240))
    elif key == "stars_dense":
        stars(30, 225)
        P.append(("moon", CX + 40, 50, 25, 240))
    elif key == "stars":
        stars(18)
    elif key == "frost":
        for _ in range(13):
            x = W - rng.choice((5, 13, 23))
            y = rng.randrange(116)
            ln = rng.randrange(24, 58)
            dy = int(ln * rng.uniform(0.2, 0.75))
            P.append(("line", [(x, y), (x - ln, y + dy)], 2.0, "frost", 175))
            P.append(("line", [(x - ln // 2, y + dy // 2),
                               (x - ln // 2 - 11, y + dy // 2 - 13)],
                      1.9, "frost", 140))
        for _ in range(7):  # top edge crystals
            x = 150 + rng.randrange(112)
            ln = rng.randrange(18, 40)
            P.append(("line", [(x, 2), (x - ln // 2, 2 + ln)], 2.2, "frost", 150))
        flakes(7, 180)
    else:
        raise ValueError(key)
    return P

# ---------------------------------------------------------------- drawing
def _col(style, role, alpha, mode):
    if mode == "shadow":
        return (28, 38, 66, 88)
    a = int(min(255, alpha * ALPHA_SCALE[style]))
    if mode == "glow":
        a = int(a * 0.4)
    return PALETTES[style][role] + (a,)


def _w(style, width, mode):
    if style == 4:
        w = min(width, 1.5)
    elif style == 7:
        w = max(3.6, width * WIDTH_SCALE[style])
    else:
        w = width * WIDTH_SCALE[style]
    if mode == "glow":
        w += 5.5
    return max(1, int(round(w * SS)))


def _sc(pts, dx, dy):
    return [((x + dx) * SS, (y + dy) * SS) for x, y in pts]


def cloud_mask(cx, cy, w, h):
    m = Image.new("L", (W * SS, H * SS), 0)
    d = ImageDraw.Draw(m)
    for fx, fy, frx, fry in ((0.27, 0.62, 0.25, 0.30), (0.48, 0.42, 0.26, 0.40),
                             (0.72, 0.55, 0.24, 0.33), (0.50, 0.70, 0.42, 0.24)):
        ex, ey = cx + (fx - 0.5) * w, cy + (fy - 0.5) * h
        d.ellipse([(ex - frx * w) * SS, (ey - fry * h) * SS,
                   (ex + frx * w) * SS, (ey + fry * h) * SS], fill=255)
    return m


def moon_mask(cx, cy, r):
    m = Image.new("L", (W * SS, H * SS), 0)
    ImageDraw.Draw(m).ellipse([(cx - r) * SS, (cy - r) * SS,
                               (cx + r) * SS, (cy + r) * SS], fill=255)
    cut = Image.new("L", (W * SS, H * SS), 0)
    ImageDraw.Draw(cut).ellipse([(cx - r + r * .78) * SS, (cy - r - r * .32) * SS,
                                 (cx + r + r * .78) * SS, (cy + r - r * .32) * SS],
                                fill=255)
    return ImageChops.subtract(m, cut)


def _paste_mask(img, mask, rgba, dx=0, dy=0):
    lay = Image.new("RGBA", mask.size, rgba[:3] + (255,))
    lay.putalpha(mask.point(lambda a: a * rgba[3] // 255))
    if dx or dy:
        shifted = Image.new("RGBA", mask.size, (0, 0, 0, 0))
        shifted.paste(lay, (int(dx * SS), int(dy * SS)))
        lay = shifted
    img.alpha_composite(lay)


def _ring(mask, px):
    dil = mask.filter(ImageFilter.MaxFilter(int(px * SS) | 1))
    return ImageChops.subtract(dil, mask)


def draw_prim(img, prim, style, mode="normal"):
    """mode: normal | shadow (paper-cut offset layer) | glow (neon halo)"""
    d = ImageDraw.Draw(img, "RGBA")
    dx, dy = (3.2, 4.0) if mode == "shadow" else (0, 0)
    kind = prim[0]

    if kind == "line":
        _, pts, width, role, alpha = prim
        d.line(_sc(pts, dx, dy), fill=_col(style, role, alpha, mode),
               width=_w(style, width, mode), joint="curve")
        if style == 7 and mode == "normal":  # rounded caps
            r = _w(style, width, mode) / 2
            for x, y in (pts[0], pts[-1]):
                d.ellipse([x * SS - r, y * SS - r, x * SS + r, y * SS + r],
                          fill=_col(style, role, alpha, mode))
    elif kind == "poly":
        _, pts, role, alpha = prim
        if style == 4 and mode == "normal":
            d.line(_sc(pts + [pts[0]], dx, dy),
                   fill=_col(style, role, alpha, mode),
                   width=_w(style, 2, mode), joint="curve")
        else:
            d.polygon(_sc(pts, dx, dy), fill=_col(style, role, alpha, mode))
    elif kind == "arc":
        _, (x0, y0, x1, y1), a0, a1, width, role, alpha = prim
        d.arc([(x0 + dx) * SS, (y0 + dy) * SS, (x1 + dx) * SS, (y1 + dy) * SS],
              a0, a1, fill=_col(style, role, alpha, mode),
              width=_w(style, width, mode))
    elif kind == "rrect":
        _, (x0, y0, x1, y1), rad, role, alpha = prim
        if style == 4 and mode == "normal":
            ym = (y0 + y1) / 2
            d.line(_sc([(x0 + 4, ym), (x1 - 4, ym)], dx, dy),
                   fill=_col(style, role, alpha + 115, mode),
                   width=_w(style, 2, mode))
        else:
            d.rounded_rectangle([(x0 + dx) * SS, (y0 + dy) * SS,
                                 (x1 + dx) * SS, (y1 + dy) * SS],
                                radius=rad * SS,
                                fill=_col(style, role, alpha, mode))
    elif kind == "dot":
        _, x, y, r, role, alpha, ring = prim
        if style == 7:
            r *= 1.3
        elif style == 5:
            r *= 1.8
        elif mode == "glow":
            r += 3
        bbox = [(x + dx - r) * SS, (y + dy - r) * SS,
                (x + dx + r) * SS, (y + dy + r) * SS]
        if (ring and style != 7) or style == 4:
            d.ellipse(bbox, outline=_col(style, role, alpha, mode),
                      width=_w(style, 2, mode))
            if ring and style in (2, 6):  # hard core inside the ring
                rr = r * 0.42
                d.ellipse([(x - rr) * SS, (y - rr) * SS,
                           (x + rr) * SS, (y + rr) * SS],
                          fill=_col(style, role, alpha, mode))
        else:
            d.ellipse(bbox, fill=_col(style, role, alpha, mode))
    elif kind == "star":
        _, x, y, r, role, alpha = prim
        if style == 4:
            for pts in ([(x - r, y), (x + r, y)], [(x, y - r), (x, y + r)]):
                d.line(_sc(pts, dx, dy), fill=_col(style, role, alpha, mode),
                       width=_w(style, 1.6, mode))
        else:
            rr = r * (1.35 if style == 7 else 1.0) + (3 if mode == "glow" else 0)
            pts = []
            for i in range(8):
                a = i * math.pi / 4
                rad = rr if i % 2 == 0 else rr * 0.34
                pts.append((x + rad * math.cos(a), y + rad * math.sin(a)))
            d.polygon(_sc(pts, dx, dy), fill=_col(style, role, alpha, mode))
    elif kind == "flake":
        _, x, y, r, role, alpha = prim
        for a in (0, 60, 120):
            ar = math.radians(a)
            d.line(_sc([(x - math.cos(ar) * r, y - math.sin(ar) * r),
                        (x + math.cos(ar) * r, y + math.sin(ar) * r)], dx, dy),
                   fill=_col(style, role, alpha, mode),
                   width=_w(style, 2.0, mode))
        if style in (2, 7):
            rr = 1.8 if style == 7 else 1.3
            d.ellipse([(x + dx - rr) * SS, (y + dy - rr) * SS,
                       (x + dx + rr) * SS, (y + dy + rr) * SS],
                      fill=_col(style, role, alpha, mode))
    elif kind == "cloud":
        _, cx, cy, w, h, alpha = prim
        mask = cloud_mask(cx, cy, w, h)
        if style == 4 and mode == "normal":
            _paste_mask(img, _ring(mask, 1.5), _col(style, "cloud", alpha + 85, mode))
        elif style == 6:
            _paste_mask(img, mask, _col(style, "cloud", 20, mode), dx, dy)
            _paste_mask(img, _ring(mask, 2.2 if mode == "glow" else 1.6),
                        _col(style, "cloud", 235, mode), dx, dy)
        else:
            a = 255 if style == 7 else alpha
            _paste_mask(img, mask, _col(style, "cloud", a, mode), dx, dy)
            if style in (1, 2, 8) and mode == "normal":  # soft rim
                _paste_mask(img, _ring(mask, 1.4),
                            (150, 170, 188, 110 if style == 1 else 150))
    elif kind == "moon":
        _, cx, cy, r, alpha = prim
        mask = moon_mask(cx, cy, r)
        if style == 4 and mode == "normal":
            _paste_mask(img, _ring(mask, 1.5), _col(style, "moon", 240, mode))
        elif style == 6:
            _paste_mask(img, mask, _col(style, "moon", 12, mode), dx, dy)
            _paste_mask(img, _ring(mask, 2.2 if mode == "glow" else 1.6),
                        _col(style, "moon", 240, mode), dx, dy)
        else:
            _paste_mask(img, mask, _col(style, "moon", alpha, mode), dx, dy)
    elif kind == "sun":
        _, cx, cy, r, alpha = prim
        fill = _col(style, "sun", alpha, mode)
        line = _col(style, "sunline", alpha, mode)
        for k in range(8):
            a = math.radians(k * 45 + 8)
            x0, y0 = cx + math.cos(a) * r * 1.38, cy + math.sin(a) * r * 1.38
            x1, y1 = cx + math.cos(a) * r * 1.95, cy + math.sin(a) * r * 1.95
            if style == 7 and mode != "glow":  # triangular paper rays
                px, py = math.cos(a + 1.57) * r * .30, math.sin(a + 1.57) * r * .30
                d.polygon(_sc([(x0 + px, y0 + py), (x0 - px, y0 - py), (x1, y1)],
                              dx, dy), fill=line)
            else:
                d.line(_sc([(x0, y0), (x1, y1)], dx, dy), fill=line,
                       width=_w(style, max(2.4, r * .13), mode))
        bbox = [(cx + dx - r) * SS, (cy + dy - r) * SS,
                (cx + dx + r) * SS, (cy + dy + r) * SS]
        if style in (4, 6):
            if style == 6:
                d.ellipse(bbox, fill=_col(style, "sun", 38, mode))
            d.ellipse(bbox, outline=line if style == 4 else fill,
                      width=_w(style, 2.4, mode))
        else:
            d.ellipse(bbox, fill=fill)
            if style in (1, 2, 8) and mode == "normal":
                d.ellipse(bbox, outline=line, width=_w(style, 2.2, mode))
    else:
        raise ValueError(kind)

# ------------------------------------------------------- particles (style 9)
def _pts_along(pts, step=6.5):
    out = []
    for (x0, y0), (x1, y1) in zip(pts, pts[1:]):
        n = max(1, int(math.hypot(x1 - x0, y1 - y0) / step))
        for i in range(n):
            out.append((x0 + (x1 - x0) * i / n, y0 + (y1 - y0) * i / n))
    out.append(pts[-1])
    return out


def _mask_grid(mask_ss, step=7.5):
    """Dot centres on a staggered grid inside a supersampled mask."""
    small = mask_ss.resize((W, H), Image.LANCZOS)
    px = small.load()
    out, row = [], 0
    y = step / 2
    while y < H:
        x = step / 2 + (step / 2 if row % 2 else 0)
        while x < W:
            if px[int(x), int(y)] > 110:
                out.append((x, y))
            x += step
        y += step * 0.88
        row += 1
    return out


def draw_particles(img, prims):
    style = 9
    d = ImageDraw.Draw(img, "RGBA")

    def dot(x, y, r, role, alpha):
        d.ellipse([(x - r) * SS, (y - r) * SS, (x + r) * SS, (y + r) * SS],
                  fill=_col(style, role, alpha, "normal"))

    for prim in prims:
        kind = prim[0]
        if kind == "line":
            _, pts, width, role, alpha = prim
            for x, y in _pts_along(pts, 6.2):
                dot(x, y, 1.85, role, alpha)
        elif kind == "poly":
            _, pts, role, alpha = prim
            m = Image.new("L", (W * SS, H * SS), 0)
            ImageDraw.Draw(m).polygon(_sc(pts, 0, 0), fill=255)
            for x, y in _mask_grid(m, 6.4):
                dot(x, y, 1.95, role, alpha)
            for x, y in _pts_along(pts + [pts[0]], 6.0):
                dot(x, y, 1.7, role, alpha)
        elif kind == "arc":
            _, (x0, y0, x1, y1), a0, a1, width, role, alpha = prim
            cx, cy, r = (x0 + x1) / 2, (y0 + y1) / 2, (x1 - x0) / 2
            for rr in (r - width / 4, r + width / 4):
                n = max(6, int(rr * math.radians(a1 - a0) / 7))
                for i in range(n + 1):
                    a = math.radians(a0 + (a1 - a0) * i / n)
                    dot(cx + rr * math.cos(a), cy + rr * math.sin(a),
                        1.9, role, alpha)
        elif kind == "rrect":
            _, (x0, y0, x1, y1), rad, role, alpha = prim
            m = Image.new("L", (W * SS, H * SS), 0)
            ImageDraw.Draw(m).rounded_rectangle(
                [x0 * SS, y0 * SS, x1 * SS, y1 * SS], radius=rad * SS, fill=255)
            for x, y in _mask_grid(m, 7.2):
                dot(x, y, 1.85, role, alpha + 40)
        elif kind == "dot":
            _, x, y, r, role, alpha, ring = prim
            if ring:  # hail: ring of particles + core
                for i in range(7):
                    a = i / 7 * 2 * math.pi
                    dot(x + r * .8 * math.cos(a), y + r * .8 * math.sin(a),
                        1.55, role, alpha)
                dot(x, y, 1.7, role, alpha)
            else:
                dot(x, y, max(1.7, r * .72), role, alpha)
        elif kind == "star":
            _, x, y, r, role, alpha = prim
            dot(x, y, 2.0, role, alpha)
            for a in (0, 90, 180, 270):
                ar = math.radians(a)
                dot(x + r * math.cos(ar), y + r * math.sin(ar), 1.25, role, alpha)
        elif kind == "flake":
            _, x, y, r, role, alpha = prim
            dot(x, y, 1.8, role, alpha)
            for a in (0, 60, 120, 180, 240, 300):
                ar = math.radians(a)
                dot(x + r * .62 * math.cos(ar), y + r * .62 * math.sin(ar),
                    1.45, role, alpha)
                dot(x + r * math.cos(ar), y + r * math.sin(ar), 1.25, role, alpha)
        elif kind == "cloud":
            _, cx, cy, w, h, alpha = prim
            mask = cloud_mask(cx, cy, w, h)
            for x, y in _mask_grid(_ring(mask, 2.0), 6.6):
                dot(x, y, 1.9, "cloud", 235)
            for x, y in _mask_grid(mask, 11.5):
                dot(x, y, 1.55, "cloud", 150)
        elif kind == "moon":
            _, cx, cy, r, alpha = prim
            for x, y in _mask_grid(moon_mask(cx, cy, r), 6.6):
                dot(x, y, 1.95, "moon", alpha)
        elif kind == "sun":
            _, cx, cy, r, alpha = prim
            for i in range(22):
                a = i / 22 * 2 * math.pi
                dot(cx + r * math.cos(a), cy + r * math.sin(a), 2.0, "sun", alpha)
            for i in range(10):
                a = i / 10 * 2 * math.pi + .3
                dot(cx + r * .55 * math.cos(a), cy + r * .55 * math.sin(a),
                    1.6, "sun", alpha)
            dot(cx, cy, 2.1, "sun", alpha)
            for k in range(8):
                a = math.radians(k * 45 + 8)
                for t in (1.42, 1.68, 1.94):
                    dot(cx + math.cos(a) * r * t, cy + math.sin(a) * r * t,
                        1.85, "sunline", alpha)
        else:
            raise ValueError(kind)

# ---------------------------------------------------------------- render
def render(style, key):
    prims = scene(key)
    img = Image.new("RGBA", (W * SS, H * SS), (0, 0, 0, 0))

    if style == 9:
        draw_particles(img, prims)
    elif style == 7:  # shadow layer first, then solid shapes
        for p in prims:
            draw_prim(img, p, style, "shadow")
        for p in prims:
            draw_prim(img, p, style)
    elif style == 6:  # blurred halo under bright core
        glow = Image.new("RGBA", img.size, (0, 0, 0, 0))
        for p in prims:
            draw_prim(glow, p, style, "glow")
        img.alpha_composite(glow.filter(ImageFilter.GaussianBlur(2.6 * SS)))
        for p in prims:
            draw_prim(img, p, style)
    elif style == 5:  # watercolor: wide soft wash + lighter second pass
        wash = Image.new("RGBA", img.size, (0, 0, 0, 0))
        for p in prims:
            draw_prim(wash, p, style)
        img.alpha_composite(wash.filter(ImageFilter.GaussianBlur(2.0 * SS)))
        top = wash.filter(ImageFilter.GaussianBlur(1.1 * SS))
        top.putalpha(top.getchannel("A").point(lambda a: int(a * .55)))
        img.alpha_composite(top)
    elif style == 8:  # radial glow + decor, alpha fading to lower-left
        import numpy as np
        yy, xx = np.mgrid[0:H * SS, 0:W * SS]
        fall = np.exp(-(((xx / SS - 228) / 104.0) ** 2 +
                        ((yy / SS - 26) / 76.0) ** 2))
        glow = Image.new("RGBA", img.size, GLOW[key] + (255,))
        glow.putalpha(Image.fromarray((fall * 74).astype("uint8")))
        img.alpha_composite(glow)
        for p in prims:
            draw_prim(img, p, style)
        # diagonal fade mask: strong top-right, gentle lower-left
        gx = Image.linear_gradient("L").resize((W * SS, H * SS))
        gy = Image.linear_gradient("L").rotate(90, expand=True).resize(img.size)
        fade = ImageChops.add(gx.point(lambda a: int(a * .62)),
                              gy.point(lambda a: 255 - int(a * .38)))
        img.putalpha(ImageChops.multiply(img.getchannel("A"), fade))
    else:  # 1 original / 2 vivid / 3 whisper / 4 fine line
        for p in prims:
            draw_prim(img, p, style)

    return img.resize((W, H), Image.LANCZOS)


def decor_path(style, key):
    if style == 10:
        return f"{OUT}/decor_{key}.png"
    return f"{OUT}/decor_s{style}_{key}.png"


def generate_assets():
    total = 0
    for style in range(1, 10):
        for key in KEYS:
            img = render(style, key)
            path = decor_path(style, key)
            # libimagequant keeps the soft styles' gradients smooth at
            # 128 colours; FASTOCTREE bands them into contour rings.
            method = 3 if style == 8 else Image.FASTOCTREE
            img.quantize(colors=128, method=method).save(path, optimize=True)
            total += os.path.getsize(path)
    print(f"assets: {9 * len(KEYS)} files, {total} bytes "
          f"({total / 1024:.1f} KiB, avg {total / (9 * len(KEYS)):.0f} B)")
    return total

# ---------------------------------------------------------------- previews
CJK = "/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc"
CJK_B = "/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc"
LAT = "/usr/share/fonts/truetype/noto/NotoSansDisplay-%s.ttf"


def font(path, size):
    return ImageFont.truetype(path, size)


def gradient(w, h, top, bot):
    img = Image.new("RGB", (w, h))
    d = ImageDraw.Draw(img)
    for y in range(h):
        t = y / max(1, h - 1)
        d.line([(0, y), (w, y)],
               fill=tuple(int(top[i] + (bot[i] - top[i]) * t) for i in range(3)))
    return img.convert("RGBA")


def rounded_card(w, h, top, bot, radius=26):
    card = gradient(w, h, top, bot)
    mask = Image.new("L", (w, h), 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, w - 1, h - 1],
                                           radius=radius, fill=255)
    card.putalpha(mask)
    return card, mask


def paste_decor(card, mask, style, key, frac=1.0):
    """Decor clipped to the card's rounded shape. frac<1 anchors a
    narrower decor box to the top-right, as the real 72x37dp widget
    ImageView does."""
    dec = Image.open(decor_path(style, key)).convert("RGBA")
    dw = int(card.width * frac)
    dec = dec.resize((dw, int(dw * H / W)), Image.LANCZOS)
    layer = Image.new("RGBA", card.size, (0, 0, 0, 0))
    layer.alpha_composite(dec, (card.width - dw, 0))
    layer.putalpha(ImageChops.multiply(layer.getchannel("A"), mask))
    card.alpha_composite(layer)


def preview_styles():
    cols = [("storm", "SINGAPORE", "STORM", (52, 48, 92), (26, 26, 56), True),
            ("rain", "TAIPEI", "RAIN", (148, 140, 168), (196, 150, 148), False),
            ("sun", "BANGKOK", "SUN", (255, 224, 172), (255, 182, 122), False)]
    cw, ch, gap, label_w, pad, title_h = 360, 192, 16, 208, 24, 96
    row_h = ch + 24
    Wd = pad * 2 + label_w + 3 * cw + 2 * gap
    Hd = title_h + 10 * row_h + pad
    img = Image.new("RGBA", (Wd, Hd), (32, 44, 58, 255))
    d = ImageDraw.Draw(img, "RGBA")
    d.text((pad, 22), "WEATHER DECOR STYLES  v1.14", font=font(LAT % "Bold", 34),
           fill=(255, 255, 255, 255))
    d.text((pad, 62), "十種風格 × storm / rain / sun 對照（風格10 = 既有手繪 decor）",
           font=font(CJK, 19), fill=(180, 198, 214, 255))
    for row, style in enumerate(range(1, 11)):
        y = title_h + row * row_h
        if row % 2 == 0:
            d.rounded_rectangle([12, y - 8, Wd - 12, y + ch + 8], radius=20,
                                fill=(40, 54, 70, 255))
        cy = y + ch // 2
        d.ellipse([pad, cy - 23, pad + 46, cy + 23], fill=(240, 164, 60, 255))
        d.text((pad + 23, cy), str(style), font=font(LAT % "Bold", 22),
               fill=(40, 44, 52, 255), anchor="mm")
        cn, en = STYLE_NAMES[style]
        d.text((pad + 60, cy - 24), cn, font=font(CJK_B, 25),
               fill=(255, 255, 255, 255))
        d.text((pad + 60, cy + 8), en, font=font(LAT % "Regular", 17),
               fill=(170, 188, 204, 255))
        for ci, (key, city, label, top, bot, dark) in enumerate(cols):
            x = pad + label_w + ci * (cw + gap)
            card, mask = rounded_card(cw, ch, top, bot)
            paste_decor(card, mask, style, key)
            cd = ImageDraw.Draw(card, "RGBA")
            ink = (255, 255, 255, 255) if dark else (38, 48, 62, 255)
            cd.rounded_rectangle([18, 16, 52, 21], radius=2,
                                 fill=(240, 164, 60, 255))
            cd.text((18, 28), city, font=font(LAT % "Bold", 21), fill=ink)
            cd.text((18, ch - 36), label, font=font(LAT % "SemiBold", 16),
                    fill=ink)
            img.alpha_composite(card, (x, y))
    path = f"{PREVIEW_DIR}/WorldClockFlip-v114-styles-preview.png"
    img.convert("RGB").save(path, optimize=True)
    print("preview", path, img.size)
    return path


def widget(style):
    """v7 layout mock: dark home panel + flip clock + two city cards.
    Barcelona card wears the style's rain decor, Devine its sun decor."""
    w, h = 1120, 548
    img, mask = rounded_card(w, h, (58, 84, 104), (34, 52, 70), radius=36)
    d = ImageDraw.Draw(img, "RGBA")
    WHT, MUT, AMB, INK, CMUT = ((255, 255, 255, 255), (196, 212, 224, 255),
                                (240, 164, 60, 255), (34, 48, 62, 255),
                                (102, 116, 128, 255))
    d.text((40, 30), "LANTIAN VILLAGE · TAIWAN", font=font(LAT % "SemiBold", 27),
           fill=WHT)
    d.rounded_rectangle([40, 68, 92, 74], radius=3, fill=AMB)
    d.text((w - 40, 30), "SUN 27 DEC", font=font(LAT % "SemiBold", 27),
           fill=MUT, anchor="ra")
    d.text((40, 96), "15°", font=font(LAT % "Light", 118), fill=WHT)
    d.rounded_rectangle([292, 104, 362, 232], radius=34,
                        fill=(255, 255, 255, 46), outline=(255, 255, 255, 110),
                        width=2)
    d.text((327, 118), "13°", font=font(LAT % "SemiBold", 30), fill=WHT,
           anchor="ma")
    d.line([(327, 158), (327, 182)], fill=AMB, width=3)
    d.text((327, 188), "19°", font=font(LAT % "SemiBold", 30), fill=WHT,
           anchor="ma")
    # simple cloud outline icon
    cm = cloud_mask(448 / SS * 1.0, 168 / SS * 1.0, 128 / SS, 84 / SS)
    # cloud_mask works in decor coords; rebuild at widget scale instead:
    cm = Image.new("L", (w, h), 0)
    cd = ImageDraw.Draw(cm)
    for ex, ey, rx, ry in ((418, 182, 34, 22), (450, 162, 38, 30),
                           (484, 180, 32, 24), (450, 190, 58, 18)):
        cd.ellipse([ex - rx, ey - ry, ex + rx, ey + ry], fill=255)
    ring = ImageChops.subtract(cm.filter(ImageFilter.MaxFilter(5)), cm)
    lay = Image.new("RGBA", (w, h), (240, 247, 252, 255))
    lay.putalpha(ring)
    img.alpha_composite(lay)
    d = ImageDraw.Draw(img, "RGBA")
    d.text((40, 238), "OVERCAST · FEELS 14°", font=font(LAT % "SemiBold", 25),
           fill=WHT)
    for i, num in enumerate(("23", "55")):  # flip tiles
        x = 612 + i * 252
        d.rounded_rectangle([x, 92, x + 228, 292], radius=30,
                            fill=(250, 250, 248, 255))
        d.rounded_rectangle([x, 272, x + 228, 292], radius=12,
                            fill=(214, 218, 220, 255))
        d.text((x + 114, 112), num, font=font(LAT % "Bold", 138), fill=INK,
               anchor="ma")
        d.line([(x + 6, 196), (x + 222, 196)], fill=(170, 180, 188, 255),
               width=2)
        for hx in (x + 8, x + 220):
            d.ellipse([hx - 5, 191, hx + 5, 201], fill=(150, 162, 172, 255))
    cards = [("BARCELONA", "SPAIN", "27 DEC · -7H", "16:55", "14°", "CLOUDY",
              "rain", (255, 226, 196), (255, 196, 162)),
             ("DEVINE", "TEXAS, USA", "27 DEC · -14H", "09:55", "11°", "CLEAR",
              "sun", (214, 234, 246), (238, 246, 238))]
    for i, (city, region, date, time, temp, cond, key, top, bot) in enumerate(cards):
        x = 40 + i * 540
        card, cmask = rounded_card(500, 196, top, bot, radius=30)
        paste_decor(card, cmask, style, key, frac=0.44)
        cd = ImageDraw.Draw(card, "RGBA")
        cd.text((28, 20), city, font=font(LAT % "Bold", 36), fill=INK)
        cd.text((28, 68), region, font=font(LAT % "SemiBold", 21), fill=CMUT)
        cd.text((472, 68), date, font=font(LAT % "SemiBold", 21), fill=CMUT,
                anchor="ra")
        cd.line([(28, 104), (472, 104)], fill=(160, 168, 176, 160), width=2)
        cd.text((28, 116), time, font=font(LAT % "SemiBold", 62), fill=INK)
        cd.line([(252, 124), (252, 182)], fill=AMB, width=4)
        cd.text((272, 118), temp, font=font(LAT % "Bold", 36), fill=INK)
        cd.text((272, 158), cond, font=font(LAT % "SemiBold", 20), fill=CMUT)
        img.alpha_composite(card, (x, 324))
    return img


def preview_widget():
    styles = [6, 7, 9]
    pad, label_h, gap = 28, 58, 26
    one = widget(styles[0])
    Wd = one.width + pad * 2
    Hd = pad + len(styles) * (label_h + one.height) + (len(styles) - 1) * gap + pad
    img = Image.new("RGBA", (Wd, Hd), (32, 44, 58, 255))
    d = ImageDraw.Draw(img, "RGBA")
    y = pad
    for style in styles:
        cn, en = STYLE_NAMES[style]
        d.ellipse([pad, y + 4, pad + 42, y + 46], fill=(240, 164, 60, 255))
        d.text((pad + 21, y + 25), str(style), font=font(LAT % "Bold", 21),
               fill=(40, 44, 52, 255), anchor="mm")
        d.text((pad + 56, y + 8), f"{cn}  {en}", font=font(CJK_B, 27),
               fill=(255, 255, 255, 255))
        img.alpha_composite(widget(style), (pad, y + label_h))
        y += label_h + one.height + gap
    path = f"{PREVIEW_DIR}/WorldClockFlip-v114-widget-styles.png"
    img.convert("RGB").save(path, optimize=True)
    print("preview", path, img.size)
    return path


if __name__ == "__main__":
    generate_assets()
    preview_styles()
    preview_widget()
    print("done")
