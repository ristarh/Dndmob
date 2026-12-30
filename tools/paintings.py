import json, math, random
from PIL import Image, ImageDraw, ImageFont, ImageFilter
R='src/main/resources/'
def grad(w,h,stops):
    im=Image.new('RGB',(w,h)); d=ImageDraw.Draw(im)
    for y in range(h):
        t=y/(h-1)
        for (a,c1),(b,c2) in zip(stops,stops[1:]):
            if a<=t<=b:
                k=(t-a)/(b-a); d.line([(0,y),(w,y)],fill=tuple(int(c1[i]+(c2[i]-c1[i])*k) for i in range(3))); break
    return im
def glow(im,x,y,r,c,a=150):
    l=Image.new('RGBA',im.size,(0,0,0,0)); ImageDraw.Draw(l).ellipse([x-r,y-r,x+r,y+r],fill=c+(a,))
    im.paste(Image.alpha_composite(im.convert('RGBA'),l.filter(ImageFilter.GaussianBlur(r*0.6))).convert('RGB'))
def ridge(d,w,h,base,amp,color,seed):
    r=random.Random(seed); pts=[(0,h)]; x=0
    while x<=w+60:
        pts.append((x,base+r.uniform(-amp,amp))); x+=r.uniform(30,60)
    pts.append((w,h)); d.polygon(pts,fill=color)
def stars(d,w,h,n,seed):
    r=random.Random(seed)
    for _ in range(n):
        x,y,s=r.randrange(w),r.randrange(h),r.choice((1,1,2,3))
        d.ellipse([x,y,x+s,y+s],fill=(255,250,225))
