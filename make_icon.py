#!/usr/bin/env python3
"""App icon style 2: flip clock + hand-drawn sun. Master 1024, adaptive fg/bg, mipmaps."""
import math, os
from PIL import Image, ImageDraw, ImageFont

S = 1024
NAVY1, NAVY2 = (16, 42, 67), (10, 26, 43)
WHITE, ICE, INK = (245, 242, 235), (196, 220, 232), (18, 38, 56)
SUN, SUNLINE, ORANGE = (252, 230, 170), (244, 183, 49), (245, 124, 0)
FONT = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"

def bg(size=S):
    img = Image.new("RGB", (size, size))
    d = ImageDraw.Draw(img)
    for y in range(size):
        t = y / size
        d.line([(0, y), (size, y)], fill=tuple(int(NAVY1[i] + (NAVY2[i]-NAVY1[i])*t) for i in range(3)))
    # soft glow top-right
    glow = Image.new("RGBA", (size, size), (0,0,0,0))
    gd = ImageDraw.Draw(glow)
    for r in range(420, 0, -20):
        gd.ellipse([size*0.72-r, size*0.10-r, size*0.72+r, size*0.10+r], fill=(70,130,170,4))
    return Image.alpha_composite(img.convert("RGBA"), glow)

def content(scale=1.0, cx=0.5, cy=0.52):
    """Transparent layer with cards+sun, designed in 1024 space scaled about center."""
    img = Image.new("RGBA", (S, S), (0,0,0,0))
    d = ImageDraw.Draw(img)
    def X(v): return (cx + (v-0.5)*scale) * S
    def Y(v): return (cy + (v-0.5)*scale) * S
    def W(v): return v*scale*S
    # hand-drawn sun top-right (behind cards slightly)
    sx, sy, sr = X(0.71), Y(0.245), W(0.085)
    for i in range(12):
        a = i*math.pi/6 + 0.12
        r1, r2 = sr*1.25, sr*(1.75 if i % 2 == 0 else 1.55)
        d.line([(sx+math.cos(a)*r1, sy+math.sin(a)*r1),
                (sx+math.cos(a)*r2, sy+math.sin(a)*r2)], fill=SUNLINE+(255,), width=max(3,int(W(0.012))))
    d.ellipse([sx-sr, sy-sr, sx+sr, sy+sr], fill=SUN+(255,), outline=SUNLINE+(255,), width=max(3,int(W(0.014))))
    # chevron cloud lines top-left
    for k, yy in enumerate((0.225, 0.27)):
        pts = [(X(0.17), Y(yy+0.02)), (X(0.26), Y(yy-0.015)), (X(0.35), Y(yy+0.02))]
        d.line(pts, fill=(220,235,245,220), width=max(3,int(W(0.011))), joint="curve")
    # flip cards
    cards = [(0.155, WHITE, "23"), (0.515, ICE, "55")]
    cw, ch, top = 0.33, 0.46, 0.32
    font = ImageFont.truetype(FONT, int(W(0.185)))
    for x0, fill, txt in cards:
        box = [X(x0), Y(top), X(x0+cw), Y(top+ch)]
        d.rounded_rectangle([box[0]+W(0.008), box[1]+W(0.014), box[2]+W(0.008), box[3]+W(0.014)],
                            radius=W(0.055), fill=(0,0,0,70))
        d.rounded_rectangle(box, radius=W(0.055), fill=fill+(255,))
        mid = Y(top+ch/2)
        d.line([(box[0]+W(0.01), mid), (box[2]-W(0.01), mid)], fill=(120,140,155,160), width=max(2,int(W(0.006))))
        for px in (box[0]+W(0.028), box[2]-W(0.028)):
            d.ellipse([px-W(0.011), mid-W(0.011), px+W(0.011), mid+W(0.011)], fill=INK+(255,))
        d.text(((box[0]+box[2])/2, mid), txt, font=font, fill=INK+(255,), anchor="mm")
    return img

os.chdir(os.path.dirname(os.path.abspath(__file__)))
# legacy full icon: content fills most of frame
full = Image.alpha_composite(bg(), content(scale=0.94))
full.save("/tmp/icon_full_1024.png")
for name, px in [("mdpi",48),("hdpi",72),("xhdpi",96),("xxhdpi",144),("xxxhdpi",192)]:
    full.resize((px,px), Image.LANCZOS).convert("RGB").save(f"res/mipmap-{name}/ic_launcher.png")
    # round legacy too
    rnd = Image.new("RGBA",(px,px),(0,0,0,0))
    mask = Image.new("L",(px*4,px*4),0)
    ImageDraw.Draw(mask).ellipse([0,0,px*4,px*4],fill=255)
    rnd.paste(full.resize((px,px), Image.LANCZOS), (0,0), mask.resize((px,px), Image.LANCZOS))
    rnd.save(f"res/mipmap-{name}/ic_launcher_round.png")
# adaptive foreground: content inside safe zone (center 66dp of 108), 432px
fg = content(scale=0.62, cy=0.50).resize((432,432), Image.LANCZOS)
fg.save("res/drawable-nodpi/ic_launcher_foreground.png")
# adaptive background png (gradient+glow) 432
bg().resize((432,432), Image.LANCZOS).convert("RGB").save("res/drawable-nodpi/ic_launcher_background.png")
# preview sheet: circle + squircle masks, small sizes
prev = Image.new("RGB",(900,520),(240,244,248)); pd = ImageDraw.Draw(prev)
for i,(label,masktype) in enumerate([("circle","c"),("squircle","s")]):
    icon = full.resize((360,360), Image.LANCZOS)
    m = Image.new("L",(1440,1440),0); md = ImageDraw.Draw(m)
    if masktype=="c": md.ellipse([0,0,1440,1440],fill=255)
    else: md.rounded_rectangle([0,0,1440,1440],radius=320,fill=255)
    prev.paste(icon,(60+i*430,40),m.resize((360,360),Image.LANCZOS))
    pd.text((60+i*430,415),label,fill=(30,50,70),font=ImageFont.truetype(FONT,28))
for i,px in enumerate((96,64,48)):
    prev.paste(full.resize((px,px),Image.LANCZOS),(60+i*130,455))
prev.save(os.path.expanduser("~/workspace/your_files/WorldClockFlip-icon-v116-preview.png"))
print("done")
