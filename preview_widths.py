#!/usr/bin/env python3
"""Width-tier preview: narrow (285x480dp, screenshot ratio) + normal
(370x460dp). Mirrors WidgetProvider.metrics/fitSp with PIL measuring;
asserts every text fits its column."""
from PIL import Image, ImageDraw, ImageFont
import os
os.chdir(os.path.dirname(os.path.abspath(__file__)))
S = 2.6  # px per dp
def font(sp, w="Regular"):
    return ImageFont.truetype(f"/usr/share/fonts/truetype/noto/NotoSansDisplay-{w}.ttf", max(8, int(sp*S)))
def tw(text, sp, w="Regular"):
    return ImageDraw.Draw(Image.new('RGB',(4,4))).textlength(text, font=font(sp,w))/S
def fit(text, avail, base, mn, w="Regular"):
    lo, hi = mn, base
    if tw(text, base, w) <= avail*0.89: return base
    for _ in range(24):
        mid=(lo+hi)/2
        if tw(text, mid, w) <= avail*0.89: lo=mid
        else: hi=mid
    return max(mn, lo)
def clamp(v,a,b): return max(a,min(b,v))

def metrics(W,H,cards=2):
    scale=min(clamp(W/370,.70,1.02), clamp(H/400,.85,1.04))
    pad=clamp(12*scale,8,13); flip=clamp(62*scale,46,66)
    icon=clamp(56*scale,34,66); cap=clamp(34*scale,26,34)
    left=W-2*pad-(2*flip+6)-icon-4
    if left<72:
        cut=min(icon-26,72-left)
        if cut>0: icon-=cut; left+=cut
    if left<64:
        cut=min(flip-40,(64-left)/2)
        if cut>0: flip-=cut; left+=2*cut
    left=max(36,left)
    card=(W-2*pad-(cards-1)*8)/cards
    cpad=clamp((11 if cards==3 else 13)*scale,7,13); inner=max(28,card-2*cpad)
    return dict(scale=scale,pad=pad,flip=flip,icon=icon,cap=cap,left=left,card=card,cpad=cpad,inner=inner)

