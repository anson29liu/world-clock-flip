#!/usr/bin/env python3
"""v7 preview: hand-drawn decor, no city orange line, content up, bigger flip.
Image only; does not touch APK/source/publish."""
from PIL import Image, ImageDraw, ImageFont, ImageFilter
import os, math, random
os.chdir(os.path.dirname(os.path.abspath(__file__)))
S=3
def font(sp,w="Regular"):
    return ImageFont.truetype(f"/usr/share/fonts/truetype/noto/NotoSansDisplay-{w}.ttf",max(8,int(sp*S)))
def tw(t,sp,w="Regular",ls=0):
    d=ImageDraw.Draw(Image.new('RGB',(4,4)))
    return d.textlength(t,font=font(sp,w))/S+ls*max(0,len(t)-1)
def fit(t,avail,base,mn,w="Regular",ls=0):
    if tw(t,base,w,ls)<=avail:return base
    lo,hi=mn,base
    for _ in range(24):
        mid=(lo+hi)/2
        if tw(t,mid,w,ls)<=avail:lo=mid
        else:hi=mid
    return max(mn,lo)
def text(d,x,y,t,sp,w="Regular",fill=(255,255,255,255),right=None,ls=0,anchor=None):
    f=font(sp,w)
    if anchor:
        d.text((x*S,y*S),t,font=f,fill=fill,anchor=anchor);return tw(t,sp,w,ls)
    width=tw(t,sp,w,ls);cx=(right-width) if right else x
    for ch in t:
        d.text((cx*S,y*S),ch,font=f,fill=fill)
        cx+=d.textlength(ch,font=f)/S+ls
    return width
WHT=(255,255,255,255);MUT=(196,212,224,255);AMB=(240,164,60,255)
INK=(34,48,62,255);CMUT=(102,116,128,255)

def backdrop(W,H):
    img=Image.new('RGBA',(W*S,H*S),(96,140,180,255));d=ImageDraw.Draw(img,'RGBA')
    for i in range(H*S):
        t=i/(H*S);d.line([(0,i),(W*S,i)],fill=(int(96+70*t),int(142-18*t),int(184-84*t),255))
    soft=Image.new('RGBA',img.size,(0,0,0,0));sd=ImageDraw.Draw(soft)
    sd.ellipse([W*0.5*S,-90*S,W*1.2*S,130*S],fill=(66,104,76,120))
    sd.ellipse([-90*S,H*0.55*S,170*S,H*1.25*S],fill=(58,96,70,110))
    img.alpha_composite(soft.filter(ImageFilter.GaussianBlur(28*S)));return img
def paste(img,name,x,y,w,alpha=1.0):
    im=Image.open(f'res/drawable-nodpi/{name}.png').convert('RGBA')
    im=im.resize((int(w*S),int(w*S)),Image.LANCZOS)
    if alpha<1:im.putalpha(im.getchannel('A').point(lambda a:int(a*alpha)))
    img.alpha_composite(im,(int(x*S),int(y*S)))

# ---- hand-drawn (Japanese sketch) weather ----
def jline(d,pts,col,w=2.0,seed=1,jit=0.9,passes=2):
    rnd=random.Random(seed)
    for p in range(passes):
        pp=[]
        for i,(x,y) in enumerate(pts):
            j=0 if i in (0,len(pts)-1) else jit
            pp.append(((x+rnd.uniform(-j,j))*S,(y+rnd.uniform(-j,j))*S))
        c=col if p==0 else col[:3]+(int(col[3]*0.45),)
        d.line(pp,fill=c,width=max(1,int((w-p*0.7)*S)),joint='curve')
def cloud_pts(cx,cy,w,h):
    # top envelope of overlapping circles -> proper bumpy cloud, flat-ish bottom
    circles=[(-0.30,0.10,0.22),(-0.10,-0.16,0.32),(0.16,-0.10,0.29),(0.38,0.08,0.19)]
    pts=[]
    for i in range(49):
        t=i/48;rx=-0.48+t*0.96
        top=0.30
        for ccx,ccy,r in circles:
            dx=rx-ccx
            if abs(dx)<r:
                top=min(top,ccy-math.sqrt(r*r-dx*dx)*1.15)
        pts.append((cx+rx*w,cy+top*h))
    pts+=[(cx+w*0.42,cy+h*0.32),(cx+w*0.14,cy+h*0.28),(cx-w*0.14,cy+h*0.34),(cx-w*0.40,cy+h*0.30)]
    return pts
