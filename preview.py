from PIL import Image, ImageDraw, ImageFont
def font(sz,bold=False):
    p="/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf" if bold else "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"
    return ImageFont.truetype(p,sz)
W,H=900,675  # 4x3 aspect
bg=Image.new('RGB',(W,H)); d=ImageDraw.Draw(bg)
for y in range(H):
    t=y/H; d.line([(0,y),(W,y)],fill=(int(110+80*t),int(165+55*t),int(215+25*t)))
d.rectangle([0,520,W,H],fill=(96,128,86))
d.polygon([(110,520),(110,230),(190,130),(270,230),(270,520)],fill=(228,222,208))
d.polygon([(168,230),(190,80),(212,230)],fill=(210,202,186))
d.ellipse([150,320,230,420],outline=(150,140,125),width=7)
for cx,cy,r in [(680,330,80),(760,370,60),(610,380,50)]:
    d.ellipse([cx-r,cy-r,cx+r,cy+r],fill=(110,145,95))
img=bg.convert('RGBA')
panel=Image.new('RGBA',(W,H),(0,0,0,0)); pd=ImageDraw.Draw(panel)
for y in range(24,651):
    t=(y-24)/627; a=int(0x66+(0x4D-0x66)*t)
    pd.line([(24,y),(876,y)],fill=(61,84,104,a))
mask=Image.new('L',(W,H),0); ImageDraw.Draw(mask).rounded_rectangle([24,24,876,651],radius=44,fill=255)
panel.putalpha(Image.composite(panel.getchannel('A'),Image.new('L',(W,H),0),mask))
img.alpha_composite(panel)
d=ImageDraw.Draw(img)
d.rounded_rectangle([24,24,876,651],radius=44,outline=(255,255,255,51),width=2)
WHT=(255,255,255,255)
# full location name, shrunk font, no truncation
d.text((48,42),"LANTIAN VILLAGE  ·  TAIWAN",font=font(23),fill=WHT)
d.rounded_rectangle([48,76,122,82],radius=3,fill=(245,166,35,255))
# big temp with range pill beside it
d.text((46,88),"15°",font=font(78),fill=WHT)
tw=d.textlength("15°",font=font(78))
d.rounded_rectangle([58+tw,116,58+tw+128,156],radius=20,fill=(15,34,51,102))
d.text((74+tw,124),"13°–19°",font=font(24),fill=WHT)
d.text((48,172),"OVERCAST",font=font(25,True),fill=WHT)
icon=Image.open('res/drawable-nodpi/ic_cloud.png').resize((118,118),Image.LANCZOS)
img.alpha_composite(icon,(386,86))
d=ImageDraw.Draw(img)
d.text((876-48-d.textlength("SUN 27 DEC",font=font(23)),42),"SUN 27 DEC",font=font(23),fill=WHT)
for i,txt in enumerate(["22","21"]):
    x=876-48-128*2-14+i*142
    d.rounded_rectangle([x,76,x+128,214],radius=24,fill=(248,248,246,255))
    d.line([(x+8,145),(x+120,145)],fill=(200,205,210,255),width=3)
    tw=d.textlength(txt,font=font(68,True)); d.text((x+(128-tw)/2,104),txt,font=font(68,True),fill=(34,48,62,255))
for i,txt in enumerate(["FEELS 15°","RAIN 2%","SUNSET 17:22"]):
    x=48+i*272
    d.rounded_rectangle([x,222,x+256,268],radius=23,fill=(15,34,51,102))
    tw=d.textlength(txt,font=font(24)); d.text((x+(256-tw)/2,233),txt,font=font(24),fill=WHT)
# no WORLD CLOCK row; cards directly, ending at panel bottom
def card(x,day,name,country,time,date,weather,hilo,cityicon,wicon):
    top=(255,251,242,255) if day else (29,51,80,255); bot=(220,233,242,255) if day else (14,30,51,255)
    lay=Image.new('RGBA',(W,H),(0,0,0,0)); ld=ImageDraw.Draw(lay)
    for y in range(284,627):
        t=(y-284)/343; ld.line([(x,y),(x+396,y)],fill=tuple(int(top[i]+(bot[i]-top[i])*t) for i in range(3))+(255,))
    m=Image.new('L',(W,H),0); ImageDraw.Draw(m).rounded_rectangle([x,284,x+396,627],radius=38,fill=255)
    lay.putalpha(Image.composite(lay.getchannel('A'),Image.new('L',(W,H),0),m)); img.alpha_composite(lay)
    dd=ImageDraw.Draw(img); ink=(34,48,62,255) if day else WHT; mut=(90,107,122,255) if day else (185,201,214,255)
    dd.rounded_rectangle([x+26,306,x+82,312],radius=3,fill=(245,166,35,255))
    dd.text((x+26,324),name,font=font(33,True),fill=ink)
    ci=Image.open(f'res/drawable-nodpi/{cityicon}.png').resize((42,42),Image.LANCZOS)
    img.alpha_composite(ci,(int(x+36+dd.textlength(name,font=font(33,True))),318))
    dd=ImageDraw.Draw(img)
    dd.text((x+26,366),country,font=font(24),fill=mut)
    dd.text((x+26,396),time,font=font(66),fill=ink)
    dd.text((x+26,472),date,font=font(24),fill=mut)
    dd.line([(x+26,512),(x+370,512)],fill=mut,width=2)
    wi=Image.open(f'res/drawable-nodpi/{wicon}.png').resize((40,40),Image.LANCZOS)
    img.alpha_composite(wi,(x+26,532))
    dd=ImageDraw.Draw(img); dd.text((x+76,538),weather,font=font(26),fill=ink)
    dd.text((x+396-26-dd.textlength(hilo,font=font(26)),538),hilo,font=font(26),fill=mut)
card(48,True,"BARCELONA","SPAIN","15:21","SUN 27 DEC  ·  -7H","14° Cloudy","14°/9°","ic_barcelona_day","ic_cloud")
card(456,True,"DEVINE","TEXAS, USA","08:21","SUN 27 DEC  ·  -14H","4° Clear","18°/2°","ic_devine_day","ic_sun")
img.convert('RGB').save('../your_files/WorldClockFlip-preview.png')
print('preview ok 4x3')
