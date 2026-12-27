from PIL import Image, ImageDraw, ImageFont, ImageFilter
import os
os.chdir(os.path.dirname(os.path.abspath(__file__)))

W,H=1080,810
def font(sz,weight="Regular"):
    return ImageFont.truetype(f"/usr/share/fonts/truetype/noto/NotoSansDisplay-{weight}.ttf",sz)
def tracked(d,xy,text,f,fill,tracking=2,anchor_right=None):
    widths=[d.textlength(c,font=f) for c in text]
    total=sum(widths)+tracking*(len(text)-1)
    x=anchor_right-total if anchor_right else xy[0]
    y=xy[1]
    for c,w in zip(text,widths):
        d.text((x,y),c,font=f,fill=fill); x+=w+tracking
    return total
def gradient(size,top,bottom):
    img=Image.new('RGBA',size)
    d=ImageDraw.Draw(img)
    for y in range(size[1]):
        t=y/max(1,size[1]-1)
        d.line([(0,y),(size[0],y)],fill=tuple(int(top[i]+(bottom[i]-top[i])*t) for i in range(3))+(255,))
    return img
def paste_rounded(base,box,radius,top,bottom,alpha=255):
    x0,y0,x1,y1=box; w,h=x1-x0,y1-y0
    lay=gradient((w,h),top,bottom)
    if alpha<255: lay.putalpha(alpha)
    mask=Image.new('L',(w,h),0); ImageDraw.Draw(mask).rounded_rectangle([0,0,w-1,h-1],radius=radius,fill=255)
    lay.putalpha(Image.composite(lay.getchannel('A'),Image.new('L',(w,h),0),mask))
    base.alpha_composite(lay,(x0,y0))

def wallpaper():
    img=gradient((W,H),(92,132,175),(196,176,150)).convert('RGBA')
    d=ImageDraw.Draw(img,'RGBA')
    d.ellipse([760,-160,1180,260],fill=(255,214,150,90))
    d.polygon([(0,620),(240,470),(470,620),(700,500),(1080,650),(1080,810),(0,810)],fill=(74,104,82,255))
    d.polygon([(0,700),(330,590),(620,700),(900,610),(1080,690),(1080,810),(0,810)],fill=(52,82,62,255))
    # soft tower silhouette left, mostly behind scrim
    d.polygon([(120,640),(150,300),(205,190),(260,300),(290,640)],fill=(225,216,196,150))
    return img

def base():
    img=wallpaper()
    # shadow + semi-transparent scrim
    sh=Image.new('RGBA',(W,H),(0,0,0,0)); ImageDraw.Draw(sh).rounded_rectangle([34,40,1058,790],radius=52,fill=(10,25,40,110))
    img.alpha_composite(sh.filter(ImageFilter.GaussianBlur(14)))
    paste_rounded(img,(28,28,1052,782),52,(46,72,98),(32,54,78),alpha=128)
    d=ImageDraw.Draw(img,'RGBA')
    d.rounded_rectangle([28,28,1052,782],radius=52,outline=(255,255,255,70),width=2)
    WHT=(255,255,255,255); MUT=(205,220,232,255); AMB=(245,166,35,255)
    # header
    tracked(d,(57,54),"LANTIAN VILLAGE · TAIWAN",font(25,"Medium"),(10,25,40,160),2)
    tracked(d,(56,52),"LANTIAN VILLAGE · TAIWAN",font(25,"Medium"),WHT,2)
    tracked(d,(0,52),"SUN 27 DEC",font(25,"Medium"),MUT,2,anchor_right=1024)
    d.rounded_rectangle([58,92,138,98],radius=3,fill=AMB)
    # big temp
    d.text((54,115),"15°",font=font(128,"Light"),fill=(10,25,40,150))
    d.text((52,112),"15°",font=font(128,"Light"),fill=WHT)
    # vertical range capsule: 13 / | / 19, beside big temp
    cx0,cy0,cx1,cy1=286,118,362,262
    d.rounded_rectangle([cx0,cy0,cx1,cy1],radius=38,fill=(13,32,48,128),outline=(255,255,255,55),width=2)
    for txt,y in [("13°",132),("19°",214)]:
        tw=d.textlength(txt,font=font(31,"SemiBold"))
        d.text(((cx0+cx1-tw)/2,y),txt,font=font(31,"SemiBold"),fill=WHT)
    d.line([((cx0+cx1)/2,176),((cx0+cx1)/2,208)],fill=AMB,width=4)
    tracked(d,(59,264),"OVERCAST",font(27,"SemiBold"),(10,25,40,160),4)
    tracked(d,(58,262),"OVERCAST",font(27,"SemiBold"),WHT,4)
    # centre weather icon
    icon=Image.open('res/drawable-nodpi/ic_cloud.png').resize((168,168),Image.LANCZOS)
    img.alpha_composite(icon,(408,112))
    d=ImageDraw.Draw(img,'RGBA')
    # flip clock
    for i,txt in enumerate(["22","21"]):
        x=692+i*170
        sh2=Image.new('RGBA',(W,H),(0,0,0,0)); ImageDraw.Draw(sh2).rounded_rectangle([x+4,116,x+158,306],radius=30,fill=(0,0,0,80))
        img.alpha_composite(sh2.filter(ImageFilter.GaussianBlur(8)))
        d=ImageDraw.Draw(img,'RGBA')
        d.rounded_rectangle([x,108,x+154,300],radius=30,fill=(250,250,247,242))
        d.line([(x+10,204),(x+144,204)],fill=(205,211,216,255),width=3)
        tw=d.textlength(txt,font=font(92,"SemiBold"))
        d.text((x+(154-tw)/2,148),txt,font=font(92,"SemiBold"),fill=(31,45,59,255))
    # chips
    for i,txt in enumerate(["FEELS 15°","RAIN 2%","SUNSET 17:22"]):
        x=56+i*328
        d.rounded_rectangle([x,338,x+312,396],radius=29,fill=(13,32,48,128),outline=(255,255,255,38),width=1)
        tw=d.textlength(txt,font=font(26,"Medium"))
        d.text((x+(312-tw)/2,352),txt,font=font(26,"Medium"),fill=WHT)
    return img