def castle(d,x,y,s,c,light):
    for dx,wd,ht in((-60,22,70),(-30,30,95),(8,26,130),(42,22,80),(-90,18,45),(72,16,50)):
        X=x+dx*s; d.rectangle([X,y-ht*s,X+wd*s,y],fill=c); d.polygon([(X-4*s,y-ht*s),(X+wd*s/2,y-(ht+34)*s),(X+(wd+4)*s,y-ht*s)],fill=c)
        for k in range(1,int(ht//28)+1): d.rectangle([X+wd*s/2-2*s,y-k*26*s,X+wd*s/2+2*s,y-k*26*s+8*s],fill=light)
    d.rectangle([x-90*s,y-25*s,x+88*s,y],fill=c)
def sunset(w,h):
    im=grad(w,h,[(0,(52,36,92)),(0.45,(214,92,120)),(0.7,(255,170,96)),(1,(255,222,150))]); glow(im,w*0.62,h*0.55,h*0.22,(255,230,170),220)
    d=ImageDraw.Draw(im); d.ellipse([w*0.62-h*0.11,h*0.44,w*0.62+h*0.11,h*0.66],fill=(255,244,208))
    ridge(d,w,h,h*0.6,h*0.1,(132,78,128),1); ridge(d,w,h,h*0.72,h*0.07,(88,52,102),2); castle(d,w*0.3,h*0.78,h/340,(48,30,66),(255,214,120)); ridge(d,w,h,h*0.84,h*0.04,(36,24,50),3)
    return im
def dragon(w,h):
    im=grad(w,h,[(0,(10,12,40)),(0.6,(70,30,80)),(1,(170,60,70))]); d=ImageDraw.Draw(im); stars(d,w,int(h*0.6),120,4)
    glow(im,w*0.5,h*0.4,h*0.3,(255,120,80),150); d=ImageDraw.Draw(im); d.ellipse([w*0.5-h*0.22,h*0.18,w*0.5+h*0.22,h*0.62],fill=(255,214,150))
    c=(24,10,28); cx,cy=w*0.5,h*0.42; k=h/256
    P=lambda pts:d.polygon([(cx+x*k,cy+y*k) for x,y in pts],fill=c)
    for s in(-1,1): P([(s*8,0),(s*40,-55),(s*112,-70),(s*96,-38),(s*104,-20),(s*72,-22),(s*76,2),(s*46,-6),(s*40,18),(s*10,16)])
    P([(-14,-8),(14,-8),(10,36),(0,50),(-10,36)]); P([(-6,-8),(-4,-36),(-14,-52),(-4,-48),(0,-60),(4,-48),(14,-52),(4,-36),(6,-8)])
    P([(-4,44),(6,44),(18,70),(40,80),(58,70),(48,92),(16,88),(0,64)])
    d=ImageDraw.Draw(im)
    for s in(-1,1): d.ellipse([cx+(s*4-2)*k,cy-45*k,cx+(s*4+2)*k,cy-41*k],fill=(255,230,60))
    ridge(d,w,h,h*0.86,h*0.05,(20,10,30),5); castle(d,w*0.82,h*0.9,h/420,(20,10,30),(255,190,90))
    return im
def forest(w,h):
    im=grad(w,h,[(0,(8,30,60)),(0.6,(24,90,104)),(1,(90,170,140))]); d=ImageDraw.Draw(im); stars(d,w,int(h*0.5),70,6)
    glow(im,w*0.7,h*0.25,h*0.18,(200,240,255),190); d=ImageDraw.Draw(im); d.ellipse([w*0.7-h*0.1,h*0.15,w*0.7+h*0.1,h*0.35],fill=(240,252,255))
    r=random.Random(8)
    for layer,(col,base,sz) in enumerate((((22,74,82),0.7,0.3),((14,52,58),0.82,0.42),((8,32,36),0.98,0.58))):
        x=-20
        while x<w+20:
            ht=h*sz*r.uniform(0.7,1.15); y=h*base
            for k in range(4):
                yy=y-ht*k/5; ww=h*sz*0.28*(1-k*0.18); d.polygon([(x-ww,yy),(x,yy-ht*0.4),(x+ww,yy)],fill=col)
            x+=h*sz*r.uniform(0.25,0.45)
        d.rectangle([0,h*base-4,w,h],fill=col)
    for _ in range(45):
        x,y=r.uniform(0,w),r.uniform(h*0.45,h*0.95); glow(im,x,y,7,(200,255,140),200)
    return im
def emblem(w,h):
    im=grad(w,h,[(0,(120,30,44)),(1,(60,12,30))]); d=ImageDraw.Draw(im); gold=(240,198,90); dk=(150,104,40)
    d.rectangle([8,8,w-9,h-9],outline=gold,width=8); d.rectangle([22,22,w-23,h-23],outline=dk,width=3)
    cx,cy=w/2,h/2
    for s in(-1,1):
        d.line([(cx-s*w*0.32,cy+h*0.3),(cx+s*w*0.3,cy-h*0.32)],fill=(214,222,236),width=int(w*0.045))
        d.line([(cx-s*w*0.3,cy+h*0.17),(cx-s*w*0.19,cy+h*0.28)],fill=gold,width=int(w*0.04))
    sh=[(cx-w*0.22,cy-h*0.22),(cx+w*0.22,cy-h*0.22),(cx+w*0.2,cy+h*0.08),(cx,cy+h*0.3),(cx-w*0.2,cy+h*0.08)]
    d.polygon(sh,fill=(40,66,130),outline=gold); d.line(sh+[sh[0]],fill=gold,width=8)
    star=[(cx+math.sin(i*math.pi/5)*(w*0.13 if i%2==0 else w*0.055),cy-h*0.02-math.cos(i*math.pi/5)*(w*0.13 if i%2==0 else w*0.055)) for i in range(10)]
    d.polygon(star,fill=gold)
    return im
def worldmap(w,h):
    im=grad(w,h,[(0,(232,210,164)),(1,(208,178,128))]); d=ImageDraw.Draw(im); r=random.Random(11); ink=(96,60,36)
    d.rectangle([4,4,w-5,h-5],outline=ink,width=6)
    pts=[(w/2+math.cos(a/28*6.283)*w*0.42*r.uniform(0.8,1.05),h/2+math.sin(a/28*6.283)*h*0.4*r.uniform(0.78,1.08)) for a in range(28)]
    d.polygon(pts,fill=(170,186,120),outline=ink)
    for _ in range(26):
        x,y=r.uniform(w*0.2,w*0.45),r.uniform(h*0.25,h*0.5); d.polygon([(x-10,y),(x,y-18),(x+10,y)],fill=(140,116,100),outline=ink)
    for _ in range(60):
        x,y=r.uniform(w*0.55,w*0.82),r.uniform(h*0.42,h*0.72); d.ellipse([x-6,y-8,x+6,y+4],fill=(70,120,66),outline=ink)
    d.line([(w*0.34,h*0.36),(w*0.42,h*0.6),(w*0.55,h*0.66),(w*0.68,h*0.9)],fill=(80,140,190),width=7,joint='curve')
    for x,y in((0.3,0.66),(0.5,0.34),(0.72,0.3),(0.62,0.56)): castle(d,w*x,h*y,h/900,(120,44,40),(255,230,150))
    cx,cy=w*0.89,h*0.78
    for a in range(8):
        L=34 if a%2==0 else 18; an=a*math.pi/4; d.polygon([(cx+math.sin(an)*L,cy-math.cos(an)*L),(cx+math.cos(an)*6,cy+math.sin(an)*6),(cx-math.cos(an)*6,cy-math.sin(an)*6)],fill=ink)
    d.text((w/2,46),'АСТЕРИЯ',font=ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSerif-Bold.ttf',26),fill=ink,anchor='mm')
    return im
def sakura(w,h):
    im=grad(w,h,[(0,(120,170,235)),(0.7,(250,200,220)),(1,(255,232,226))]); d=ImageDraw.Draw(im); r=random.Random(3)
    ridge(d,w,h,h*0.75,h*0.05,(150,140,190),9); ridge(d,w,h,h*0.86,h*0.03,(110,150,110),10)
    d.line([(w*0.1,h),(w*0.22,h*0.62),(w*0.4,h*0.4),(w*0.7,h*0.26)],fill=(86,52,56),width=int(w*0.05),joint='curve')
    d.line([(w*0.25,h*0.56),(w*0.14,h*0.34)],fill=(86,52,56),width=int(w*0.028))
    for cx,cy,rad in((0.14,0.3,0.14),(0.4,0.34,0.17),(0.62,0.24,0.16),(0.8,0.3,0.12),(0.3,0.18,0.12)):
        for _ in range(230):
            a,l=r.uniform(0,6.3),r.random()**0.5*rad*w; x,y=w*cx+math.cos(a)*l,h*cy+math.sin(a)*l*0.7; s=r.uniform(3,7)
            d.ellipse([x,y,x+s,y+s],fill=r.choice([(255,168,200),(255,196,218),(240,130,172),(255,228,236)]))
    for _ in range(80):
        x,y=r.uniform(0,w),r.uniform(h*0.3,h); d.ellipse([x,y,x+6,y+4],fill=(255,180,208))
    return im
def light(im,x,y,pts,c,a=90):
    l=Image.new('RGBA',im.size,(0,0,0,0)); d=ImageDraw.Draw(l)
    for px,py in pts: d.polygon([(x,y),(px-30,py),(px+30,py)],fill=c+(a,))
    im.paste(Image.alpha_composite(im.convert('RGBA'),l.filter(ImageFilter.GaussianBlur(10))).convert('RGB'))
def sparks(im,n,c,seed,y0=0.2):
    r=random.Random(seed); w,h=im.size
    for _ in range(n): glow(im,r.uniform(0,w),r.uniform(h*y0,h),r.uniform(3,9),c,220)
def battle(w,h):
    im=grad(w,h,[(0,(20,8,24)),(0.5,(150,40,30)),(0.75,(250,130,40)),(1,(60,20,20))])
    glow(im,w*0.75,h*0.3,h*0.25,(255,200,90),230); d=ImageDraw.Draw(im); ridge(d,w,h,h*0.72,h*0.08,(56,20,26),21)
    c=(16,6,12); k=h/512
    P=lambda pts,cx,cy,col=c:d.polygon([(cx+x*k,cy+y*k) for x,y in pts],fill=col)
    cx,cy=w*0.7,h*0.34
    P([(20,0),(70,-90),(230,-150),(200,-80),(230,-50),(160,-50),(175,-5),(100,-15),(90,30),(30,30)],cx,cy)
    P([(-20,0),(-40,-100),(-130,-170),(-110,-90),(-150,-60),(-90,-60),(-100,-20),(-40,0)],cx,cy)
    P([(30,0),(10,70),(60,130),(150,150),(210,120),(170,180),(60,175),(-10,110),(-50,30),(-90,20),(-150,50),(-200,30),(-170,10),(-215,-5),(-160,-20),(-150,-55),(-125,-22),(-60,-30)],cx,cy)
    d.ellipse([cx-160*k,cy-4*k,cx-146*k,cy+8*k],fill=(255,230,80))
    d.polygon([(cx-200*k,cy+30*k),(w*0.3,h*0.62),(w*0.24,h*0.74),(w*0.36,h*0.72)],fill=(255,170,50))
    d.polygon([(cx-200*k,cy+30*k),(w*0.31,h*0.66),(w*0.29,h*0.71)],fill=(255,236,150))
    x,y=w*0.24,h*0.88
    d.polygon([(x-30*k,y),(x-10*k,y-90*k),(x-90*k,y-20*k)],fill=(150,20,40))
    d.polygon([(x-30*k,y),(x-14*k,y-100*k),(x+20*k,y-100*k),(x+36*k,y)],fill=c); d.ellipse([x-20*k,y-140*k,x+24*k,y-96*k],fill=c)
    d.ellipse([x+18*k,y-112*k,x+88*k,y-30*k],fill=(70,100,170),outline=(240,200,90),width=int(6*k))
    d.line([(x-20*k,y-80*k),(x-70*k,y-230*k)],fill=(220,235,255),width=int(10*k)); glow(im,x-70*k,y-230*k,24*k,(170,220,255),230)
    sparks(im,90,(255,150,50),22); return im
def crystals(w,h):
    im=grad(w,h,[(0,(12,6,28)),(1,(48,20,76))]); r=random.Random(31); d=ImageDraw.Draw(im)
    for _ in range(26):
        x=r.uniform(0,w); d.polygon([(x-30,0),(x+30,0),(x,r.uniform(30,h*0.3))],fill=(24,12,40))
    glow(im,w*0.5,h*0.55,h*0.35,(150,80,240),150); d=ImageDraw.Draw(im); castle(d,w*0.5,h*0.78,h/330,(28,14,50),(220,160,255))
    for cx,s,col in((0.08,1.3,(180,90,255)),(0.2,0.8,(90,220,255)),(0.85,1.5,(200,100,255)),(0.95,0.9,(90,220,255)),(0.72,0.6,(240,110,220))):
        x,y=w*cx,h*0.96; glow(im,x,y-80*s,70*s,col,170); d=ImageDraw.Draw(im)
        for dx,hh,lean in((-30,100,-30),(0,170,6),(28,110,34)):
            tip=(x+(dx+lean)*s,y-hh*s); d.polygon([(x+(dx-18)*s,y),tip,(x+(dx+18)*s,y)],fill=col)
            d.polygon([(x+dx*s,y),tip,(x+(dx+18)*s,y)],fill=tuple(v//2 for v in col))
    sparks(im,70,(190,130,255),32); return im
def skycity(w,h):
    im=grad(w,h,[(0,(70,130,230)),(0.6,(170,210,255)),(1,(255,226,190))]); light(im,w*0.5,-40,[(w*k/6,h) for k in range(1,6)],(255,250,210),80)
    r=random.Random(41); d=ImageDraw.Draw(im)
    for cx,cy,s in((0.5,0.55,1.3),(0.16,0.45,0.7),(0.84,0.4,0.8)):
        x,y=w*cx,h*cy; d.polygon([(x-110*s,y),(x+110*s,y),(x+40*s,y+90*s),(x,y+150*s),(x-50*s,y+80*s)],fill=(130,110,130))
        d.ellipse([x-112*s,y-18*s,x+112*s,y+16*s],fill=(140,200,120)); castle(d,x,y,s*h/620,(252,248,236),(250,196,80))
        d.line([(x+70*s,y+8*s),(x+76*s,y+170*s)],fill=(220,245,255),width=int(10*s))
    cl=Image.new('RGBA',im.size,(0,0,0,0)); cd=ImageDraw.Draw(cl)
    for _ in range(170):
        x,y,s=r.uniform(-40,w),h*r.uniform(0.8,1.05),r.uniform(20,60); cd.ellipse([x,y,x+s*2,y+s],fill=(255,255,255,190))
    im.paste(Image.alpha_composite(im.convert('RGBA'),cl.filter(ImageFilter.GaussianBlur(5))).convert('RGB'))
    d=ImageDraw.Draw(im)
    for _ in range(12):
        x,y=r.uniform(0,w),r.uniform(h*0.08,h*0.3); d.arc([x,y,x+22,y+16],200,330,fill=(255,255,255),width=3); d.arc([x+20,y,x+42,y+16],210,340,fill=(255,255,255),width=3)
    return im
def circle(w,h):
    im=grad(w,h,[(0,(8,8,30)),(1,(30,10,60))]); d=ImageDraw.Draw(im); stars(d,w,h,220,51); cx,cy=w/2,h/2; R0=min(w,h)*0.42
    glow(im,cx,cy,R0*0.8,(70,150,255),140); d=ImageDraw.Draw(im); c=(170,230,255)
    for k,wd in((1,7),(0.9,3),(0.62,5),(0.28,4)): d.ellipse([cx-R0*k,cy-R0*k,cx+R0*k,cy+R0*k],outline=c,width=wd)
    for off in(0,math.pi):
        pts=[(cx+math.sin(off+i*2.094)*R0*0.9,cy-math.cos(off+i*2.094)*R0*0.9) for i in range(4)]; d.line(pts,fill=c,width=4)
    for i in range(36):
        a=i*math.pi/18; x,y=cx+math.sin(a)*R0*0.95,cy-math.cos(a)*R0*0.95
        d.line([(x-5,y-4),(x+4,y+(i%3)*3-3),(x-2,y+6)],fill=(255,240,180),width=2)
    for i,col in enumerate(((255,100,40),(90,190,255),(250,220,40),(80,220,110),(200,240,240),(180,90,255))):
        a=i*math.pi/3; x,y=cx+math.sin(a)*R0*0.62,cy-math.cos(a)*R0*0.62; glow(im,x,y,34,col,240); ImageDraw.Draw(im).ellipse([x-13,y-13,x+13,y+13],fill=col)
    glow(im,cx,cy,50,(255,255,255),255); sparks(im,60,(150,210,255),52,0); return im
def shrine(w,h):
    im=grad(w,h,[(0,(16,14,50)),(0.6,(90,40,100)),(1,(230,110,110))]); d=ImageDraw.Draw(im); stars(d,w,int(h*0.5),90,61)
    glow(im,w*0.5,h*0.36,h*0.3,(255,210,190),170); d=ImageDraw.Draw(im); d.ellipse([w*0.5-h*0.22,h*0.14,w*0.5+h*0.22,h*0.58],fill=(255,232,214))
    ridge(d,w,h,h*0.78,h*0.05,(40,20,50),62); red=(196,40,40); k=h/512
    for i,(s,y) in enumerate(((0.45,0.66),(0.65,0.76),(1.0,0.94))):
        x,yy=w*0.5,h*y; s*=k
        for dx in(-110,88): d.rectangle([x+dx*s,yy-230*s,x+(dx+22)*s,yy],fill=red)
        d.rectangle([x-130*s,yy-190*s,x+130*s,yy-170*s],fill=red); d.polygon([(x-170*s,yy-252*s),(x+170*s,yy-252*s),(x+150*s,yy-226*s),(x-150*s,yy-226*s)],fill=(30,14,24))
    r=random.Random(63)
    for _ in range(16):
        x,y=r.uniform(0,w),r.uniform(h*0.3,h*0.9); glow(im,x,y,20,(90,190,255),230); ImageDraw.Draw(im).ellipse([x-5,y-8,x+5,y+6],fill=(220,245,255))
    return im
def ship(w,h):
    im=grad(w,h,[(0,(28,40,90)),(0.55,(255,150,120)),(0.6,(30,90,130)),(1,(8,30,60))]); glow(im,w*0.3,h*0.55,h*0.2,(255,220,150),230)
    d=ImageDraw.Draw(im); r=random.Random(71)
    for _ in range(200):
        x,y=r.uniform(0,w),r.uniform(h*0.62,h); d.line([(x,y),(x+r.uniform(10,50),y)],fill=(120,190,210) if y<h*0.75 else (50,110,150),width=3)
    x,y,k=w*0.62,h*0.72,h/512
    d.polygon([(x-170*k,y-40*k),(x+180*k,y-60*k),(x+120*k,y+30*k),(x-110*k,y+30*k)],fill=(60,30,24))
    for dx,hh in((-80,230),(30,300),(120,200)):
        d.line([(x+dx*k,y-40*k),(x+dx*k,y-hh*k)],fill=(50,28,22),width=int(8*k))
        for t,b in((hh-10,hh*0.62),(hh*0.56,70)): d.polygon([(x+(dx-55)*k,y-t*k),(x+(dx+45)*k,y-t*k),(x+(dx+70)*k,y-(t+b)/2*k),(x+(dx+45)*k,y-b*k),(x+(dx-55)*k,y-b*k),(x+(dx-30)*k,y-(t+b)/2*k)],fill=(250,238,214))
    return im
BIG=[('battle',4,3,battle,'Битва с драконом'),('crystals',4,2,crystals,'Нокстерра'),('skycity',4,3,skycity,'Небесный град'),
     ('circle',3,3,circle,'Круг шести стихий'),('shrine',3,3,shrine,'Врата Инари'),('ship',4,2,ship,'Вольная гавань')]
PAINT=[('sakura',2,2,sakura,'Цветение'),('dragon',3,2,dragon,'Владыка небес'),('map',4,2,worldmap,'Карта Астерии'),
       ('sunset',3,2,sunset,'Замок на закате'),('forest',2,2,forest,'Лес эльфов'),('emblem',2,2,emblem,'Герб гильдии')]
shown=[]
for name,bw,bh,fn,title in PAINT+BIG:
    res=128 if (name,bw,bh,fn,title) in BIG else 64
    big=fn(bw*256,bh*256); im=big.resize((bw*res,bh*res),Image.LANCZOS); d=ImageDraw.Draw(im)
    e=res//16; d.rectangle([0,0,bw*res-1,bh*res-1],outline=(92,60,30),width=e); d.rectangle([e,e,bw*res-e-1,bh*res-e-1],outline=(232,190,92),width=e//2)
    im.save(R+f'assets/dndmod/textures/painting/{name}.png'); shown.append((title,im))
    json.dump({'asset_id':f'dndmod:{name}','width':bw,'height':bh},open(R+f'data/dndmod/painting_variant/{name}.json','w'))
json.dump({'values':[f'dndmod:{p[0]}' for p in PAINT+BIG]},open(R+'data/minecraft/tags/painting_variant/placeable.json','w'))
font=ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf',26)
s=Image.new('RGB',(1500,1300),(38,30,34)); d=ImageDraw.Draw(s)
for i,(t,im) in enumerate(shown[6:]):
    m=im.copy(); m.thumbnail((720,390),Image.LANCZOS); x=(i%2)*750+375; y=(i//2)*433
    s.paste(m,(x-m.width//2,y+10)); d.text((x,y+m.height+28),t,font=font,fill=(240,220,180),anchor='mm')
s.save('/home/claude/paintings_new.png')