def render(W,H,path,ncards=2):
    m=metrics(W,H,ncards); img=Image.new('RGBA',(int(W*S),int(H*S)),(52,76,102,255))
    d=ImageDraw.Draw(img,'RGBA'); WHT=(255,255,255,255); MUT=(205,220,232,255); AMB=(245,166,35,255)
    def T(x,y,text,sp,w="Regular",fill=WHT,right=None):
        f=font(sp,w); wd=d.textlength(text,font=f)
        d.text(((right*S-wd) if right else x*S, y*S), text, font=f, fill=fill)
        return wd/S
    x0=m['pad']; y=m['pad']
    place="LANTIAN VILLAGE · TAIWAN"
    T(x0,y,place,fit(place,m['left'],11,6.5,"Medium"),"Medium")
    T(0,y,"SUN 27 DEC",fit("SUN 27 DEC",2*m['flip']+6,12*m['scale'],8,"Medium"),"Medium",MUT,right=W-m['pad'])
    d.rounded_rectangle([x0*S,(y+16)*S,(x0+34)*S,(y+19)*S],radius=2,fill=AMB)
    tsp=fit("15°",m['left']-m['cap']-8,52*m['scale'],24,"Light")
    T(x0,y+24,"15°",tsp,"Light")
    cx=x0+m['left']-m['cap']; cy=y+26
    d.rounded_rectangle([cx*S,cy*S,(cx+m['cap'])*S,(cy+58*m['scale'])*S],radius=int(14*S),fill=(13,32,48,180),outline=(255,255,255,60),width=2)
    capsp=fit("19°",m['cap']-4,12*m['scale'],8,"SemiBold")
    for t,yy in [("13°",cy+6),("19°",cy+58*m['scale']-6-capsp*1.3)]:
        T(cx+(m['cap']-tw(t,capsp,"SemiBold"))/2,yy,t,capsp,"SemiBold")
    d.line([((cx+m['cap']/2)*S,(cy+24*m['scale'])*S),((cx+m['cap']/2)*S,(cy+36*m['scale'])*S)],fill=AMB,width=3)
    T(x0,y+24+tsp*1.25,"OVERCAST",fit("OVERCAST",m['left'],14*m['scale'],8,"SemiBold"),"SemiBold")
    ic=Image.open('res/drawable-nodpi/ic_cloud.png').resize((int(m['icon']*S),)*2,Image.LANCZOS)
    img.alpha_composite(ic,(int((x0+m['left']+2)*S),int((y+30)*S))); d=ImageDraw.Draw(img,'RGBA')
    fx=W-m['pad']-(2*m['flip']+6); fy=y+18
    for i,t in enumerate(["23","25"]):
        bx=fx+i*(m['flip']+6)
        d.rounded_rectangle([bx*S,fy*S,(bx+m['flip'])*S,(fy+m['flip']*1.24)*S],radius=int(12*S),fill=(250,250,247,242))
        fsp=fit(t,m['flip']-8,40*m['scale'],20,"SemiBold")
        T(bx+(m['flip']-tw(t,fsp,"SemiBold"))/2,fy+m['flip']*0.34,t,fsp,"SemiBold",(31,45,59,255))
    chip_y=fy+m['flip']*1.24+16; chip_w=(W-2*m['pad']-16)/3
    for i,t in enumerate(["FEELS 14°","RAIN 2%","SUNSET 17:22"]):
        bx=x0+i*(chip_w+8)
        d.rounded_rectangle([bx*S,chip_y*S,(bx+chip_w)*S,(chip_y+30)*S],radius=int(15*S),fill=(13,32,48,140))
        csp=fit(t,chip_w-10,12*m['scale'],8,"Medium")
        T(bx+(chip_w-tw(t,csp,"Medium"))/2,chip_y+7,t,csp,"Medium")
    card_y=chip_y+42; card_h=H-card_y-m['pad']
    cards=[("BARCELONA","SPAIN","27 DEC · -7H","16:25","14°","CLOUDY","ic_barcelona_day","ic_cloud_day",(232,238,242)),
           ("DEVINE","TEXAS, USA","27 DEC · -14H","09:25","8°","CLEAR","ic_devine_day","ic_sun",(205,232,240))]
    if ncards==3:
        cards=[("KAOHSIUNG","TAIWAN","27 DEC · HOME","23:25","15°","CLOUDY","ic_kaohsiung_day","ic_cloud_day",(250,232,190))]+cards
    checks=[]
    for i,(nm,ct,dt,tm,wt,wc,ci,wi,bg) in enumerate(cards):
        bx=x0+i*(m['card']+8); ink=(31,45,59,255); mut=(96,112,128,255)
        d.rounded_rectangle([bx*S,card_y*S,(bx+m['card'])*S,(card_y+card_h)*S],radius=int(18*S),fill=bg+(235,))
        ix=bx+m['cpad']; iy=card_y+m['cpad']; inner=m['inner']
        d.rounded_rectangle([ix*S,iy*S,(ix+30)*S,(iy+4)*S],radius=2,fill=(214,132,18,255))
        narrow=ncards==3; land=clamp((18 if narrow else 22)*m['scale'],11 if narrow else 14,22)
        nsp=fit(nm,inner-(12 if narrow else 16)-land-4,(14 if narrow else 18)*m['scale'],6,"Bold")
        T(ix,iy+10,nm,nsp,"Bold",ink); checks.append((nm,tw(nm,nsp,"Bold"),inner-(12 if narrow else 16)-land-4))
        cim=Image.open(f'res/drawable-nodpi/{ci}.png').resize((int(land*S),)*2,Image.LANCZOS)
        img.alpha_composite(cim,(int((ix+tw(nm,nsp,"Bold")+4)*S),int((iy+10)*S))); d=ImageDraw.Draw(img,'RGBA')
        meta=(9.5 if narrow else 10.5)*m['scale']; dsp=fit(dt,inner*.62,meta,6,"SemiBold")
        dw=tw(dt,dsp,"SemiBold"); csp=fit(ct,inner-dw-(6 if narrow else 10),meta,5,"SemiBold")
        T(ix,iy+10+nsp*1.35+4,ct,csp,"SemiBold",mut)
        T(0,iy+10+nsp*1.35+4,dt,dsp,"SemiBold",mut,right=bx+m['card']-m['cpad'])
        checks += [(ct,tw(ct,csp,"SemiBold"),inner-dw-(6 if narrow else 10)),(dt,dw,inner*.62)]
        dy=iy+10+nsp*1.35+4+meta*1.5+8
        d.line([(ix*S,dy*S),((bx+m['card']-m['cpad'])*S,dy*S)],fill=(150,165,175,255),width=2)
        halo=min((72 if narrow else 108)*m['scale'],m['card']*.74,H*.24)
        stage_top=dy+8
        weather_w=clamp(inner*.38,34,46) if narrow else clamp(inner*.36,38,52)
        stacked=(inner-weather_w-10)<42
        time_sp=fit("88:88",inner if stacked else inner-weather_w-10,(24 if narrow else 36)*m['scale'],13,"Regular")
        cond_sp=fit(wc,weather_w,(9 if narrow else 10.5)*m['scale'],7,"SemiBold")
        row_h=(time_sp*1.2+cond_sp*2.6+6) if stacked else time_sp*1.25
        row_y=card_y+card_h-m['cpad']-row_h-6
        hx=bx+(m['card']-halo)/2; hy=stage_top+max(0,(row_y-stage_top-halo)/2)
        d.ellipse([hx*S,hy*S,(hx+halo)*S,(hy+halo)*S],fill=(255,255,255,40),outline=(255,255,255,70),width=2)
        big=halo*.82
        bim=Image.open(f'res/drawable-nodpi/{wi}.png').resize((int(big*S),)*2,Image.LANCZOS)
        bim.putalpha(bim.getchannel('A').point(lambda a:int(a*.25)))
        img.alpha_composite(bim,(int((bx+(m['card']-big)/2)*S),int((hy+(halo-big)/2)*S))); d=ImageDraw.Draw(img,'RGBA')
        if stacked:
            T(ix,row_y,tm,time_sp,"Regular",ink); checks.append((tm,tw(tm,time_sp),inner))
            wicon=clamp(17*m['scale'],12,17); wy=row_y+time_sp*1.2+2
            wim=Image.open(f'res/drawable-nodpi/{wi}.png').resize((int(wicon*S),)*2,Image.LANCZOS)
            img.alpha_composite(wim,(int(ix*S),int(wy*S))); d=ImageDraw.Draw(img,'RGBA')
            wtsp=fit(wt,inner-wicon-2,(12.5 if narrow else 15)*m['scale'],9,"Bold")
            T(ix+wicon+2,wy,wt,wtsp,"Bold",ink)
            csp2=fit(wc,inner-wicon-tw(wt,wtsp,"Bold")-8,(9 if narrow else 10.5)*m['scale'],7,"SemiBold")
            T(ix+wicon+2+tw(wt,wtsp,"Bold")+4,wy+2,wc,csp2,"SemiBold",mut)
            checks += [(wt,tw(wt,wtsp,"Bold"),inner-wicon-2),(wc,tw(wc,csp2,"SemiBold"),inner-wicon-tw(wt,wtsp,"Bold")-8)]
            continue
        T(ix,row_y,tm,time_sp,"Regular",ink); checks.append((tm,tw(tm,time_sp),inner-weather_w-10))
        vx=ix+inner-weather_w-6
        padb=max(2,(time_sp-cond_sp)*.21)
        d.line([(vx*S,(row_y+row_h-padb-time_sp*1.05)*S),(vx*S,(row_y+row_h-padb)*S)],fill=(214,132,18,255),width=4)
        wx=vx+5; wicon=clamp(17*m['scale'],12,17)
        wim=Image.open(f'res/drawable-nodpi/{wi}.png').resize((int(wicon*S),)*2,Image.LANCZOS)
        img.alpha_composite(wim,(int(wx*S),int((row_y+2)*S))); d=ImageDraw.Draw(img,'RGBA')
        wtsp=fit(wt,weather_w-wicon-2,(12.5 if narrow else 15)*m['scale'],9,"Bold")
        T(wx+wicon+2,row_y,wt,wtsp,"Bold",ink)
        T(wx,row_y+row_h-padb-cond_sp*1.25,wc,cond_sp,"SemiBold",mut)
        checks += [(wt,tw(wt,wtsp,"Bold"),weather_w-wicon-2),(wc,tw(wc,cond_sp,"SemiBold"),weather_w)]
    checks += [(place,tw(place,fit(place,m['left'],11,6.5,"Medium"),"Medium"),m['left']),
               ("15°",tw("15°",tsp,"Light"),m['left']-m['cap']-8),
               ("OVERCAST",tw("OVERCAST",fit("OVERCAST",m['left'],14*m['scale'],8,"SemiBold"),"SemiBold"),m['left'])]
    bad=[c for c in checks if c[1]>c[2]+0.5]
    img.save(path)
    print(path, f"W={W} H={H} scale={m['scale']:.2f} left={m['left']:.0f} card={m['card']:.0f} inner={m['inner']:.0f}",
          "OVERFLOW",bad if bad else "all-fit")
    return m,bad

render(285,480,'../your_files/WorldClockFlip-preview-narrow.png')
render(285,480,'../your_files/WorldClockFlip-preview-narrow3.png',3)
render(370,460,'../your_files/WorldClockFlip-preview.png')
