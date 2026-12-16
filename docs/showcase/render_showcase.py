#!/usr/bin/env python3
"""Source-based editorial illustrations, not APK screenshots. Python + Pillow, NumPy, CairoSVG.
Usage: python render_showcase.py /path/to/BitPrism /path/to/overlay
"""
import math,re,sys,io,csv,functools,os
from pathlib import Path
import numpy as np
from PIL import Image,ImageDraw,ImageFont,ImageFilter,ImageOps
import cairosvg
ROOT=Path(sys.argv[1]); OUT=Path(sys.argv[2])/'docs/showcase'; OUT.mkdir(parents=True,exist_ok=True)
SRC=ROOT/'app/src/main/java/com/prism/music'; REF=(SRC/'ui/theme/ReferenceBitChordIcons.kt').read_text(); W,H=390,844
F='/usr/share/fonts/opentype/inter/InterDisplay-Regular.otf'; B='/usr/share/fonts/opentype/inter/InterDisplay-SemiBold.otf'
if not Path(F).exists(): F='/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf'; B='/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf'
@functools.lru_cache(None)
def font(n,b=False):return ImageFont.truetype(B if b else F,int(n))
def text(im,x,y,t,n=16,c='#17171c',b=False,a=None):ImageDraw.Draw(im).text((x,y),t,font=font(n,b),fill=c,anchor=a)
def rr(im,box,r,c,o=None):ImageDraw.Draw(im).rounded_rectangle(tuple(map(int,box)),r,fill=c,outline=o,width=1)
def line(im,pts,c,w=1):ImageDraw.Draw(im).line(pts,fill=c,width=w,joint='curve')
def rgb(c):return np.array(Image.new('RGB',(1,1),c).getpixel((0,0)))
PAL=[('#22294b','#b371aa','#f7cda9'),('#1c4339','#7ccfb0','#d8eb9f'),('#3f275a','#b187d3','#f6b5c6'),('#163855','#66b7d7','#bde5f3'),('#703829','#d68b53','#ffe1ab'),('#242c49','#7e8dbe','#f2d4ce'),('#292431','#6e78a4','#d3c8fa'),('#263c47','#8aafa8','#f8cd9a'),('#3b284a','#db84a8','#f8c7a3'),('#142e37','#41a0a8','#c1e5bf')]
SONGS=['After the rain','Soft signals','Blue hour','Coastal lines','Late bloom','Slow orbit','Northern light','Quiet current','A little closer','Open water']; ART=['Mira Vale','Sora Field','Oriel','Cove Theory','June Arc','Mira Vale','Oriel','Sora Field','June Arc','Cove Theory']
@functools.lru_cache(180)
def art(i,size=240,p=0):
    a,b,c=map(rgb,PAL[i%10]); x,y=np.meshgrid(np.linspace(-1,1,size),np.linspace(-1,1,size)); t=p/30*math.tau; X=x+.12*np.sin(t); Y=y+.07*np.cos(t); r=np.hypot(X,Y); an=np.arctan2(Y,X)
    q=.5+.5*(np.sin(6*r+2.5*an+.8*np.sin(3*an)+.35*np.sin(t)) if i%3==0 else np.cos(5*Y+3*np.sin(2*X)+.4*np.cos(t)) if i%3==1 else np.sin(7*r+2*np.sin(an*3)+.4*np.sin(t)));q=q**1.6; z=np.clip((1-r)*.7+.16*np.sin(an+1),0,1); arr=a*(1-q[:,:,None])+b*q[:,:,None]; arr=arr*(1-z[:,:,None])+c*z[:,:,None]; arr*=np.clip(1-.16*r,.68,1)[:,:,None]; im=Image.fromarray(np.uint8(np.clip(arr,0,255)))
    if size>=120:text(im,size*.07,size*.86,SONGS[i%10].upper(),max(8,int(size*.043)),'#ffffff',True);text(im,size*.07,size*.93,ART[i%10],max(8,int(size*.031)),'#ffffff')
    return im
@functools.lru_cache(None)
def glyph(name,s,c):
    m={'Category':'TabExplore','Library':'TabLibrary','Search':'TabSearch','Radio':'TabRadio'}
    if name in m:
        block=REF.split('val '+m[name]+':')[1].split('\n    val ')[0]; d=' '.join(re.findall(r'"(M[^"\n]+)"',block)); v=24 if name=='Radio' else 512; svg=f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {v} {v}"><path fill="{c}" d="{d}"/></svg>'
    elif name=='Home':svg=f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24"><path fill="{c}" stroke="{c}" stroke-width="1.7" stroke-linejoin="round" d="M12 4.05L19.75 11.35V19.65H14.95V15.6H9.05V19.65H4.25V11.35Z"/></svg>'
    else:
        p=ROOT/'design/icons'/f'{name}.svg'; assert p.exists(),name;svg=p.read_text().replace('currentColor',c)
    return Image.open(io.BytesIO(cairosvg.svg2png(bytestring=svg.encode(),output_width=s,output_height=s))).convert('RGBA')
def ic(im,n,x,y,s=24,c='#17171c'):
    g=glyph(n,int(s),c); im.paste(g,(int(x),int(y)),g)
def clip(im,img,x,y,w,h,r=12):
    x,y,w,h=map(int,(x,y,w,h));m=Image.new('L',(w,h));ImageDraw.Draw(m).rounded_rectangle((0,0,w-1,h-1),r,fill=255);im.paste(ImageOps.fit(img,(w,h),Image.Resampling.LANCZOS),(x,y),m)
def theme(d):return ('#050506','#f5f5f8','#aaaab2','#1c1c1e','#ae9dff') if d else ('#ffffff','#18181c','#656570','#f2f2f7','#604dcc')
def glass(im,x,y,w,h,d,r=28,opacity=.66):
    x,y,w,h=map(int,(x,y,w,h));reg=im.crop((x,y,x+w,y+h)).filter(ImageFilter.GaussianBlur(9));reg=Image.blend(reg,Image.new('RGB',(w,h),'#23232b' if d else '#ffffff'),opacity);clip(im,reg,x,y,w,h,r);rr(im,(x,y,x+w-1,y+h-1),r,None,'#454550' if d else '#e0e0e9')
