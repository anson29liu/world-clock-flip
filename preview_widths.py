#!/usr/bin/env python3
"""Compact-first preview (v1.12): 370x250dp compact, 370x180dp short,
370x460dp tall (cards capped, panel wraps content only, centred),
narrow 3-card 285x300dp. Mirrors WidgetProvider.metrics/fitSp;
asserts all-fit incl. total content height <= widget height."""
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

def metrics(W,H,cards=2,prev_stage=False,prev_h=None):
    eff=prev_h if (prev_h and 265<=prev_h<=280 and 265<=H<=280) else H
    scale=min(clamp(W/370,.70,1.02), clamp(eff/255,.85,1.04))
    if eff<240: scale*=clamp(eff/240,.62,1)
    chips=H>310
    for _ in range(24):
        extreme=H<200
        pad=clamp(12*scale,4 if extreme else 6,13); padv=clamp(10*scale,3 if extreme else 6,12)
        flip=clamp(76*scale,34 if extreme else 44,78)
        icon=clamp(52*scale,22 if extreme else 30,56); cap=clamp(32*scale,20 if extreme else 24,34)
        capH=clamp(66*scale,30 if extreme else 38,68); card_margin=clamp(10*scale/.85,4 if extreme else 6,10)
        leftH=(11+9+6)*min(1,scale/.85)+max(56*scale*1.05,capH)+12.5*scale*1.15
        rightH=12*scale*1.15+8*min(1,scale/.85)+flip*94/76
        chipsH=(12*scale*1.15+16+8) if chips else 0
        top_ded=2*padv+max(leftH,rightH)+chipsH+card_margin
        min_card=52 if extreme else 64
        if top_ded+min_card<=H or scale<=.36: break
        scale*=.94
    left=W-2*pad-(2*flip+8)-icon-4
    if left<72:
        cut=min(icon-22,72-left)
        if cut>0: icon-=cut; left+=cut
    if left<64:
        cut=min(flip-34,(64-left)/2)
        if cut>0: flip-=cut; left+=2*cut
    left=max(30,left)
    card=(W-2*pad-(cards-1)*8)/cards
    cpad=clamp((12 if cards==3 else 14)*scale,4,15); inner=max(0,card-2*cpad)
    desired=98 if eff<=270 else clamp(98+(eff-270)*.35,98,182)
    cardH=clamp(min(desired,H-top_ded),52 if H<200 else 64,182)
    stage=(cardH>=136) if prev_stage else (cardH>=148)
    return dict(scale=scale,card_scale=scale*(.80 if H<200 else .88 if H<240 else 1),pad=pad,padv=padv,flip=flip,icon=icon,cap=cap,capH=capH,left=left,card=card,cpad=cpad,inner=inner,
                cardH=cardH,stage=stage,chips=chips,top_ded=top_ded,card_margin=card_margin,
                content_h=top_ded+cardH)