def hand_icon(img,cx,cy,size,kind,dark=False):
    layer=Image.new('RGBA',img.size,(0,0,0,0))
    d=ImageDraw.Draw(layer,'RGBA')
    ink=(70,92,112,255) if dark else (240,247,252,255)
    sun=(232,150,28,255);rain=(70,140,210,255);bolt=(240,170,30,255)
    if kind=='clear':
        r=size*0.24;pts=[]
        for i in range(37):
            a=i/36*2*math.pi;rr=r*(1+0.05*math.sin(a*5))
            pts.append((cx+math.cos(a)*rr,cy+math.sin(a)*rr))
        # pale fill
        d.polygon([(x*S,y*S) for x,y in pts],fill=(255,205,90,90 if not dark else 70))
        jline(d,pts,sun,w=max(1.4,size*0.045),seed=7,jit=size*0.02)
        for k in range(8):
            a=math.radians(k*45+8)
            x0,y0=cx+math.cos(a)*r*1.45,cy+math.sin(a)*r*1.45
            x1,y1=cx+math.cos(a)*r*2.0,cy+math.sin(a)*r*2.0
            mid=((x0+x1)/2+math.cos(a+1.57)*size*0.02,(y0+y1)/2+math.sin(a+1.57)*size*0.02)
            jline(d,[(x0,y0),mid,(x1,y1)],sun,w=max(1.4,size*0.045),seed=20+k,jit=size*0.02)
    else:
        cw,ch=size*0.94,size*0.60
        ccy=cy-size*0.10 if kind!='cloudy' else cy
        # v6-proportioned cloud mask, sketchy double outline
        m=Image.new('L',(int(cw*S),int(ch*S)),0);md=ImageDraw.Draw(m)
        md.ellipse([cw*0.02*S,ch*0.38*S,cw*0.52*S,ch*0.92*S],fill=255)
        md.ellipse([cw*0.24*S,ch*0.08*S,cw*0.72*S,ch*0.88*S],fill=255)
        md.ellipse([cw*0.52*S,ch*0.34*S,cw*0.98*S,ch*0.92*S],fill=255)
        md.rectangle([cw*0.10*S,ch*0.55*S,cw*0.90*S,ch*0.92*S],fill=255)
        fill_layer=Image.new('RGBA',m.size,(255,255,255,30 if not dark else 42))
        fill_layer.putalpha(m.point(lambda a:int(a*(30 if not dark else 42)/255)))
        layer.alpha_composite(fill_layer,(int(cx*S-cw*S/2),int(ccy*S-ch*S/2)))
        edge=m.filter(ImageFilter.MaxFilter(int(max(1.6,size*0.05)*S)|1))
        ring=Image.new('L',m.size,0);ring.paste(edge,(0,0))
        rp,ip=ring.load(),m.load()
        for yy in range(m.size[1]):
            for xx in range(m.size[0]):
                if ip[xx,yy]>0:rp[xx,yy]=0
        for dx,dy,alpha in [(0,0,255),(1.2,0.8,110),(-1.0,1.0,80)]:
            rl=Image.new('RGBA',m.size,ink[:3]+(alpha,))
            rl.putalpha(ring.point(lambda a:int(a*alpha/255)))
            layer.alpha_composite(rl,(int(cx*S-cw*S/2+dx*S),int(ccy*S-ch*S/2+dy*S)))
        d=ImageDraw.Draw(layer,'RGBA')
        if kind=='rain':
            for i,dx in enumerate((-0.28,-0.09,0.10,0.29)):
                x=cx+dx*size
                jline(d,[(x,cy+size*0.20),(x-size*0.05,cy+size*0.34),(x-size*0.09,cy+size*0.46)],rain,w=max(1.3,size*0.04),seed=30+i)
        elif kind=='snow':
            for i,dx in enumerate((-0.28,-0.09,0.10,0.29)):
                x,y=cx+dx*size,cy+size*0.34;r=size*0.07
                for a in (0,60,120):
                    ar=math.radians(a)
                    jline(d,[(x-math.cos(ar)*r,y-math.sin(ar)*r),(x+math.cos(ar)*r,y+math.sin(ar)*r)],(140,195,240,255),w=1.3,seed=40+i)
        elif kind=='storm':
            bp=[(cx+size*0.06,cy+size*0.12),(cx-size*0.14,cy+size*0.34),(cx+size*0.01,cy+size*0.34),(cx-size*0.07,cy+size*0.54),(cx+size*0.18,cy+size*0.28),(cx+size*0.03,cy+size*0.28)]
            d.polygon([(x*S,y*S) for x,y in bp],fill=bolt)
            jline(d,bp+[bp[0]],(200,130,20,255),w=1.2,seed=55)
        elif kind=='fog':
            for i,ww in enumerate((0.70,0.52,0.62)):
                yy=cy+size*(0.20+i*0.14)
                jline(d,[(cx-ww*size/2,yy),(cx,yy+size*0.015),(cx+ww*size/2,yy)],ink,w=max(1.3,size*0.04),seed=60+i)

    img.alpha_composite(layer)

