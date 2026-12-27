#!/usr/bin/env python3
"""4x4 design preview (ratio ~0.8, Nova tall cells)."""
from PIL import Image, ImageDraw, ImageFont, ImageFilter
import os
os.chdir(os.path.dirname(os.path.abspath(__file__)))
W, H = 900, 1125
def font(sz, w="Regular"):
    return ImageFont.truetype(f"/usr/share/fonts/truetype/noto/NotoSansDisplay-{w}.ttf", sz)
def grad(size, top, bot):
    im = Image.new('RGBA', size); d = ImageDraw.Draw(im)
    for y in range(size[1]):
        t = y / max(1, size[1] - 1)
        d.line([(0, y), (size[0], y)], fill=tuple(int(top[i] + (bot[i]-top[i])*t) for i in range(3)) + (255,))
    return im
def rounded(base, box, r, top, bot, alpha=255):
    x0, y0, x1, y1 = box; lay = grad((x1-x0, y1-y0), top, bot); lay.putalpha(alpha)
    m = Image.new('L', (x1-x0, y1-y0), 0); ImageDraw.Draw(m).rounded_rectangle([0, 0, x1-x0-1, y1-y0-1], radius=r, fill=255)
    lay.putalpha(Image.composite(lay.getchannel('A'), Image.new('L', lay.size, 0), m))
    base.alpha_composite(lay, (x0, y0))
def tracked(d, xy, text, f, fill, tr=2, right=None):
    ws = [d.textlength(c, font=f) for c in text]; tot = sum(ws) + tr*(len(text)-1)
    x = right - tot if right else xy[0]
    for c, w in zip(text, ws):
        d.text((x, xy[1]), c, font=f, fill=fill); x += w + tr
    return tot

img = grad((W, H), (110, 165, 215), (120, 150, 105)).convert('RGBA')
d = ImageDraw.Draw(img, 'RGBA')
d.polygon([(90, 1125), (120, 420), (200, 240), (280, 420), (300, 1125)], fill=(226, 220, 205, 255))
d.polygon([(0, 900), (300, 760), (600, 900), (900, 800), (900, 1125), (0, 1125)], fill=(74, 104, 82, 255))
sh = Image.new('RGBA', (W, H), (0, 0, 0, 0))
ImageDraw.Draw(sh).rounded_rectangle([36, 44, 872, 1090], radius=52, fill=(10, 25, 40, 110))
img.alpha_composite(sh.filter(ImageFilter.GaussianBlur(14)))
rounded(img, (28, 28, 872, 1097), 52, (46, 72, 98), (32, 54, 78), alpha=128)
d = ImageDraw.Draw(img, 'RGBA')
d.rounded_rectangle([28, 28, 872, 1097], radius=52, outline=(255, 255, 255, 70), width=2)
WHT = (255, 255, 255, 255); MUT = (205, 220, 232, 255); AMB = (245, 166, 35, 255); SH = (10, 25, 40, 170)
tracked(d, (57, 56), "LANTIAN VILLAGE · TAIWAN", font(25, "Medium"), SH, 2)
tracked(d, (56, 54), "LANTIAN VILLAGE · TAIWAN", font(25, "Medium"), WHT, 2)
tracked(d, (0, 54), "SUN 27 DEC", font(25, "Medium"), MUT, 2, right=844)
d.rounded_rectangle([58, 94, 140, 101], radius=3, fill=AMB)
d.text((54, 122), "15°", font=font(132, "Light"), fill=SH)
d.text((52, 118), "15°", font=font(132, "Light"), fill=WHT)
cx0, cy0, cx1, cy1 = 292, 126, 372, 282
d.rounded_rectangle([cx0, cy0, cx1, cy1], radius=40, fill=(13, 32, 48, 153), outline=(255, 255, 255, 55), width=2)
for txt, y in [("13°", 144), ("19°", 232)]:
    tw = d.textlength(txt, font=font(33, "SemiBold"))
    d.text(((cx0+cx1-tw)/2, y), txt, font=font(33, "SemiBold"), fill=WHT)
d.line([((cx0+cx1)/2, 190), ((cx0+cx1)/2, 226)], fill=AMB, width=4)
tracked(d, (59, 286), "OVERCAST", font(29, "SemiBold"), SH, 4)
tracked(d, (58, 284), "OVERCAST", font(29, "SemiBold"), WHT, 4)
icon = Image.open('res/drawable-nodpi/ic_cloud.png').resize((150, 150), Image.LANCZOS)
img.alpha_composite(icon, (410, 130)); d = ImageDraw.Draw(img, 'RGBA')
for i, txt in enumerate(["22", "58"]):
    x = 572 + i * 140
    d.rounded_rectangle([x, 104, x+128, 268], radius=28, fill=(250, 250, 247, 242))
    d.line([(x+9, 186), (x+119, 186)], fill=(205, 211, 216, 255), width=3)
    tw = d.textlength(txt, font=font(76, "SemiBold"))
    d.text((x + (128-tw)/2, 140), txt, font=font(76, "SemiBold"), fill=(31, 45, 59, 255))