def render(W,H,path,ncards=2):
    m=metrics(W,H,ncards); img=Image.new('RGBA',(int(W*S),int(H*S)),(52,76,102,255))
    d=ImageDraw.Draw(img,'RGBA'); WHT=(255,255,255,255); MUT=(205,220,232,255); AMB=(245,166,35,255)
    def T(x,y,text,sp,w="Regular",fill=WHT,right=None):
        f=font(sp,w); wd=d.textlength(text,font=f)
        d.text(((right*S-wd) if right else x*S, y*S), text, font=f, fill=fill)
        return wd/S
    x0=m['pad']
    content_h=m['content_h']
    y=max(0,(H-content_h)/2)
    d.rounded_rectangle([0,y*S,W*S,(y+content_h)*S],radius=int(20*S),fill=(20,38,56,150))
    y+=m['padv']
    place="LANTIAN VILLAGE · TAIWAN"
    T(x0,y,place,fit(place,m['left'],11,6.5,"Medium"),"Medium")
    T(0,y,"SUN 27 DEC",fit("SUN 27 DEC",2*m['flip']+6,12*m['scale'],8,"Medium"),"Medium",MUT,right=W-m['pad'])
    d.rounded_rectangle([x0*S,(y+16)*S,(x0+34)*S,(y+19)*S],radius=2,fill=AMB)
    tsp=fit("15°",m['left']-m['cap']-8,56*m['scale'],24,"Light")
    T(x0,y+24,"15°",tsp,"Light")
    cx=x0+m['left']-m['cap']; cy=y+26
    d.rounded_rectangle([cx*S,cy*S,(cx+m['cap'])*S,(cy+m['capH'])*S],radius=int(14*S),fill=(13,32,48,180),outline=(255,255,255,60),width=2)
    capsp=fit("19°",m['cap']-4,13*m['scale'],8,"SemiBold")
    for t,yy in [("13°",cy+5),("19°",cy+m['capH']-5-capsp*1.3)]:
        T(cx+(m['cap']-tw(t,capsp,"SemiBold"))/2,yy,t,capsp,"SemiBold")
    d.line([((cx+m['cap']/2)*S,(cy+m['capH']/2-6*m['scale'])*S),((cx+m['cap']/2)*S,(cy+m['capH']/2+6*m['scale'])*S)],fill=AMB,width=3)
    cond_candidates=["THUNDERSTORM · FEELS -12°","STORM · FEELS -12°","FEELS -12°"] if H<200 else ["OVERCAST · FEELS 14°"]
    cond_text=next((c for c in cond_candidates if tw(c,12.5*m['scale'],"SemiBold")<=m['left']*.89),cond_candidates[-1])
    T(x0,y+24+tsp*1.25,cond_text,fit(cond_text,m['left'],12.5*m['scale'],7,"SemiBold"),"SemiBold")
    ic=Image.open('res/drawable-nodpi/ic_cloud.png').convert('RGBA').resize((int(m['icon']*S),)*2,Image.LANCZOS)
    img.alpha_composite(ic,(int((x0+m['left']+2)*S),int((y+30)*S))); d=ImageDraw.Draw(img,'RGBA')
    fx=W-m['pad']-(2*m['flip']+8); fy=y+18
    for i,t in enumerate(["23","55"]):
        bx=fx+i*(m['flip']+8)
        d.rounded_rectangle([bx*S,fy*S,(bx+m['flip'])*S,(fy+m['flip']*94/76)*S],radius=int(12*S),fill=(250,250,247,242))
        fsp=fit(t,m['flip']-8,48*m['scale'],20,"SemiBold")
        T(bx+(m['flip']-tw(t,fsp,"SemiBold"))/2,fy+m['flip']*0.34,t,fsp,"SemiBold",(31,45,59,255))
    chip_y=y-m['padv']+m['top_ded']-m['card_margin']-36; chip_w=(W-2*m['pad']-16)/3
    for i,t in enumerate(["FEELS 14°","RAIN 2%","SUNSET 17:22"] if m['chips'] else []):
        bx=x0+i*(chip_w+8)
        d.rounded_rectangle([bx*S,chip_y*S,(bx+chip_w)*S,(chip_y+26)*S],radius=int(15*S),fill=(13,32,48,140))
        csp=fit(t,chip_w-10,12*m['scale'],8,"Medium")
        T(bx+(chip_w-tw(t,csp,"Medium"))/2,chip_y+5,t,csp,"Medium")
    card_y=y-m['padv']+m['top_ded']-m['card_margin']; card_h=m['cardH']
    cards=[("BARCELONA","SPAIN","27 DEC · -7H","16:25","14°","CLOUDY","ic_barcelona_day","ic_cloud_day",(255,217,168)),
           ("DEVINE","TEXAS, USA","27 DEC · -14H","09:25","8°","CLEAR","ic_devine_day","ic_sun",(205,232,240))]
    if ncards==3:
        cards=[("KAOHSIUNG","TAIWAN","27 DEC · HOME","23:25","15°","CLOUDY","ic_kaohsiung_day","ic_cloud_day",(250,232,190))]+cards
    checks=[]
    for i,(nm,ct,dt,tm,wt,wc,ci,wi,bg) in enumerate(cards):
        bx=x0+i*(m['card']+8); ink=(31,45,59,255); mut=(96,112,128,255)
        d.rounded_rectangle([bx*S,card_y*S,(bx+m['card'])*S,(card_y+card_h)*S],radius=int(18*S),fill=bg+(235,))
        ix=bx+m['cpad']; iy=card_y+clamp(10*m['scale'],5,11); inner=m['inner']
        narrow=ncards==3; land=clamp((15 if narrow else 17)*m['card_scale'],11 if narrow else 13,18)
        decor_name='decor_sun' if wc=='CLEAR' else 'decor_clouds'
        decor_w=min((54 if narrow else 72)*m['scale'],m['card']*.55)
        dim=Image.open(f'res/drawable-nodpi/{decor_name}.png').convert('RGBA').resize((int(decor_w*S),int(decor_w*.52*S)),Image.LANCZOS)
        img.alpha_composite(dim,(int((bx+m['card']-decor_w-2)*S),int((card_y+1)*S))); d=ImageDraw.Draw(img,'RGBA')
        nsp=fit(nm,inner-(12 if narrow else 30)-land-4,(15 if narrow else 16)*m['card_scale'],6,"Bold")
        T(ix,iy,nm,nsp,"Bold",ink); checks.append((nm,tw(nm,nsp,"Bold"),inner-(12 if narrow else 30)-land-4))
        cim=Image.open(f'res/drawable-nodpi/{ci}.png').convert('RGBA').resize((int(land*S),)*2,Image.LANCZOS)
        img.alpha_composite(cim,(int((ix+tw(nm,nsp,"Bold")+4)*S),int(iy*S))); d=ImageDraw.Draw(img,'RGBA')
        meta=(9.5 if narrow else 10)*m['card_scale']; dsp=fit(dt,inner*(.58 if narrow else .62),meta,5.5,"SemiBold")
        dw=tw(dt,dsp,"SemiBold"); csp=fit(ct,inner-dw-(6 if narrow else 10),meta,4.5,"SemiBold")
        T(ix,iy+nsp*1.35+clamp(3*m['card_scale']/.85,1,3),ct,csp,"SemiBold",mut)
        T(0,iy+nsp*1.35+clamp(3*m['card_scale']/.85,1,3),dt,dsp,"SemiBold",mut,right=bx+m['card']-m['cpad'])
        checks += [(ct,tw(ct,csp,"SemiBold"),inner-dw-(6 if narrow else 10)),(dt,dw,inner*(.58 if narrow else .62))]
        dy=iy+nsp*1.3+clamp(3*m['card_scale']/.85,1,3)+meta*1.4+clamp(6*m['card_scale']/.85,2,6)
        d.line([(ix*S,dy*S),((bx+m['card']-m['cpad'])*S,dy*S)],fill=(150,165,175,255),width=2)
        halo=min((64 if narrow else 84)*m['scale'],m['card']*.62,clamp(card_h-118,36,64)) if m['stage'] else 0
        stage_top=dy+8
        weather_w=clamp(inner*.42,34,44) if narrow else clamp(inner*.36,40,54)
        stacked=(inner-weather_w-10) < tw('88:88',max(12,15*m['card_scale']))/0.89+3
        time_sp=fit("88:88",inner if stacked else inner-weather_w-10,31*m['card_scale'],13,"Regular")
        cond_sp=fit(wc,weather_w,(8.5 if narrow else 9.5)*m['card_scale'],7,"SemiBold")
        row_h=(time_sp*1.2+cond_sp*2.6+6) if stacked else time_sp*1.22
        row_y=card_y+card_h-clamp(8*m['scale'],4,9)-row_h
        hx=bx+(m['card']-halo)/2; hy=stage_top+max(0,(row_y-stage_top-halo)/2)
        if halo>0:
            d.ellipse([hx*S,hy*S,(hx+halo)*S,(hy+halo)*S],fill=(255,255,255,40),outline=(255,255,255,70),width=2)
            big=halo*.82
            bim=Image.open(f'res/drawable-nodpi/{wi}.png').convert('RGBA').resize((int(big*S),)*2,Image.LANCZOS)
            bim.putalpha(bim.getchannel('A').point(lambda a:int(a*.25)))
            img.alpha_composite(bim,(int((bx+(m['card']-big)/2)*S),int((hy+(halo-big)/2)*S))); d=ImageDraw.Draw(img,'RGBA')
        if stacked:
            T(ix,row_y,tm,time_sp,"Regular",ink); checks.append((tm,tw(tm,time_sp),inner))
            wicon=clamp(17*m['card_scale'],11,17); wy=row_y+time_sp*1.2+2
            wim=Image.open(f'res/drawable-nodpi/{wi}.png').convert('RGBA').resize((int(wicon*S),)*2,Image.LANCZOS)
            img.alpha_composite(wim,(int(ix*S),int(wy*S))); d=ImageDraw.Draw(img,'RGBA')
            wtsp=fit(wt,inner-wicon-2,(12.5 if narrow else 14.5)*m['card_scale'],9,"Bold")
            T(ix+wicon+2,wy,wt,wtsp,"Bold",ink)
            csp2=fit(wc,inner-wicon-tw(wt,wtsp,"Bold")-8,(8.5 if narrow else 9.5)*m['card_scale'],7,"SemiBold")
            T(ix+wicon+2+tw(wt,wtsp,"Bold")+4,wy+2,wc,csp2,"SemiBold",mut)
            checks += [(wt,tw(wt,wtsp,"Bold"),inner-wicon-2),(wc,tw(wc,csp2,"SemiBold"),inner-wicon-tw(wt,wtsp,"Bold")-8)]
            continue
        T(ix,row_y,tm,time_sp,"Regular",ink); checks.append((tm,tw(tm,time_sp),inner-weather_w-10))
        vx=ix+inner-weather_w-6
        padb=max(2,(time_sp-cond_sp)*.21)
        d.line([(vx*S,(row_y+row_h-padb-time_sp*1.05)*S),(vx*S,(row_y+row_h-padb)*S)],fill=(214,132,18,255),width=4)
        wx=vx+5; wicon=clamp(17*m['card_scale'],11,17)
        wim=Image.open(f'res/drawable-nodpi/{wi}.png').convert('RGBA').resize((int(wicon*S),)*2,Image.LANCZOS)
        img.alpha_composite(wim,(int(wx*S),int((row_y+2)*S))); d=ImageDraw.Draw(img,'RGBA')
        wtsp=fit(wt,weather_w-wicon-2,(12.5 if narrow else 14.5)*m['card_scale'],9,"Bold")
        T(wx+wicon+2,row_y,wt,wtsp,"Bold",ink)
        T(wx,row_y+row_h-padb-cond_sp*1.25,wc,cond_sp,"SemiBold",mut)
        checks += [(wt,tw(wt,wtsp,"Bold"),weather_w-wicon-2),(wc,tw(wc,cond_sp,"SemiBold"),weather_w)]
    checks += [(place,tw(place,fit(place,m['left'],11,6.5,"Medium"),"Medium"),m['left']),
               ("15°",tw("15°",tsp,"Light"),m['left']-m['cap']-8),
               (cond_text,tw(cond_text,fit(cond_text,m['left'],12.5*m['scale'],7,"SemiBold"),"SemiBold"),m['left'])]
    bad=[c for c in checks if c[1]>c[2]+0.5]
    if content_h>H+0.5: bad.append(("content_h",content_h,H))
    img.save(path)
    print(path, f"W={W} H={H} scale={m['scale']:.2f} left={m['left']:.0f} card={m['card']:.0f} inner={m['inner']:.0f}",
          f"cardH={m['cardH']:.0f} content={content_h:.0f} stage={m['stage']} chips={m['chips']}",
          "OVERFLOW",bad if bad else "all-fit")
    return m,bad

render(370,242,'../your_files/WorldClockFlip-preview.png')
render(370,180,'../your_files/WorldClockFlip-preview-short.png')
render(370,460,'../your_files/WorldClockFlip-preview-tall.png')
render(285,300,'../your_files/WorldClockFlip-preview-narrow3.png',3)

render(370,160,'../your_files/WorldClockFlip-preview-xshort.png')