PEACH=[(0,(255,226,190)),(0.55,(250,205,172)),(1,(243,188,164))]
BLUE=[(0,(214,236,244)),(0.55,(228,242,240)),(1,(242,244,230))]
WARM=[(0,(255,232,196)),(0.55,(255,214,160)),(1,(248,196,140))]

def top(img,H):
    ov=Image.new('RGBA',img.size,(0,0,0,0));od=ImageDraw.Draw(ov)
    od.rounded_rectangle([0,0,370*S,H*S],radius=int(22*S),fill=(22,40,58,148),outline=(255,255,255,64),width=2)
    img.alpha_composite(ov);d=ImageDraw.Draw(img,'RGBA')
    text(d,14,10,"LANTIAN VILLAGE · TAIWAN",10.5,"Medium",WHT,ls=0.7)
    text(d,0,10,"SUN 27 DEC",10.5,"Medium",MUT,right=356,ls=0.7)
    d.rounded_rectangle([14*S,26*S,40*S,29*S],radius=2,fill=AMB)
    text(d,13,32,"15°",56,"Light",WHT)
    cx,cy=101,34
    d.rounded_rectangle([cx*S,cy*S,(cx+32)*S,(cy+66)*S],radius=int(16*S),fill=(14,32,48,185),outline=(255,255,255,66),width=2)
    for t,yy in [("13°",cy+6),("19°",cy+66-6-16)]:
        text(d,cx+(32-tw(t,13,"SemiBold"))/2,yy,t,13,"SemiBold",WHT)
    d.line([((cx+16)*S,(cy+27)*S),((cx+16)*S,(cy+39)*S)],fill=AMB,width=4)
    hand_icon(img,164,67,52,'cloudy',dark=False)
    d=ImageDraw.Draw(img,'RGBA')
    for i,t in enumerate(["23","55"]):
        bx,by,bw,bh=196+i*84,30,76,94
        d.rounded_rectangle([bx*S,(by+3)*S,(bx+bw)*S,(by+bh+3)*S],radius=int(15*S),fill=(0,0,0,64))
        d.rounded_rectangle([bx*S,by*S,(bx+bw)*S,(by+bh)*S],radius=int(15*S),fill=(250,249,246,246))
        d.rounded_rectangle([bx*S,by*S,(bx+bw)*S,(by+bh/2)*S],radius=int(15*S),fill=(255,255,255,54))
        text(d,bx+bw/2,by+bh/2-4,t,48,"SemiBold",INK,anchor='mm')
        d.line([(bx*S,(by+bh/2)*S),((bx+bw)*S,(by+bh/2)*S)],fill=(176,184,192,255),width=2)
        for hx in (bx+3,bx+bw-3):
            d.ellipse([(hx-2.6)*S,(by+bh/2-2.6)*S,(hx+2.6)*S,(by+bh/2+2.6)*S],fill=(154,164,174,255))
    text(d,14,104,"OVERCAST · FEELS 14°",12.5,"SemiBold",WHT,ls=0.5)