TABS=['Home','Explore','Podcast','Library','Search']; TABIC={'Home':'Home','Explore':'Category','Podcast':'Radio','Library':'Library','Search':'Search','Radio':'Radio','Downloads':'DownloadDone'}
def chrome(im,d,active='Home',compact=0,tabs=TABS,opacity=.66,sel=None):
    bg,ink,mut,panel,acc=theme(d)
    if 0 < compact < .999:
        smooth=lambda z:max(0,min(1,z))**2*(3-2*max(0,min(1,z)))
        a=smooth(compact/.72); down=smooth((compact-.72)/.28); w=366; mh=56-8*a; rh=58-10*a; gap=8; circle=rh; nw=w+(circle-w)*a; mw=w+((w-2*(circle+gap))-w)*a; mx=12+(circle+gap)*a; rowy=(mh+gap)*(1-down); my=822-(rowy+rh)+(rh-mh)*.5*down; ny=822-rh
        glass(im,mx,my,mw,mh,d,int(mh/2),opacity);clip(im,art(0,100),mx+7,my+7,mh-14,mh-14,8);text(im,mx+mh+4,my+7,SONGS[0],13,ink,True);text(im,mx+mh+4,my+25,ART[0],10,mut);ic(im,'Pause',mx+mw-38,my+12,22,ink)
        glass(im,12,ny,nw,rh,d,int(rh/2),opacity); nav=Image.new('RGB',(int(nw),int(rh)),panel);
        if a<.58:
            cw=nw/len(tabs)
            for i,n in enumerate(tabs):
                cx=(i+.5)*cw;ic(nav,TABIC[n],cx-10,5,20,ink if n==active else mut)
                if cw>45:text(nav,cx,30,n,9,ink if n==active else mut,n==active,'ma')
        else:ic(nav,TABIC[active],(nw-24)/2,(rh-24)/2,24,ink)
        clip(im,nav,12,ny,nw,rh,int(rh/2));
        if a>.18:glass(im,378-circle,ny,circle,rh,d,int(rh/2),opacity);ic(im,'Search',378-circle/2-12,ny+(rh-24)/2,24,ink)
    elif compact>=.999:
        for x,n in [(12,active),(330,'Search')]:glass(im,x,764,48,48,d,24,opacity);ic(im,TABIC[n],x+12,776,24,ink)
        glass(im,68,764,254,48,d,24,opacity);clip(im,art(0,100),74,770,36,36,8);text(im,119,770,SONGS[0],13,ink,True);text(im,119,787,ART[0],10,mut);ic(im,'Pause',283,775,24,ink)
    else:
        # Expanded geometry 56dp player, 8dp gap, 58dp navigation.
        glass(im,12,700,366,56,d,28,opacity);clip(im,art(0,100),19,707,42,42,9);text(im,70,709,SONGS[0],14,ink,True);text(im,70,728,ART[0],11,mut);ic(im,'Pause',302,715,25,ink);ic(im,'Forward',342,715,25,ink)
        glass(im,12,764,366,58,d,29,opacity);cw=366/len(tabs);pos=tabs.index(active) if active in tabs else 0;pos=pos if sel is None else sel;x=12+pos*cw;rr(im,(x+3,768,x+cw-3,818),24,'#373741' if d else '#e5e4ed')
        for i,n in enumerate(tabs):cx=12+(i+.5)*cw;ic(im,TABIC[n],cx-12,771,24,ink if n==active else mut);text(im,cx,799,n,10,ink if n==active else mut,n==active,'ma')
    rr(im,(144,834,246,837),2,'#a0a0a5' if d else '#bcbcc4')
def header(im,title,d,actions=(),back=False,home=False):
    bg,ink,mut,panel,acc=theme(d);text(im,20,11,'9:41',13,ink,True);text(im,370,11,'▰ ▰',12,ink,True,'ra');rr(im,(189,8,201,20),6,'#101016');x=16
    if back:ic(im,'ArrowBack',16,49,22,ink);x=48
    if home:text(im,20,44,'Wednesday 16 December',12,mut);text(im,20,62,title,28,ink,True)
    else:text(im,x,45,title,30,ink,True)
    for j,n in enumerate(reversed(actions)):
        x=332-j*50
        if n=='Profile':clip(im,art(6,64),x,42,42,42,21)
        else:glass(im,x,42,42,42,d,21,.85);ic(im,n,x+10,52,22,ink)
def sec(im,y,t,d,more=True):
    _,ink,mut,panel,acc=theme(d);text(im,16,y,t,22,ink,True)
    if more:text(im,374,y+5,'Show all',13,acc,True,'ra')
    return y+37
def row(im,y,i,d,t=None,sub=None,p=None,w=48,action='More'):
    _,ink,mut,panel,acc=theme(d);clip(im,art(i,150),16,y,w,48,8);text(im,28+w,y+4,t or SONGS[i%10],15,ink,True);text(im,28+w,y+25,sub or ART[i%10],12,mut);ic(im,action,350,y+12,22,mut)
    if p is not None:rr(im,(28+w,y+44,28+w+122,y+47),2,panel);rr(im,(28+w,y+44,28+w+122*p,y+47),2,acc)
    return y+64
def cards(im,y,ids,d,kind='album',start=16,w=150):
    _,ink,mut,panel,acc=theme(d)
    for j,i in enumerate(ids):x=start+j*(w+12);clip(im,art(i,210),x,y,w,w,12);text(im,x,y+w+10,ART[i] if kind=='artist' else SONGS[i],15,ink,True);text(im,x,y+w+30,'Artist' if kind=='artist' else 'Playlist' if kind=='playlist' else ART[i],12,mut)
    return y+w+61