for i, txt in enumerate(["FEELS 14°", "RAIN 2%", "SUNSET 17:22"]):
    x = 56 + i * 268
    d.rounded_rectangle([x, 356, x+252, 420], radius=32, fill=(13, 32, 48, 128), outline=(255, 255, 255, 38), width=1)
    tw = d.textlength(txt, font=font(26, "Medium"))
    d.text((x + (252-tw)/2, 372), txt, font=font(26, "Medium"), fill=WHT)

def card(x, top, bot, name, country, date, time, temp, cond, ci, wi, sunx):
    y0, y1, w = 452, 1069, 384
    sh = Image.new('RGBA', (W, H), (0, 0, 0, 0))
    ImageDraw.Draw(sh).rounded_rectangle([x+3, y0+6, x+w+3, y1+6], radius=42, fill=(0, 0, 0, 70))
    img.alpha_composite(sh.filter(ImageFilter.GaussianBlur(9)))
    rounded(img, (x, y0, x+w, y1), 42, top, bot, alpha=216)
    d = ImageDraw.Draw(img, 'RGBA')
    ink = (31, 45, 59, 255); mut = (96, 112, 128, 255); amb = (214, 132, 18, 255)
    d.ellipse([x+sunx, y0+18, x+sunx+18, y0+36], fill=(255, 190, 80, 235))
    d.rounded_rectangle([x+30, y0+34, x+92, y0+41], radius=3, fill=amb)
    d.text((x+30, y0+54), name, font=font(40, "Bold"), fill=ink)
    cim = Image.open(f'res/drawable-nodpi/{ci}.png').resize((46, 46), Image.LANCZOS)
    img.alpha_composite(cim, (int(x+42+d.textlength(name, font=font(40, "Bold"))), y0+54))
    d = ImageDraw.Draw(img, 'RGBA')
    tracked(d, (x+30, y0+126), country, font(23, "SemiBold"), mut, 0)
    tracked(d, (0, y0+126), date, font(23, "SemiBold"), mut, 0, right=x+w-30)
    d.line([(x+30, y0+174), (x+w-30, y0+174)], fill=mut[:3]+(90,), width=2)
    # Middle stage: soft halo + large weather motif fills the tall card,
    # mirroring the layout's weighted FrameLayout (bigicon alpha 0.20).
    cx, cy = x + w // 2, y0 + 315
    halo = Image.new('RGBA', (W, H), (0, 0, 0, 0))
    ImageDraw.Draw(halo).ellipse([cx-122, cy-122, cx+122, cy+122],
              fill=(255, 255, 255, 31), outline=(255, 255, 255, 46), width=2)
    img.alpha_composite(halo); d = ImageDraw.Draw(img, 'RGBA')
    big = Image.open(f'res/drawable-nodpi/{wi}.png').resize((198, 198), Image.LANCZOS)
    if wi == "ic_cloud":
        a = big.getchannel('A'); big = Image.new('RGBA', big.size, (96, 122, 148, 255)); big.putalpha(a)
    big.putalpha(big.getchannel('A').point(lambda v: int(v * 0.20)))
    img.alpha_composite(big, (cx-99, cy-99)); d = ImageDraw.Draw(img, 'RGBA')
    # time row in lower third, weather bottom-aligned to time bottom
    tf = font(84, "Light"); ty = y0 + 455
    d.text((x+30, ty), time, font=tf, fill=ink)
    tb = d.textbbox((x+30, ty), time, font=tf)[3]
    tw = d.textlength(time, font=tf); divx = int(x+30+tw+24); wx = divx + 22
    cf = font(23, "SemiBold"); cond_y = tb - d.textbbox((0, 0), cond, font=cf)[3]
    icon_y = cond_y - 52
    d.line([(divx, icon_y+4), (divx, tb-2)], fill=amb, width=3)
    wim = Image.open(f'res/drawable-nodpi/{wi}.png').resize((44, 44), Image.LANCZOS)
    if wi == "ic_cloud":
        a = wim.getchannel('A'); wim = Image.new('RGBA', wim.size, (96, 122, 148, 255)); wim.putalpha(a)
    img.alpha_composite(wim, (wx, icon_y)); d = ImageDraw.Draw(img, 'RGBA')
    d.text((wx+50, icon_y+2), temp, font=font(38, "SemiBold"), fill=ink)
    tracked(d, (wx, cond_y), cond, cf, mut, 2)

card(56, (240, 244, 247), (204, 217, 228), "BARCELONA", "SPAIN", "27 DEC · -7H",
     "15:58", "14°", "CLOUDY", "ic_barcelona_day", "ic_cloud", 300)
card(460, (188, 226, 246), (255, 248, 224), "DEVINE", "TEXAS, USA", "27 DEC · -14H",
     "08:58", "8°", "CLEAR", "ic_devine_day", "ic_sun", 250)
img.convert('RGB').save('../your_files/WorldClockFlip-preview.png')
img.convert('RGB').resize((540, 675), Image.LANCZOS).save('res/drawable-nodpi/widget_preview.png')
print('preview 4x4 ok')