def card(img,bx,by,bw,name,ct,dt,tm,wt,wc,land,kind,bg,small=False):
    bh=98;cpad=12 if small else 14;inner=bw-2*cpad;ix=bx+cpad
    layer=Image.new('RGBA',(bw*S,bh*S),(0,0,0,0));ld=ImageDraw.Draw(layer)
    for i in range(bh*S):
        t=i/(bh*S)
        for (p0,c0),(p1,c1) in zip(bg,bg[1:]):
            if p0<=t<=p1:
                u=(t-p0)/max(1e-6,p1-p0);col=tuple(int(c0[j]+(c1[j]-c0[j])*u) for j in range(3));break
        ld.line([(0,i),(bw*S,i)],fill=col+(240,))
    mask=Image.new('L',(bw*S,bh*S),0);md=ImageDraw.Draw(mask)
    md.rounded_rectangle([0,0,bw*S,bh*S],radius=int(18*S),fill=255)
    layer.putalpha(mask.point(lambda a:int(a*240/255)))
    img.alpha_composite(layer,(bx*S,by*S))
    d=ImageDraw.Draw(img,'RGBA')
    # NO orange line above city; content moved up
    land_sz=15 if small else 17;reserve=30 if small else 36
    nsp=fit(name,inner-land_sz-5-reserve,15 if small else 16,7.5,"Bold",ls=0.3)
    nw=text(d,ix,by+10,name,nsp,"Bold",INK,ls=0.3)
    paste(img,land,ix+nw+4,by+9,land_sz,alpha=0.92)
    # hand decor right-top, centre aligned with city row (~by+18)
    hand_icon(img,bx+bw-(17 if small else 20),by+18,26 if small else 32,kind,dark=True)
    d=ImageDraw.Draw(img,'RGBA')
    dsp=fit(dt,inner*0.58,9.5 if small else 10,6,"SemiBold",ls=0.3);dw=tw(dt,dsp,"SemiBold",0.3)
    csp=fit(ct,inner-dw-8,9.5 if small else 10,6,"SemiBold",ls=0.3)
    text(d,ix,by+33,ct,csp,"SemiBold",CMUT,ls=0.3)
    text(d,0,by+33,dt,dsp,"SemiBold",CMUT,right=bx+bw-cpad,ls=0.3)
    d.line([(ix*S,(by+49)*S),((bx+bw-cpad)*S,(by+49)*S)],fill=(150,165,175,170),width=2)
    ww=38 if small else 48
    tsp=fit("88:88",inner-ww-10,31,11)
    baseline=by+bh-8
    probe=ImageDraw.Draw(Image.new('RGB',(4,4)))
    bb=probe.textbbox((0,0),"88:88",font=font(tsp,"Regular"),anchor='ls')
    digit_top=baseline+bb[1]/S
    text(d,ix,baseline,tm,tsp,"Regular",INK,anchor='ls')
    vx=ix+inner-ww-6
    d.line([(vx*S,digit_top*S),(vx*S,baseline*S)],fill=(214,132,18,255),width=4)
    wx=vx+6
    if small:
        hand_icon(img,wx+6,baseline-16,12,kind,dark=True)
        d=ImageDraw.Draw(img,'RGBA')
        text(d,wx+15,baseline-23,wt,12.5,"Bold",INK,anchor='lt')
        csp2=fit(wc,ww,8.5,5.5,"SemiBold",ls=0.4)
        text(d,wx,baseline,wc,csp2,"SemiBold",CMUT,ls=0.4,anchor='ls')
    else:
        hand_icon(img,wx+7,digit_top+6,13,kind,dark=True)
        d=ImageDraw.Draw(img,'RGBA')
        text(d,wx+17,digit_top,wt,14.5,"Bold",INK,anchor='lt')
        csp2=fit(wc,ww,9.5,5.5,"SemiBold",ls=0.6)
        text(d,wx,baseline,wc,csp2,"SemiBold",CMUT,ls=0.6,anchor='ls')

def render(cards,out):
    H=242;img=backdrop(370,H);top(img,H)
    if cards==2:
        card(img,12,134,169,"BARCELONA","SPAIN","27 DEC · -7H","16:55","14°","CLOUDY","ic_barcelona_day","cloudy",PEACH)
        card(img,189,134,169,"DEVINE","TEXAS, USA","27 DEC · -14H","09:55","11°","CLEAR","ic_devine_day","clear",BLUE)
    else:
        card(img,12,134,110,"KAOHSIUNG","TAIWAN","27 DEC · HOME","23:55","15°","OVERCAST","ic_kaohsiung_day","cloudy",WARM,small=True)
        card(img,130,134,110,"BARCELONA","SPAIN","27 DEC · -7H","16:55","14°","CLOUDY","ic_barcelona_day","cloudy",PEACH,small=True)
        card(img,248,134,110,"DEVINE","TEXAS, USA","27 DEC · -14H","09:55","11°","CLEAR","ic_devine_day","clear",BLUE,small=True)
    img.save(out);print(out,img.size)

render(2,'../your_files/WorldClockFlip-design-v7.png')
render(3,'../your_files/WorldClockFlip-design-v7-abroad.png')