MOOD=['Feel Good','Energy','Relax','Feeling Blue','Focus','Romance']; MC=['#e9ac40','#59b747','#59ade6','#3043ac','#f28400','#e54f91']; DESC=['A little lift for your day','Find your momentum','Take a breath','For quieter moments','Find your flow','A softer kind of sound']
def symbol(im,x,y,s,k,t=0):
    s*=1+.045*math.sin(t*math.tau); c=['#ffe8a0','#e2f6a2','#b4e9ff','#6cc4ff','#ffd6a4','#ffb8dc'][k];dr=ImageDraw.Draw(im);width=max(2,int(s*.018));p=lambda a,b:(x+(a-.5)*s,y+(b-.5)*s)
    if k==1:dr.line([p(*v) for v in [(.486,.123),(.886,.123),(.532,.509),(.877,.509),(.114,.895),(.409,.614),(.105,.614),(.486,.123)]],fill=c,width=width,joint='curve')
    elif k==2:
        for cy,ww,hh in [(.17,.44,.18),(.38,.68,.28),(.66,.84,.36)]:dr.ellipse((*p(.5-ww/2,cy-hh/2),*p(.5+ww/2,cy+hh/2)),outline=c,width=width)
    elif k==3:dr.line([p(.5+.38*(1-.72*j/320)*math.cos(math.pi+j/320*11*math.pi),.10+.78*j/320+.075*(1-.55*j/320)*math.sin(math.pi+j/320*11*math.pi)) for j in range(321)],fill=c,width=width)
    elif k==4:
        for j in range(1,5):r=.11*j;dr.ellipse((*p(.5-r,.5-r),*p(.5+r,.5+r)),outline=c,width=width)
    elif k==5:dr.line([(x+s*.025*16*math.sin(v)**3,y-s*.025*(13*math.cos(v)-5*math.cos(2*v)-2*math.cos(3*v)-math.cos(4*v))) for v in np.linspace(0,math.tau,100)],fill=c,width=width)
    else:dr.line([p(*v) for v in [(.5,.06),(.57,.43),(.94,.5),(.57,.57),(.5,.94),(.43,.57),(.06,.5),(.43,.43),(.5,.06)]],fill=c,width=width,joint='curve')
def moods(im,y,d,t=0,scroll=0,portrait=True,first=1):
    w=234 if portrait else 150;h=int(w/.75) if portrait else w
    for j in range(4):
        k=(first+j)%6;x=16+j*(w+14)-int(scroll);rr(im,(x,y,x+w,y+h),12,MC[k]);symbol(im,x+w/2,y+h*.38,w*.76,k,t if portrait else 0)
        if portrait:text(im,x+16,y+h-91,'Mood for You',12,'#ffffff');text(im,x+16,y+h-70,MOOD[k],22,'#ffffff',True);text(im,x+16,y+h-38,DESC[k],12,'#ffffff');ic(im,'Library',x+w-33,y+12,21,'#ffffff')
        else:text(im,x+12,y+h-25,MOOD[k],16,'#ffffff',True)
    return y+h+26
def top_picks(im,y,d,t=0):
    w,h=234,312
    for j,(i,label,title,subtitle) in enumerate([(0,'NEW RELEASE','After the rain','Mira Vale'),(2,'PICKED FOR YOU','Blue hour','Oriel'),(5,'ARTIST STATION','Mira Vale Radio','Made for your taste')]):
        x=16+j*(w+12);a=ImageOps.fit(art(i,280,int(t*30)%30 if j==0 else 0),(w,h));mask=Image.new('L',(w,h));mask.putdata([int(240*max(0,(yy/h-.35)/.65)**1.1) for yy in range(h) for _ in range(w)]);a.paste('#12111a',(0,0,w,h),mask);text(a,15,h-80,label,11,'#eeeeff',True);text(a,15,h-57,title,22,'#ffffff',True);text(a,15,h-26,subtitle,13,'#eeeeee');clip(im,a,x,y,w,h,12)
    return y+h+26

def search(im,y,d,q):
    _,ink,mut,panel,acc=theme(d);rr(im,(16,y,374,y+46),23,panel);ic(im,'Search',28,y+12,22,mut);text(im,58,y+12,q,16,ink);return y+58

def spatial_chrome(im,mask,ink):
    # Offline equivalent of the GPU blend, applied to the same composed local pixels.
    bounds=mask.getbbox()
    if bounds is None:return
    a=np.asarray(mask.crop(bounds),dtype=np.float32)[...,None]/255
    d=np.asarray(im.crop(bounds),dtype=np.float32)/255
    g=ink/255; floor=np.minimum(d+a*g*.26,1.)
    out=floor*(1-a*.85)+np.minimum(floor/(1-g),1.)*a*.85
    im.paste(Image.fromarray(np.uint8(np.rint(out*255))),bounds[:2])
def transport_shape(im,x,y,s,q):
    d=ImageDraw.Draw(im); point=lambda a,b,c,e:(x+s*(a+(c-a)*q),y+s*(b+(e-b)*q))
    if q==0:
        d.polygon([(x+s*a,y+s*b) for a,b in [(.28,.12),(.53,.27),(.86,.50),(.53,.73),(.28,.88)]],fill='#ffffff')
    else:
        d.polygon([point(.28,.12,.27,.14),point(.53,.27,.44,.14),point(.53,.73,.44,.86),point(.28,.88,.27,.86)],fill='#ffffff')
        d.polygon([point(.53,.27,.57,.14),point(.86,.50,.74,.14),point(.86,.50,.74,.86),point(.53,.73,.57,.86)],fill='#ffffff')
def player_background(cover,ai,t):
    # Original editorial mesh, composed before UI masks. Not a running APK capture.
    base=ImageOps.fit(cover,(W,H)).filter(ImageFilter.GaussianBlur(45))
    x,y=np.meshgrid(np.linspace(0,1,W,dtype=np.float32),np.linspace(0,1,H,dtype=np.float32))
    colors=np.array(([[50,27,28],[100,30,12],[88,64,20]] if ai==4 else [[15,24,62],[27,65,82],[48,24,77]]),dtype=np.float32)
    centers=[.08+.11*math.sin(t*math.tau),.50+.10*math.sin(t*math.tau+.8),.93+.07*math.sin(t*math.tau+2)]
    weights=np.stack([np.exp(-((x-c)**2/.065+(y-(.72+.06*math.sin(t*math.tau+j)))**2/.40)) for j,c in enumerate(centers)],axis=-1)
    mesh=(weights@colors)/(weights.sum(axis=-1,keepdims=True)+1e-6)
    blend=np.asarray(base,dtype=np.float32)*.14+mesh*.80
    return Image.fromarray(np.uint8(np.clip(blend,0,255)))