def card(img,x,w,kind,name,country,date,time,temp,cond,hilo,cityicon,wicon,narrow=False,y0=420,y1=754):
    KINDS={"home":((255,238,205),(246,205,140),False),"home_night":((104,72,42),(62,44,30),True),
      "night":((38,62,92),(18,36,58),True),"rain":((98,124,150),(60,84,110),True),
      "storm":((78,72,108),(42,42,72),True),"snow":((247,251,255),(203,225,242),False),
      "cloudy":((240,244,247),(204,217,228),False),"day":((255,250,238),(255,231,194),False),
      "dawn":((168,182,222),(255,206,170),False),"morning":((188,226,246),(255,248,224),False),
      "noon":((158,212,250),(238,250,255),False),"afternoon":((255,241,206),(255,213,158),False),
      "golden":((255,186,122),(242,128,112),False),"dusk":((72,72,132),(152,92,122),True),
      "deepnight":((20,26,56),(8,12,32),True),"partly":((233,244,250),(255,240,210),False),
      "fog":((226,231,233),(188,199,204),False),"drizzle":((206,221,233),(168,189,208),False),
      "heavyrain":((70,92,120),(40,58,84),True),"hail":((211,229,241),(168,194,220),False),
      "frost":((241,249,255),(198,224,245),False),"heat":((255,237,206),(255,188,148),False),
      "windy":((221,241,246),(188,224,230),False),"rainbow":((209,233,249),(255,242,220),False),
      "aurora":((15,31,54),(23,62,72),True),"dawnrain":((152,152,182),(214,164,162),False),
      "goldensnow":((255,206,170),(218,234,248),False),"nightstorm":((52,48,92),(26,26,56),True),
      "noonheat":((255,232,190),(255,168,128),False),"duskfog":((108,108,150),(172,160,176),True)}
    top,bot,darkkind=KINDS[kind]
    sh=Image.new('RGBA',img.size,(0,0,0,0)); ImageDraw.Draw(sh).rounded_rectangle([x+3,y0+6,x+w+3,y1+6],radius=42,fill=(0,0,0,70))
    img.alpha_composite(sh.filter(ImageFilter.GaussianBlur(9)))
    paste_rounded(img,(x,y0,x+w,y1),42,top,bot,alpha=216)
    d=ImageDraw.Draw(img,'RGBA')
    ink=(255,255,255,255) if darkkind else (31,45,59,255)
    mut=(205,220,232,255) if darkkind else (96,112,128,255)
    amb=(245,166,35,255) if darkkind else (214,132,18,255)
    # weather decor, subtle, top-right corner, clipped to card
    _layer=Image.new('RGBA',img.size,(0,0,0,0)); d=ImageDraw.Draw(_layer,'RGBA')
    import random as _r, math as _m; _rng=_r.Random(hash(kind)%9999)
    cxr=x+w-58  # decor centre, top-right
    def streaks(n,alpha,length=16):
        for _ in range(n):
            rx=x+w-128+_rng.randrange(104); ry=y0+12+_rng.randrange(58)
            d.line([(rx,ry),(rx-5,ry+length)],fill=(255,255,255,alpha),width=3)
    def dots(n,alpha,rchoices=(2,3,4),col=(255,255,255)):
        for _ in range(n):
            rx=x+w-136+_rng.randrange(112); ry=y0+10+_rng.randrange(70); rr=_rng.choice(rchoices)
            d.ellipse([rx-rr,ry-rr,rx+rr,ry+rr],fill=col+(alpha,))
    def sunglow(col=(255,196,80),r=34):
        for rr,a in [(r,26),(int(r*.68),38),(int(r*.4),58)]:
            d.ellipse([cxr-rr,y0+44-rr,cxr+rr,y0+44+rr],fill=col+(a,))
        d.ellipse([cxr-9,y0+35,cxr+9,y0+53],fill=col+(205,))
    def moonstars(n=16):
        dots(n,190,(1,2,2,3))
        d.ellipse([cxr-16,y0+22,cxr+16,y0+54],fill=(250,240,205,240))
        d.ellipse([cxr-4,y0+18,cxr+22,y0+50],fill=top+(255,))
    def cloudlayers(col=(255,255,255),alpha=120):
        for dx,dy,rx,ry in [(-38,30,44,20),(6,22,52,24),(38,36,40,18)]:
            d.ellipse([cxr+dx-rx,y0+dy-ry,cxr+dx+rx,y0+dy+ry],fill=col+(alpha,))
    if kind in ("rain","storm","dawnrain"): streaks(14,55)
    if kind in ("heavyrain","nightstorm"): streaks(26,62,20)
    if kind=="drizzle": dots(26,120,(1,2))
    if kind in ("snow","goldensnow"): dots(18,170)
    if kind=="hail": dots(20,230,(3,4,5))
    if kind in ("storm","nightstorm"):
        bx,by=cxr+18,y0+16
        d.polygon([(bx,by),(bx-16,by+34),(bx-3,by+34),(bx-12,by+62),(bx+14,by+26),(bx+2,by+26)],fill=(255,205,60,235))
    if kind in ("day","heat","noonheat","rainbow"): sunglow()
    if kind in ("night","deepnight","dusk"): moonstars(10 if kind=="dusk" else 18)
    if kind in ("partly","cloudy"): cloudlayers(alpha=64 if kind=="partly" else 52)
    if kind in ("fog","duskfog"):
        for i,yy in enumerate([26,48,70]):
            d.rounded_rectangle([x+w-140,y0+yy,x+w-22,y0+yy+11],radius=5,fill=(255,255,255,42+i*16))
    if kind=="frost":
        for _ in range(16):
            rx=x+_rng.choice([8,w-8]); ry=y0+_rng.randrange(90); ln=_rng.randrange(14,42)
            d.line([(rx,ry),(rx+(ln if rx<x+w/2 else -ln),ry+ln//2)],fill=(255,255,255,100),width=2)
        dots(10,150)
    if kind in ("heat","noonheat"):
        for i in range(3):
            pts=[(x+w-140+j*8,y0+78+i*16+int(5*_m.sin(j/2.2+i))) for j in range(17)]
            d.line(pts,fill=(240,110,60,78),width=3)
    if kind=="windy":
        for i,yy in enumerate([30,54,78]):
            d.arc([x+w-150,y0+yy-16,x+w-20,y0+yy+22],start=200,end=340,fill=(90,150,170,150),width=3)
    if kind=="rainbow":
        for i,col in enumerate([(240,110,100),(245,180,80),(120,200,130),(100,160,230)]):
            rr=52-i*8; d.arc([cxr-rr,y0+70-rr,cxr+rr,y0+70+rr],start=180,end=360,fill=col+(128,),width=6)
    if kind in ("aurora","deepnight"):
        if kind=="aurora":
            for band,col in [(0,(90,230,170)),(20,(130,120,240))]:
                pts=[(x+w-160+j*8,y0+26+band+int(12*_m.sin(j/3.1+band))) for j in range(19)]
                pts2=[(px,py+20) for px,py in reversed(pts)]
                d.polygon(pts+pts2,fill=col+(44,))
            moonstars(12)
    # sun/moon arc position for sky phases
    PHASE={"dawn":(.08,66),"morning":(.3,34),"noon":(.52,20),"afternoon":(.72,34),"golden":(.9,58),"dusk":(.96,74)}
    if kind in PHASE:
        fx,fy=PHASE[kind]; ax=x+34+fx*(w-68)
        d.ellipse([ax-5,y0+fy-5,ax+5,y0+fy+5],fill=(255,190,80,230))
    _mask=Image.new('L',img.size,0); ImageDraw.Draw(_mask).rounded_rectangle([x,y0,x+w,y1],radius=42,fill=255)
    _layer.putalpha(Image.composite(_layer.getchannel('A'),Image.new('L',img.size,0),_mask))
    img.alpha_composite(_layer); d=ImageDraw.Draw(img,'RGBA')
    pad=24 if narrow else 30
    d.rounded_rectangle([x+pad,y0+28,x+pad+58,y0+34],radius=3,fill=amb)
    nf=font(29 if narrow else 42,"Bold")
    # shrink long names in narrow cards
    while d.textlength(name,font=nf) > w-pad*2-(44 if narrow else 58) and nf.size>20:
        nf=font(nf.size-1,"Bold")
    d.text((x+pad,y0+46),name,font=nf,fill=ink)
    isz=34 if narrow else 46
    ci=Image.open(f'res/drawable-nodpi/{cityicon}.png').resize((isz,isz),Image.LANCZOS)
    img.alpha_composite(ci,(int(x+pad+d.textlength(name,font=nf)+10),y0+46))
    d=ImageDraw.Draw(img,'RGBA')
    # country left, date right — same row
    cf=font(19 if narrow else 25,"SemiBold")
    tracked(d,(x+pad,y0+108),country,cf,mut,1)
    tracked(d,(0,y0+108),date,cf,mut,1,anchor_right=x+w-pad)
    d.line([(x+pad,y0+148),(x+w-pad,y0+148)],fill=mut[:3]+(90,),width=2)
    # time left, weather squeezed beside it (no bottom row)
    tf=font(60 if narrow else 96,"Light")
    d.text((x+pad,y0+172),time,font=tf,fill=ink)
    tw=d.textlength(time,font=tf)
    tb=d.textbbox((x+pad,y0+172),time,font=tf)[3]  # time digits bottom = alignment baseline
    divx=int(x+pad+tw+(14 if narrow else 26))
    wx=divx+(14 if narrow else 24)
    wsz=34 if narrow else 46
    cf2=font(16 if narrow else 21,"SemiBold")
    cond_h=d.textbbox((0,0),cond,font=cf2)[3]
    cond_y=tb-cond_h
    icon_y=cond_y-wsz-(6 if narrow else 10)
    d.line([(divx,icon_y+4),(divx,tb-2)],fill=amb,width=3)
    wi=Image.open(f'res/drawable-nodpi/{wicon}.png').resize((wsz,wsz),Image.LANCZOS)
    if not darkkind and wicon in ("ic_cloud","ic_fog","ic_partly","ic_partly_night","ic_moon","ic_snow"):
        a=wi.getchannel('A'); wi=Image.new('RGBA',wi.size,(96,122,148,255)); wi.putalpha(a)
    img.alpha_composite(wi,(wx,icon_y))
    d=ImageDraw.Draw(img,'RGBA')
    d.text((wx+wsz+6,icon_y+(2 if narrow else 4)),temp,font=font(30 if narrow else 42,"SemiBold"),fill=ink)
    tracked(d,(wx,cond_y),cond,cf2,mut,2)

# 2-card (Taiwan)
img=base()
card(img,56,474,"cloudy","BARCELONA","SPAIN","27 DEC · -7H","15:21","14°","CLOUDY","9°–14°","ic_barcelona_day","ic_cloud")
card(img,550,474,"day","DEVINE","TEXAS, USA","27 DEC · -14H","08:21","4°","CLEAR","2°–18°","ic_devine_day","ic_sun")
img.convert('RGB').save('../your_files/WorldClockFlip-design-preview.png')

# 3-card (abroad) squeeze check
img=base()
card(img,56,309,"home_night","KAOHSIUNG","TAIWAN","27 DEC · HOME","22:21","15°","OVERCAST","13°–19°","ic_kaohsiung","ic_cloud",narrow=True)
card(img,385,309,"cloudy","BARCELONA","SPAIN","27 DEC · -7H","15:21","14°","CLOUDY","9°–14°","ic_barcelona_day","ic_cloud",narrow=True)
card(img,714,310,"day","DEVINE","TEXAS, USA","27 DEC · -14H","08:21","4°","CLEAR","2°–18°","ic_devine_day","ic_sun",narrow=True)
img.convert('RGB').save('../your_files/WorldClockFlip-design-preview-abroad.png')
print("ok")


# condition colour sheet
sheet=gradient((1080,1120),(92,132,175),(70,100,80)).convert('RGBA')
paste_rounded(sheet,(28,28,1052,1092),52,(46,72,98),(32,54,78),alpha=128)
sd=ImageDraw.Draw(sheet,'RGBA')
tracked(sd,(56,52),"CARD COLOURS BY WEATHER",font(27,"SemiBold"),(255,255,255,255),3)
variants=[("DAY · CLEAR","day","DEVINE","TEXAS, USA","27 DEC · -14H","08:21","4°","CLEAR","2°–18°","ic_devine_day","ic_sun"),
("DAY · CLOUDY","cloudy","BARCELONA","SPAIN","27 DEC · -7H","15:21","14°","CLOUDY","9°–14°","ic_barcelona_day","ic_cloud"),
("NIGHT","night","BERLIN","GERMANY","27 DEC · -7H","23:21","3°","CLEAR","1°–6°","ic_city","ic_moon"),
("RAIN","rain","TAIPEI","TAIWAN","27 DEC · HOME","16:21","17°","RAIN","15°–19°","ic_city","ic_rain"),
("SNOW","snow","MUNICH","GERMANY","27 DEC · -7H","15:21","-1°","SNOW","-4°–1°","ic_city_day","ic_snow"),
("STORM","storm","SINGAPORE","SINGAPORE","27 DEC · ±0H","18:21","27°","STORM","25°–30°","ic_city","ic_storm")]
for i,(label,kind,name,country,date,time,temp,cond,hilo,ci,wi) in enumerate(variants):
    cx=56+(i%3)*329; cy=118+(i//3)*478
    tracked(sd,(cx+4,cy),label,font(22,"SemiBold"),(255,255,255,255),3)
    card(sheet,cx,309,kind,name,country,date,time,temp,cond,hilo,ci,wi,narrow=True,y0=cy+40,y1=cy+374)
    sd=ImageDraw.Draw(sheet,'RGBA')
sheet.convert('RGB').save('../your_files/WorldClockFlip-card-colours.png')
print("sheet ok")

def sheet_file(fname,title,items):
    rows=(len(items)+2)//3; Hh=118+rows*478+28
    sh=gradient((1080,Hh),(92,132,175),(70,100,80)).convert('RGBA')
    paste_rounded(sh,(28,28,1052,Hh-28),52,(46,72,98),(32,54,78),alpha=128)
    sd=ImageDraw.Draw(sh,'RGBA')
    tracked(sd,(56,52),title,font(27,"SemiBold"),(255,255,255,255),3)
    for i,(label,kind,name,country,date,time,temp,cond,hilo,ci,wi) in enumerate(items):
        cx=56+(i%3)*329; cy=118+(i//3)*478
        tracked(sd,(cx+4,cy),label,font(22,"SemiBold"),(255,255,255,255),3)
        card(sh,cx,309,kind,name,country,date,time,temp,cond,hilo,ci,wi,narrow=True,y0=cy+40,y1=cy+374)
        sd=ImageDraw.Draw(sh,'RGBA')
    sh.convert('RGB').save(fname); print(fname)

sheet_file('../your_files/WorldClockFlip-sky-phases.png',"SKY PHASES BY SUN POSITION",[
("DAWN","dawn","KAOHSIUNG","TAIWAN","28 DEC · HOME","06:12","16°","CLEAR","14°–21°","ic_kaohsiung_day","ic_partly"),
("MORNING","morning","TOKYO","JAPAN","28 DEC · +1H","09:00","11°","CLEAR","8°–15°","ic_city_day","ic_sun"),
("NOON","noon","SINGAPORE","SINGAPORE","28 DEC · ±0H","12:30","30°","CLEAR","26°–32°","ic_city_day","ic_sun"),
("AFTERNOON","afternoon","BARCELONA","SPAIN","28 DEC · -7H","15:30","15°","CLEAR","9°–16°","ic_barcelona_day","ic_sun"),
("GOLDEN HOUR","golden","DEVINE","TEXAS, USA","27 DEC · -14H","17:20","14°","CLEAR","4°–18°","ic_devine_day","ic_sun"),
("DUSK","dusk","BERLIN","GERMANY","28 DEC · -7H","18:10","4°","CLEAR","1°–6°","ic_city","ic_moon"),
("NIGHT","night","LONDON","UK","28 DEC · -8H","21:30","5°","CLEAR","3°–8°","ic_city","ic_moon"),
("DEEP NIGHT","deepnight","NEW YORK","USA","28 DEC · -13H","02:30","-2°","CLEAR","-5°–1°","ic_city","ic_moon"),
("HOME · NIGHT","home_night","KAOHSIUNG","TAIWAN","28 DEC · HOME","22:40","15°","CLOUDY","13°–19°","ic_kaohsiung","ic_cloud")])

sheet_file('../your_files/WorldClockFlip-weather-textures.png',"WEATHER TEXTURES",[
("PARTLY CLOUDY","partly","TAIPEI","TAIWAN","28 DEC · HOME","10:20","19°","PARTLY","16°–23°","ic_city_day","ic_partly"),
("FOG","fog","SAN FRANCISCO","USA","27 DEC · -16H","07:40","12°","FOG","10°–16°","ic_city_day","ic_fog"),
("DRIZZLE","drizzle","TAIPEI","TAIWAN","28 DEC · HOME","14:10","17°","DRIZZLE","15°–19°","ic_city_day","ic_rain"),
("HEAVY RAIN","heavyrain","HO CHI MINH","VIETNAM","28 DEC · -1H","16:00","26°","HEAVY RAIN","24°–29°","ic_city","ic_rain"),
("THUNDERSTORM","storm","KUALA LUMPUR","MALAYSIA","28 DEC · ±0H","18:20","27°","STORM","25°–31°","ic_city","ic_storm"),
("HAIL","hail","MUNICH","GERMANY","28 DEC · -7H","13:00","2°","HAIL","0°–5°","ic_city_day","ic_snow"),
("SNOW","snow","SAPPORO","JAPAN","28 DEC · +1H","11:00","-3°","SNOW","-7°–0°","ic_city_day","ic_snow"),
("FROST · COLD SNAP","frost","SEOUL","KOREA","28 DEC · +1H","06:30","-8°","CLEAR","-11°–-3°","ic_city_day","ic_sun"),
("HEATWAVE","heat","KAOHSIUNG","TAIWAN","28 DEC · HOME","13:30","34°","CLEAR","27°–35°","ic_kaohsiung_day","ic_sun"),
("WINDY","windy","HAMBURG","GERMANY","28 DEC · -7H","12:00","7°","WINDY","4°–9°","ic_city_day","ic_cloud"),
("RAINBOW","rainbow","HONOLULU","USA","27 DEC · -18H","16:40","26°","SHOWERS","23°–29°","ic_city_day","ic_partly"),
("AURORA NIGHT","aurora","REYKJAVIK","ICELAND","28 DEC · -8H","23:50","-1°","CLEAR","-4°–2°","ic_city","ic_moon")])

sheet_file('../your_files/WorldClockFlip-sky-combos.png',"PHASE x WEATHER COMBOS",[
("DAWN + RAIN","dawnrain","TAIPEI","TAIWAN","28 DEC · HOME","06:20","16°","RAIN","14°–19°","ic_city_day","ic_rain"),
("GOLDEN + SNOW","goldensnow","MUNICH","GERMANY","28 DEC · -7H","16:50","-1°","SNOW","-4°–1°","ic_city_day","ic_snow"),
("NIGHT + STORM","nightstorm","SINGAPORE","SINGAPORE","28 DEC · ±0H","23:10","26°","STORM","25°–30°","ic_city","ic_storm"),
("NOON + HEAT","noonheat","BANGKOK","THAILAND","28 DEC · -1H","12:40","35°","CLEAR","27°–36°","ic_city_day","ic_sun"),
("DUSK + FOG","duskfog","LONDON","UK","28 DEC · -8H","17:30","6°","FOG","4°–9°","ic_city","ic_fog"),
("DEEP NIGHT + AURORA","aurora","TROMSO","NORWAY","28 DEC · -7H","01:20","-6°","CLEAR","-9°–-3°","ic_city","ic_moon")])