def page(k,d=False,t=0,scroll=0,compact=0,tabs=TABS,chrome_on=True,menu=0,opacity=.66,transportGlyph=True):
    bg,ink,mut,panel,acc=theme(d);im=Image.new('RGB',(W,H),bg)
    if k in ('player','queue','lyrics','sing'):
        ai=4 if k=='queue' else 0; cover=art(ai,390,int(t*30)%30);im=player_background(cover,ai,t);ink='#ffffff';mut='#b9b9c9';text(im,20,12,'9:41',13,ink,True);rr(im,(176,40,214,45),3,'#a6a6b1');ic(im,'ChevronDown',24,49,26,ink);ic(im,'More',338,49,28,ink)
        if k=='player':clip(im,cover,30,98,330,330,18);text(im,30,460,SONGS[0],27,ink,True);text(im,30,496,ART[0],18,mut);ic(im,'Heart',330,467,27,ink)
        elif k=='queue':
            clip(im,cover,24,92,58,58,10);text(im,94,97,SONGS[ai],20,ink,True);text(im,94,123,ART[ai],14,mut);text(im,30,172,'Up next',26,ink,True);text(im,360,177,'DJ mode',13,mut,True,'ra')
            for j in range(4):i=j+1;clip(im,art(i,100),30,218+j*61,48,48,8);text(im,91,221+j*61,SONGS[i],15,ink,True);text(im,91,242+j*61,ART[i],12,mut);ic(im,'DragHandle',331,230+j*61,24,mut)
        else:
            clip(im,cover,24,91,54,54,9);text(im,89,97,SONGS[0],18,ink,True);text(im,89,120,ART[0],13,mut)
            for j,s in enumerate(['The city falls away','Under a violet sky','We follow every echo','Until the morning light']):text(im,30,196+j*69,s,26,ink if j==int(t*4)%4 else '#9695a5',True)
            ic(im,'Mic',331,475,28,ink);text(im,30,478,'Lyrics',14,mut)
        if k=='player':
            lyric='Under a violet sky'; text(im,30,522,lyric,16,'#8492a8'); text(im,30,522,'Under a',16,'#e4e9f3');ic(im,'ChevronRight',36+int(font(16).getlength(lyric)),525,14,mut)
        sliders=Image.new('L',(W,H)); glyphs=Image.new('L',(W,H))
        rr(sliders,(30,548,360,554),3,153);rr(sliders,(30,548,30+330*(.32+.25*t),554),3,255)
        text(glyphs,30,563,'1:24',12,255);text(glyphs,360,563,'−2:12',12,255,a='ra')
        for n,x,s in [('Backward',87,48),('Pause' if t<.7 else 'Play',157,74),('Forward',259,48)]:
            if x==157:
                if transportGlyph:transport_shape(im,x,604,s,1. if t<.7 else 0.)
            else:ic(im,n,x,604+(74-s)//2,s,ink)
        ic(glyphs,'VolumeDown',30,708,20,'#ffffff');ic(glyphs,'VolumeUp',340,708,20,'#ffffff')
        rr(sliders,(60,715,330,721),3,153);rr(sliders,(60,715,238,721),3,255)
        for j,n in enumerate(['Lyrics','Cast','Queue']):
            x=78+j*104;ic(glyphs,n,x,753,25,'#ffffff')
            if (k=='lyrics' and n=='Lyrics') or (k=='queue' and n=='Queue'):rr(glyphs,(x+6,784,x+20,786),1,255)
        spatial_chrome(im,sliders,176);spatial_chrome(im,glyphs,170)
        if k=='sing':glass(im,16,480,358,343,True,28,.92);text(im,38,504,'Sing',24,ink,True);ic(im,'Mic',310,503,27,ink);text(im,38,549,'Lead voice',17,ink);text(im,348,549,'30%',16,mut,a='ra');rr(im,(38,584,348,590),4,'#5c5b70');rr(im,(38,584,131,590),4,'#ffffff');text(im,38,630,'Key',17,ink);text(im,348,630,'Original',16,mut,a='ra');text(im,38,683,'Model download may be required',13,mut)
        return im
    c=Image.new('RGB',(W,1320),bg);y=12;active='Home'
    if k in ('home','toppicks','moods'):
        header(im,'Home',d,['Customize','Profile'])
        if k!='moods':y=sec(c,y,'Top Picks for You',d);y=top_picks(c,y,d,t)
        y=sec(c,y,'Find Your Mood',d);y=moods(c,y,d,scroll=scroll if k=='moods' else 0,portrait=False,first=1);scroll=0 if k=='moods' else scroll;y=sec(c,y,'Quick picks',d);[row(c,y+j*64,j,d) for j in range(5)]
    elif k=='explore':
        active='Explore';header(im,'Explore',d,['Profile']);y=sec(c,y,'Moods & genres',d,False)
        for j,m in enumerate([1,2,4,3,5,0,2,1]):x=16+j%2*185;yy=y+j//2*113;rr(c,(x,yy,x+173,yy+101),18,MC[m]);symbol(c,x+132,yy+52,66,m);text(c,x+13,yy+13,MOOD[m],17,'#ffffff',True)
        y=sec(c,y+460,'New releases',d);cards(c,y,[3,4,5],d)
    elif k=='search':
        active='Search';header(im,'Search',d,['Profile']);y=search(c,y,d,'Mira Vale')
        for j,n in enumerate(['All','Songs','Albums','Artists']):rr(c,(16+j*87,y,98+j*87,y+32),16,acc if j==0 else panel);text(c,57+j*87,y+8,n,13,'#ffffff' if j==0 else ink,True,'ma')
        y=sec(c,y+48,'Top result',d,False);y=row(c,y,0,d,'Mira Vale','Artist',action='Play');y=sec(c,y+6,'Songs',d,False);[row(c,y+j*64,i,d) for j,i in enumerate([0,5,2,7,8])]
    elif k=='library':
        active='Library';header(im,'Library',d,['Search','History','Profile']);y=8
        for n,label in [('DownloadDone','Downloads'),('Phone','Local music')]:ic(c,n,16,y+14,24,ink);text(c,56,y+15,label,17,ink);ic(c,'ChevronRight',348,y+17,20,mut);line(c,[(56,y+54),(374,y+54)],panel);y+=54
        y=sec(c,y+22,'Playlists',d);rr(c,(16,y,166,y+150),12,'#8d4c9c');ic(c,'Heart',64,y+48,54,'#ffffff');text(c,16,y+160,'Liked songs',15,ink,True);text(c,16,y+180,'24 songs',12,mut);cards(c,y,[1,2],d,'playlist',178);y=sec(c,y+211,'Artists',d);y=cards(c,y,[3,4,5],d,'artist');y=sec(c,y,'Subscriptions',d);cards(c,y,[6,7],d,'artist')
    elif k in ('playlists','downloads','artists','albums'):
        active='Library';header(im,'',d,['Add','More'] if k=='playlists' else ['More'] if k!='downloads' else [],True)
        text(c,16,y,k.title(),30,ink,True);y=search(c,y+44,d,'Search '+k)
        if k=='downloads':y=sec(c,y,'Downloaded songs',d,False);[row(c,y+j*64,(j+2)%10,d,action='DownloadDone') for j in range(9)]
        else:
            text(c,16,y,'12 '+k,14,mut);text(c,345,y,'Recently added',13,mut,a='ra');ic(c,'Sort',350,y-3,22,mut);y+=32
            for r in range(3):y=cards(c,y,[r*2+1,r*2+2],d,'artist' if k=='artists' else 'playlist' if k=='playlists' else 'album',16,173)+12
    elif k in ('album','playlist','artist'):
        active='Library'
        if k=='artist':
            im.paste(ImageOps.fit(art(6,390,int(t*30)%30),(390,330)),(0,0));mask=Image.new('L',(390,160));mask.putdata([int(255*z/159) for z in range(160) for _ in range(390)]);im.paste(Image.new('RGB',(390,160),bg),(0,170),mask);text(im,195,264,'Oriel',38,ink,True,'ma');ic(im,'ArrowBack',17,47,23,'#ffffff');ic(im,'More',346,47,23,'#ffffff');rr(im,(105,316,285,360),22,acc);ic(im,'Play',125,327,22,'#ffffff');text(im,206,328,'Play',17,'#ffffff',True,'ma');y=sec(im,382,'Top songs',d,False);[row(im,y+j*64,i,d) for j,i in enumerate([2,6,1,3])];
            if chrome_on:chrome(im,d,active,tabs=tabs)
            return im
        header(im,'',d,['More'],True);clip(c,art(1 if k=='playlist' else 0,280,int(t*30)%30),74,y,242,242,16);text(c,195,y+260,'Soft signals' if k=='playlist' else 'After the rain',26,ink,True,'ma');text(c,195,y+294,'Playlist · 12 songs' if k=='playlist' else 'Mira Vale · Album',14,mut,a='ma');rr(c,(104,y+329,286,y+373),22,acc);ic(c,'Play',126,y+340,21,'#ffffff');text(c,208,y+341,'Play',17,'#ffffff',True,'ma');y+=394;[row(c,y+j*64,j,d) for j in range(5)]
    elif k in ('podcasts','show'):
        active='Podcast';header(im,'Podcast' if k=='podcasts' else '',d,['More','Profile'] if k=='podcasts' else ['More'],k=='show')
        if k=='podcasts':
            y=search(c,y,d,'Search shows and episodes')
            for n,l in [('DownloadDone','Downloads'),('Library','Your shows'),('History','Continue listening'),('Bookmark','Episodes for later'),('Radio','New episodes'),('Link','RSS feeds')]:
                ic(c,n,16,y+9,24,ink);text(c,56,y+10,l,16,ink);ic(c,'ChevronRight',348,y+12,20,mut);line(c,[(56,y+44),(374,y+44)],panel);y+=46
            y=sec(c,y+10,'Continue listening',d,False);y=row(c,y,7,d,'The art of quiet','Field Notes · 18 min left',.46,104,'Play');y=sec(c,y+12,'Recommended for you',d);cards(c,y,[7,9],d)
        else:
            clip(c,art(7,220),20,y,132,132,12);text(c,168,y+12,'Field Notes',24,ink,True);text(c,168,y+44,'Studio North',15,acc);text(c,168,y+69,'Podcast',13,mut);rr(c,(20,y+150,152,y+192),22,acc);text(c,86,y+162,'Subscribe',16,'#ffffff',True,'ma');text(c,20,y+207,'Stories about the slower side of life.',15,mut);y=search(c,y+246,d,'Search episodes');y=sec(c,y,'Episodes',d,False)
            for j,n in enumerate(['The art of quiet','A walk without a map','On finding time','A little space']):y=row(c,y,7,d,n,'Field Notes · '+str(28+j*3)+' min',.4 if j==0 else None,104,'Play')
    elif k in ('appearance','tabs','audio'):
        header(im,{'appearance':'Theme & colors','tabs':'Tabs & mini player','audio':'Playback'}[k],d,[],True)
        def setting(n,v='',toggle=None):
            nonlocal y
            rr(c,(16,y,374,y+50),12,panel);text(c,29,y+15,n,15,ink,True)
            if toggle is not None:rr(c,(316,y+13,360,y+38),13,acc if toggle else '#aaaaaf');ImageDraw.Draw(c).ellipse((339 if toggle else 319,y+16,357 if toggle else 337,y+35),fill='#ffffff')
            elif v:text(c,356,y+16,v,13,mut,a='ra')
            y+=58
        if k=='appearance':y=sec(c,y,'Theme and motion',d,False);setting('Theme','Dark' if d else 'Light');setting('Reduce motion',toggle=False);y=sec(c,y+14,'Accent',d,False);setting('Accent from','Song’s cover');setting('Between songs','Fade');y=sec(c,y+12,'Glass',d,False);setting('Liquid Glass',toggle=True);setting('Frosted Glass',toggle=False);setting('Menu blur','24 dp')
        elif k=='tabs':
            y=sec(c,y,'Navigation bar',d,False);setting('Shrink while scrolling',toggle=True);y=sec(c,y+12,'Tabs',d,False)
            for n in tabs:rr(c,(16,y,374,y+48),10,panel);ic(c,TABIC[n],28,y+12,24,ink);text(c,66,y+14,n,16,ink);ic(c,'DragHandle',336,y+13,23,mut);y+=54
            setting('Open BitPrism on','Home');y=sec(c,y+10,'Mini-player',d,False);setting('Mini-player buttons','Play · Next')
        else:y=sec(c,y,'Transitions',d,False);setting('Crossfade',toggle=True);setting('Neural AutoMix','Off');setting('Install two-stem models');setting('Install four-stem models');text(c,20,y+5,'Experimental · model download required',13,mut);y+=50;y=sec(c,y,'Sound',d,False);setting('Equalizer');setting('Speed & pitch')
    else:raise ValueError(k)
    im.paste(c.crop((0,int(scroll),W,int(scroll)+H-105)),(0,105))
    if chrome_on:chrome(im,d,active,compact,tabs,opacity)
    if menu>0:
        ov=im.copy();x,y=122,90;items=[('Add','New playlist'),('Folder','New folder'),('SmartShuffle','Smart playlist'),('Link','Open a link')] if menu<=1 else [('Sync','Synchronize'),('Library','List / grid view'),('Sort','Rearrange playlists'),('Customize','Edit library')];m=min(menu,1);h=48*len(items)+16;glass(ov,x,y,252,h,d,30,.91)
        for j,(n,l) in enumerate(items):ic(ov,n,x+17,y+15+j*48,22,ink);text(ov,x+53,y+16+j*48,l,15,ink)
        sc=.94+.06*m;ww,hh=int(252*sc),int(h*sc);tmp=im.copy();tmp.paste(ov.crop((x,y,x+252,y+h)).resize((ww,hh)),(x+252-ww,y));im=Image.blend(im,tmp,m)
    return im

# The optical effects are illustrative: backdrop blur and veil, not the Haze GPU shader.
@functools.lru_cache(None)
def backdrop(w,h,d,p):
    palettes=[('#f7f5fa','#dedbee','#ffdbc9'),('#f5f8fc','#dbe8f0','#d4e0ff'),('#f8f5f1','#f0ddcc','#e9d4e8'),('#f4f7f5','#dcece2','#cfeae7')]; a,b,c=map(rgb,('#12121c','#282239','#4d3c61') if d else palettes[p%4]); x,y=np.meshgrid(np.linspace(0,1,w),np.linspace(0,1,h));z=.55*x+.45*y; z2=np.exp(-((x-.77)**2+(y-.23)**2)/.14)*.55; arr=(a*(1-z[:,:,None])+b*z[:,:,None]);arr=arr*(1-z2[:,:,None])+c*z2[:,:,None];return Image.fromarray(np.uint8(arr))
def phone(screen,h=650,ang=0):
    w=int(h*W/H);p=Image.new('RGBA',(w+20,h+20));rr(p,(0,0,w+19,h+19),int(w*.11),'#32343d','#9a9ba3');rr(p,(3,3,w+16,h+16),int(w*.105),'#08090b','#5c5d64');clip(p,screen,10,10,w,h,int(w*.085))
    return p.rotate(ang,Image.Resampling.BICUBIC,expand=True) if ang else p
def place(im,p,x,y,shadow=True):
    x=int(x-p.width/2);y=int(y-p.height/2)
    if shadow:
        m=Image.new('L',im.size);m.paste(p.getchannel('A'),(x+7,y+16));m=m.filter(ImageFilter.GaussianBlur(20));im.paste('#171829',(0,0,im.width,im.height),m.point(lambda z:int(z*.24)))
    im.paste(p,(x,y),p)
def note(im,d):text(im,24,im.height-17,'BITPRISM  /  SOURCE ILLUSTRATION',11,'#bab7cc' if d else '#626272',True,'ls')
def spread(ss,head,sub,d=False,p=0,layout='pair',size=(1200,820),t=0):
    w,h=size;im=backdrop(w,h,d,p).copy();ink='#ffffff' if d else '#17171f';mut='#bcb9cf' if d else '#646475';
    if layout=='hero':
        text(im,w/2,28,'BITPRISM FOR ANDROID',14,mut,True,'ma');text(im,w/2,52,head,45 if w>1000 else 32,ink,True,'ma');text(im,w/2,112 if w>1000 else 93,sub,18 if w>1000 else 14,mut,a='ma');hh=int(h*.70)
        for j in [0,2,1]:place(im,phone(ss[j],hh if j==1 else int(hh*.87),[8,0,-8][j]),w*[.24,.50,.76][j],h*(.57 if j==1 else .61)+(math.sin(t*math.tau+j)*8 if t else 0))
    elif layout=='detail':
        text(im,42,42,head,41,ink,True);text(im,42,97,sub,18,mut);place(im,phone(ss[0],int(h*.74),-4),w*.245,h*.575);crop=ss[1];cw=int(w*.53);ch=min(int(h*.65),int(cw*crop.height/crop.width));clip(im,crop,int(w*.435),int(h*.24)+(int(h*.65)-ch)//2,cw,ch,24)
    else:
        text(im,w/2,34,head,41,ink,True,'ma');text(im,w/2,88,sub,18,mut,a='ma');hh=int(h*.76)
        for j,s in enumerate(ss):place(im,phone(s,hh),w*(j+.5)/len(ss),h*.56)
    note(im,d);return im

def frame(s,head,sub,d=False,p=0):
    w,h=640,760;im=backdrop(w,h,d,p).copy();ink='#ffffff' if d else '#17171f';mut='#bcb9cf' if d else '#646475';text(im,w/2,24,head,29,ink,True,'ma');text(im,w/2,64,sub,14,mut,a='ma');place(im,phone(s,int(h*.82)),w/2,h*.55,False);note(im,d);return im

def ease(v):
    v=max(0,min(1,v));lo,hi=0.,1.
    for _ in range(14):
        t=(lo+hi)/2;x=3*(1-t)**2*t*.4+3*(1-t)*t*t*.2+t**3
        if x<v:lo=t
        else:hi=t
    t=(lo+hi)/2;return 3*(1-t)*t*t+t**3

def travel(t,dur=.32,reverse=None,total=4):
    rev=dur if reverse is None else reverse;s=t*total
    if s<.75:return 0
    if s<.75+dur:return ease((s-.75)/dur)
    if s<2.65:return 1
    if s<2.65+rev:return 1-ease((s-2.65)/rev)
    return 0

def ping(t):return (1-math.cos(math.tau*t))/2

def push(a,b,d,t,active1='Home',active2='Explore'):
    q=travel(t);im=Image.new('RGB',(W,H),theme(d)[0]);im.paste(page(a,d,chrome_on=False),(-round(W*q),0));im.paste(page(b,d,chrome_on=False),(W-round(W*q),0));chrome(im,d,active1 if q<.5 else active2,sel=TABS.index(active1)*(1-q)+TABS.index(active2)*q);return im

def flight(t):
    # Editorial cover-flight geometry, not a reproduction or assertion of the actual minimization behavior.
    q=travel(t,.42);im=page('home',True);im.paste(page('player',True),(0,round(H*(1-q))));return im

def transport(t):
    q=travel(t,.18);im=page('player',True,transportGlyph=False);dr=ImageDraw.Draw(im);s=74;x=157;y=604
    transport_shape(im,x,y,s,q);return im

def audio(t=0,static=False):
    w,h=(1200,680) if static else (760,490);im=backdrop(w,h,True,0).copy();ink='#ffffff';mut='#bcb9cf';text(im,w/2,34,'Where one song becomes another',39 if static else 26,ink,True,'ma');text(im,w/2,87 if static else 72,'Experimental AutoMix · illustrative signal flow, not actual separation',16 if static else 12,mut,a='ma');x0=int(w*.08);x1=int(w*.92);d=ImageDraw.Draw(im)
    for j,n in enumerate(['Outgoing mix','Incoming mix']):
        y=int(h*(.36+.30*j));text(im,x0,y-int(h*.135),n,18 if static else 13,mut,True)
        for i in range(170):f=i/169;env=(1-f if j==0 else f);amp=(.12+.88*env)*(.35+.65*abs(math.sin(f*43+1+j)))*(.6+.4*abs(math.cos(f*75+j)));xx=x0+f*(x1-x0);v=amp*h*.10;d.line((xx,y-v,xx,y+v),fill=['#d9afff','#82d9ec'][j],width=2)
        line(im,[(x0,y+int(h*.11)),(x1,y+int(h*.11))],'#51516c')
    at=x0+(x1-x0)*(.5 if static else ping(t));line(im,[(at,h*.23),(at,h*.80)],'#ffffff',2);note(im,True);return im

def audio_static():
    im=backdrop(1200,820,True,0).copy();text(im,48,42,'Where one song becomes another.',39,'#ffffff',True);text(im,48,94,'Playback settings and an illustrative experimental transition.',18,'#bcb9cf');place(im,phone(page('audio',True),610,-3),255,465);diagram=audio(.5);clip(im,diagram,500,220,655,422,24);note(im,True);return im

def tab_reorder(t):
    q=travel(t,.32); original=page('tabs'); end=page('tabs',tabs=['Home','Library','Podcast','Explore','Search']); im=original.copy(); y=261; # measured rendered row origin (content offset + section heights)
    # Reorder actual row crops; place each continuously between slots.
    y=261; h=54; bg=theme(False)[0]; dr=ImageDraw.Draw(im);dr.rectangle((16,y,374,y+5*h),fill=bg)
    destination=[0,3,2,1,4]
    for j in [0,2,4,1,3]:
        crop=original.crop((16,y+j*h,375,y+j*h+48));im.paste(crop,(16,round(y+(j+(destination[j]-j)*q)*h)))
    if q>.5:im.paste(end.crop((0,700,W,H)),(0,700))
    return im

ASSETS=[]
# Optional partial refresh, default is a full reproducible render.
ONLY=set(os.environ.get('BITPRISM_RENDER_ONLY','').split(','))- {''}
def keep(i):return bool(ONLY) and i not in ONLY
def static(i,path,im,description,keys):
    dest=OUT/path;dest.parent.mkdir(parents=True,exist_ok=True);
    if not keep(i) or not dest.exists():im.save(dest,optimize=True)
    ASSETS.append((i,path,'static',description,keys));print(i,dest.stat().st_size,flush=True)
def loop(i,path,render,description,keys,sec=4,fps=15):
    dest=OUT/path;dest.parent.mkdir(parents=True,exist_ok=True);
    if keep(i) and dest.exists():ASSETS.append((i,path,'loop',description,keys));print(i,'retained',flush=True);return
    n=round(sec*fps);frames=[]
    for j in range(n):frames.append(render(j/n).convert('RGB').quantize(colors=128,method=Image.Quantize.MEDIANCUT,dither=Image.Dither.NONE))
    durations=[round((j+1)*100/fps)*10-round(j*100/fps)*10 for j in range(n)];frames[0].save(dest,save_all=True,append_images=frames[1:],duration=durations,loop=0,optimize=True,disposal=1);ASSETS.append((i,path,'loop',description,keys));print(i,dest.stat().st_size,flush=True)
def st(i,path,head,sub,keys,d=False,p=0,layout='pair',screens=None):
    screens=screens if screens is not None else [page(k,d) for k in keys.split(',')];static(i,path,spread(screens,head,sub,d,p,layout),head+' — '+sub,keys)
def lp(i,path,head,sub,render,keys,d=False,p=0,sec=4,fps=15):loop(i,path,lambda t:frame(render(t),head,sub,d,p),head+' — '+sub,keys,sec,fps)

def main():
    st('S01','hero/hero-static-01.png','Music. In a whole new light.','Your music, through a different lens.','home,player,library',False,0,'hero',[page('home'),page('player',True),page('library')]);st('S02','hero/hero-static-02.png','Every detail, considered.','Artwork, discovery and a collection of your own.','explore,lyrics,library',False,1,screens=[page('explore'),page('lyrics',True),page('library')]);
    loop('A01','hero/hero-loop-01.gif',lambda t:spread([page('home',t=t),page('player',True,t),page('library')],'Made for listening.','A moving editorial composition.',False,0,'hero',(760,620),t),'Floating three-phone composition','home,player,library',3,12)
    st('S03','glass/liquid-glass-static-01.png','A lighter touch.','Floating navigation and mini-player.','home,glass',False,1,'detail',[page('home'),page('home').crop((0,570,W,H))]);st('S04','glass/liquid-glass-static-02.png','Context, in reach.','Anchored actions above the collection.','playlists,menu',False,0,'detail',[page('playlists',menu=1),page('playlists',menu=2).crop((100,80,W,325))]);
    lp('A02','glass/liquid-glass-loop-01.gif','Glass over content','Illustrated backdrop sampling',lambda t:page('home',t=t,scroll=155*ping(t)),'home,glass',p=1,fps=12)
    lp('A03','glass/liquid-glass-loop-02.gif','Actions, right there','180 ms enter · 120 ms exit (source)',lambda t:page('playlists',menu=travel(t,.18,.12)),'playlists,menu',fps=25)
    lp('A04','glass/liquid-glass-loop-03.gif','Change the material','Illustrative veil and blur variation',lambda t:page('explore',opacity=.44+.46*ping(t)),'explore,glass',p=2,fps=12)
    st('S05','navigation/navigation-static-01.png','A place for everything.','Home, Explore and Library — customizable tabs.','home,explore,library');st('S06','navigation/navigation-static-02.png','Make navigation yours.','Reorder tabs and fold the chrome.','tabs,home,chrome',False,1,screens=[page('tabs',tabs=['Home','Library','Podcast','Explore','Search']),page('home',compact=1,tabs=['Home','Library','Podcast','Explore','Search'])]);
    lp('A05','navigation/navigation-loop-01.gif','A continuous journey','320 ms synchronized page push (source)',lambda t:push('home','explore',False,t),'home,explore,navigation',p=1,fps=25)
    lp('A06','navigation/navigation-loop-02.gif','Room for the music','Illustrated expanded and compact chrome',lambda t:page('explore',compact=travel(t,.56),scroll=90*travel(t,.56)),'explore,chrome',p=2,fps=20)
    st('S07','player/now-playing-static-01.png','Lose yourself in the music.','An artwork-led Now Playing surface.','player',True,0,'detail',[page('player',True),page('player',True).crop((10,500,380,805))]);st('S08','player/now-playing-static-02.png','What plays next.','Transport and queue in the same listening space.','player,queue',True);st('S09','player/now-playing-static-03.png','Every word, in view.','Synchronized lyrics with original sample lines.','lyrics',True,0,'detail',[page('lyrics',True),page('lyrics',True).crop((14,170,376,460))]);
    lp('A07','player/now-playing-loop-01.gif','From browse to player','420 ms editorial study · visible destination',flight,'home,player,coverflight',True,fps=25)
    lp('A08','player/now-playing-loop-02.gif','Play / pause','180 ms source transport morph',transport,'player,transport',True,fps=25)
    st('S10','artwork/animated-artwork-static-01.png','Artists, up close.','Immersive artist art with a fading edge.','artist',True,0,'detail',[page('artist',True),page('artist',True).crop((0,0,W,365))]);st('S11','artwork/animated-artwork-static-02.png','An album with atmosphere.','Centered artwork and an immersive player.','album,player',True);
    lp('A09','artwork/animated-artwork-loop-01.gif','Artist artwork in motion','Original illustrative art · availability varies',lambda t:page('artist',True,t),'artist,canvas',True,sec=3,fps=12)
    lp('A10','artwork/animated-artwork-loop-02.gif','Album art in motion','Illustrative Canvas preview · availability varies',lambda t:page('album',True,t),'album,canvas',True,sec=3,fps=12)
    st('S12','discovery/discovery-static-01.png','Find your next favorite.','Songs, releases and artist stations.','toppicks',False,2,'detail',[page('toppicks'),page('toppicks').crop((10,140,380,500))]);st('S13','discovery/discovery-static-02.png','A mood for every moment.','Square mood cards and quick picks.','moods,home',False,3);
    lp('A11','discovery/discovery-loop-01.gif','Top Picks for You','One active artwork clip · illustrative motion',lambda t:page('toppicks',t=t),'toppicks',p=3,sec=3)
    lp('A12','discovery/discovery-loop-02.gif','Find Your Mood','Browse the mood carousel',lambda t:page('moods',scroll=166*ping(t)),'moods',p=2)
    st('S14','explore/explore-and-search-static-01.png','Explore new sounds.','Category cards with source geometry.','explore',False,1,'detail',[page('explore'),page('explore').crop((10,145,380,535))]);st('S15','explore/explore-and-search-static-02.png','Find what you came for.','Search by songs, albums and artists.','search',False,1,'detail',[page('search'),page('search').crop((10,110,380,530))]);
    lp('A13','explore/explore-and-search-loop-01.gif','Explore to Search','Page motion, illustrated',lambda t:push('explore','search',False,t,'Explore','Search'),'explore,search,navigation',p=1,fps=25)
    st('S16','library/library-static-01.png','Your collection. Your way.','Quick access and collection shelves.','library',False,3,'detail',[page('library'),page('library').crop((0,105,390,525))]);st('S17','library/library-static-02.png','Keep the good ones.','Playlist browsing and collection details.','playlists,playlist');st('S18','library/library-static-03.png','All the music you keep.','Offline songs, artists and albums.','downloads,artists,albums',False,1);
    lp('A14','library/library-loop-01.gif','A collection, opened','Browse from Library into a playlist',lambda t:push('library','playlist',False,t,'Library','Library'),'library,playlist,navigation',p=3,fps=25)
    st('S19','podcast/podcasts-static-01.png','Beyond music.','Dedicated episode collections and RSS.','podcasts',False,2,'detail',[page('podcasts'),page('podcasts').crop((0,105,390,600))]);st('S20','podcast/podcasts-static-02.png','Stories worth keeping.','Show details and episode browsing.','podcasts,show',False,3);
    lp('A15','podcast/podcasts-loop-01.gif','Continue listening','From a podcast shelf to its episodes',lambda t:push('podcasts','show',False,t,'Podcast','Podcast'),'podcasts,show,navigation',p=2,fps=25)
    static('S21','audio/automix-static-01.png',audio_static(),'Experimental AutoMix illustrative transition, not actual separation','audio,neural');loop('A16','audio/automix-loop-01.gif',audio,'Experimental AutoMix signal-flow illustration','audio,neural')
    st('S22','audio/sing-and-lyrics-static-01.png','Make the song yours.','Lyrics and experimental Sing controls.','lyrics,sing',True);lp('A17','audio/sing-and-lyrics-loop-01.gif','Follow the words','Original lyric sample · illustrative timing',lambda t:page('lyrics',True,ping(t)),'lyrics,sing',True)
    st('S23','appearance/appearance-static-01.png','A bright perspective.','Light appearance and artwork-led color.','home,explore',False,1);st('S24','appearance/appearance-static-02.png','The night is yours.','Dark appearance, same music.','home,library',True);st('S25','appearance/appearance-static-03.png','Unmistakably yours.','Themes, glass and navigation settings.','appearance,tabs');
    lp('A18','appearance/appearance-loop-01.gif','Light to dark','Editorial comparison of supported themes',lambda t:Image.blend(page('home'),page('home',True),travel(t,.42)),'appearance,home')
    lp('A19','appearance/appearance-loop-02.gif','Your tabs, your order','Illustrated tab customization',tab_reorder,'tabs',p=1)
    with (OUT/'render-index.tsv').open('w') as f:
        wr=csv.writer(f,delimiter='\t',lineterminator='\n');wr.writerow(['ID','Path','Type','Description','Source keys']);wr.writerows(ASSETS)
if __name__=='__main__':main()
