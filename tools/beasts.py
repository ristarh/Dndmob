# Модели монстров и боссов: пишет assets/dndmod/beasts.json и textures/beast/*.png
import json, os, random, zlib
from PIL import Image, ImageDraw
RES='src/main/resources/assets/dndmod/'
K=4; AW=256
os.makedirs(RES+'textures/beast',exist_ok=True)

def mix(c,k): return tuple(max(0,min(255,int(v*k))) for v in c)

class M:
    def __init__(s): s.parts=[]
    def part(s,name,pivot,anim='',rot=(0,0,0)):
        p={'name':name,'anim':anim,'pivot':list(pivot),'rot':list(rot),'boxes':[]}; s.parts.append(p); return p
def box(p,x,y,z,w,h,d,c,kind='skin'): p['boxes'].append((x,y,z,w,h,d,c,kind))

def paint_face(img,d,x,y,w,h,c,kind,rng,light):
    W,H=w*K,h*K; base=mix(c,light)
    for i in range(W):
        for j in range(H):
            k=1.0+rng.uniform(-.05,.05)-0.22*(j/max(1,H-1))+0.1
            if kind=='scale' and ((i+(j//4%2)*3)%6==0 or j%4==3): k*=0.78
            if kind=='fur' and rng.random()<.18: k*=1.18 if rng.random()<.5 else .8
            if kind=='stone':
                if (j%11==0) or ((i+(j//11)*7)%15==0): k*=0.62
            if kind=='bark' and (i+rng.randint(0,1))%5==0: k*=0.65
            if kind=='chitin' and j<3: k*=1.35
            if kind=='feather' and ((i+(j//6%2)*4)%8 in(0,7) and j%6>2): k*=0.75
            if kind=='glow': k=1.15+rng.uniform(-.1,.15)
            if kind=='membrane' and (i%14==0): k*=0.6
            img.putpixel((x*K+i,y*K+j),mix(base,k)+(255,))
    if kind!='glow':   # тонкий контур как в аниме
        for i in range(W):
            for j in(0,H-1): img.putpixel((x*K+i,y*K+j),mix(img.getpixel((x*K+i,y*K+j))[:3],.82)+(255,))

def build(name,m):
    rng=random.Random(zlib.crc32(name.encode()))
    boxes=[(p,b) for p in m.parts for b in p['boxes']]
    order=sorted(range(len(boxes)),key=lambda i:-(boxes[i][1][5]+boxes[i][1][4]))
    pos={}; cx=cy=row=0
    for i in order:
        x,y,z,w,h,d,c,kind=boxes[i][1]; fw,fh=2*(w+d),d+h
        if cx+fw>AW: cx=0; cy+=row+1; row=0
        pos[i]=(cx,cy); cx+=fw+1; row=max(row,fh)
    H=64
    while H<cy+row: H*=2
    img=Image.new('RGBA',(AW*K,H*K),(0,0,0,0)); dr=ImageDraw.Draw(img)
    for i,(p,b) in enumerate(boxes):
        x,y,z,w,h,d,c,kind=b; u,v=pos[i]
        for fx,fy,fw,fh,l in((u+d,v,w,d,1.12),(u+d+w,v,w,d,.7),(u,v+d,d,h,.86),(u+d,v+d,w,h,1.0),(u+d+w,v+d,d,h,.86),(u+d+w+d,v+d,w,h,.92)):
            paint_face(img,dr,fx,fy,fw,fh,c,kind,rng,l)
    img.save(RES+f'textures/beast/{name}.png')
    out=[]; n=0
    for p in m.parts:
        bx=[]
        for x,y,z,w,h,d,c,kind in p['boxes']:
            bx.append([pos[n][0],pos[n][1],x,y,z,w,h,d]); n+=1
        out.append({'name':p['name'],'anim':p['anim'],'pivot':p['pivot'],'rot':p['rot'],'boxes':bx})
    return {'w':AW,'h':H,'parts':out}

# ---------- существа: y вниз, земля на 24, морда в -z ----------
def eyes(p,x,y,z,c,w=2,h=1):
    for s in(-1,1): box(p,s*x-w/2,y,z,w,h,1,c,'glow')

def spider(body,mark,eye):
    m=M(); b=m.part('body',(0,14,0))
    box(b,-5,-4,-6,10,8,9,body,'chitin'); box(b,-8,-9,3,16,13,17,body,'fur'); box(b,-3,-10,7,6,1,9,mark,'glow')
    box(b,-6,-10,16,12,1,2,mark,'glow'); box(b,-1,-10,3,2,1,4,mark,'glow')
    h=m.part('head',(0,14,-6),'head'); box(h,-4,-4,-7,8,7,7,mix(body,1.15),'chitin')
    eyes(h,2,-3,-8,eye); eyes(h,3,-1,-8,eye,1); eyes(h,1,-1,-8,eye,1)
    for s in(-1,1): box(h,s*2-1,2,-8,2,5,2,(235,225,200)); box(h,s*3-1,0,-7,2,3,3,body,'chitin')
    for i,(z,ry) in enumerate(((-4,.7),(-1,.25),(2,-.25),(5,-.7))):
        for s,side in((-1,'l'),(1,'r')):
            l=m.part(f'leg{i}{side}',(s*4,14,z),'leg_a' if (i+(s>0))%2 else 'leg_b',(0,ry*s,0))
            x0=0 if s>0 else -11
            box(l,x0,-6,-1,11,2,2,body,'chitin'); box(l,(9 if s>0 else -11),-6,-1,2,16,2,mix(body,.85),'chitin')
            box(l,(9 if s>0 else -11),7,-1,2,2,2,mark,'glow')
    return m

def quadruped(body,mane,eye,belly,boar=False):
    m=M(); b=m.part('body',(0,10,0))
    box(b,-6,-5,-10,12,11,20,body,'fur'); box(b,-4,6,-7,8,2,14,belly,'fur')
    box(b,-7,-7,-10,14,10,9,mane,'fur')
    if boar:
        for z in range(-9,9,3): box(b,-1,-10,z,2,4,2,mane,'fur')
    h=m.part('head',(0,6,-11),'head')
    box(h,-5,-5,-8,10,10,9,body,'fur'); box(h,-3,0,-14,6,5,6,belly if not boar else mix(body,1.2),'fur'); box(h,-2,0,-15,4,3,1,(30,22,26))
    eyes(h,3,-2,-9,eye)
    for s in(-1,1):
        if boar:
            box(h,s*4-1,2,-15,2,2,6,(238,228,196)); box(h,s*4-1,-2,-15,2,4,2,(238,228,196)); box(h,s*5-2,-8,-3,4,4,2,body,'fur')
        else:
            box(h,s*4-2,-10,-4,4,6,2,mane,'fur'); box(h,s*4-1,-9,-5,2,4,1,(220,150,160)); box(h,s*2-1,4,-13,1,2,1,(250,250,250))
    for i,(x,z) in enumerate(((-5,-7),(5,-7),(-5,7),(5,7))):
        l=m.part(f'leg{i}',(x,13,z),'leg_a' if i in(0,3) else 'leg_b')
        box(l,-2,0,-2,5,11,5,body,'fur'); box(l,-3,9,-4,6,2,7,mane,'fur')
    t=m.part('tail',(0,7,10),'tail',(-.4 if boar else .5,0,0))
    if boar: box(t,-1,0,0,2,2,6,mane,'fur')
    else: box(t,-3,-3,0,6,6,9,mane,'fur'); box(t,-2,-2,9,4,4,7,belly,'fur')
    return m

def dragon(body,belly,membrane,horn,eye,bones=False):
    m=M(); sk='stone' if bones else 'scale'
    b=m.part('body',(0,8,0))
    box(b,-7,-6,-10,14,12,21,body,sk); box(b,-5,4,-9,10,3,18,belly,'scale')
    for z in range(-8,10,4): box(b,-1,-10,z,2,4,3,horn)
    if bones:
        for z in range(-7,9,4): box(b,-8,-4,z,16,8,1,(245,240,220))
    n=m.part('neck',(0,5,-10),'neck')
    box(n,-4,-8,-6,8,10,8,body,sk); box(n,-3,-14,-9,6,9,6,body,sk); box(n,-2,-8,-7,4,9,2,belly,'scale')
    for y,z in((-12,-4),(-7,0)): box(n,-1,y,z,2,4,3,horn)
    h=m.part('head',(0,-9,-16),'head')
    box(h,-5,-5,-8,10,8,10,body,sk); box(h,-3,-2,-17,6,4,9,body,sk); box(h,-3,3,-15,6,2,13,mix(body,.8),sk)
    for s in(-1,1):
        box(h,s*3-1,-9,-2,2,4,3,horn); box(h,s*4-1,-11,1,2,3,4,horn); box(h,s*5-1,-12,4,2,2,4,mix(horn,.85))
        box(h,s*2-1,2,-16,1,2,1,(250,248,236)); box(h,s*2-1,-3,-18,1,1,1,(30,20,20)); box(h,s*5-1,-1,-2,3,1,5,horn)
    eyes(h,3,-3,-9,eye,3,2)
    for s,side in((-1,'l'),(1,'r')):
        w=m.part('wing_'+side,(s*6,3,-4),'wing_r' if s>0 else 'wing_l',(0,0,-.35*s))
        def bx(x0,y,z,ww,hh,dd,c,k): box(w,(x0 if s>0 else -x0-ww),y,z,ww,hh,dd,c,k)
        bx(0,-2,-2,16,3,3,body,sk); bx(14,-7,-2,3,8,3,body,sk); bx(15,-8,-1,17,2,2,body,sk)
        bx(0,-1,1,15,1,15,membrane,'membrane'); bx(15,-6,0,9,1,19,membrane,'membrane'); bx(24,-7,0,8,1,13,membrane,'membrane')
        bx(31,-9,-2,2,3,2,horn,'skin')
    for i,(x,z) in enumerate(((-6,-7),(6,-7),(-6,8),(6,8))):
        l=m.part(f'leg{i}',(x,12,z),'leg_a' if i in(0,3) else 'leg_b')
        box(l,-3,-2,-3,6,8,7,body,sk); box(l,-2,5,-2,5,7,5,mix(body,.9),sk); box(l,-3,10,-6,7,2,8,body,sk)
        for tx in(-3,0,3): box(l,tx,10,-8,1,2,2,(250,245,225))
    t=m.part('tail',(0,6,11),'tail',(-.15,0,0))
    box(t,-4,-3,0,8,8,10,body,sk); box(t,-3,-1,10,6,6,10,body,sk); box(t,-2,0,20,4,4,9,body,sk)
    box(t,-5,1,29,10,2,6,horn); box(t,-1,-5,4,2,3,3,horn); box(t,-1,-3,14,2,3,3,horn)
    return m

def serpent(body,belly,fin,eye):
    m=M()
    for i in range(7):
        s=m.part(f'seg{i}',(0,19-max(0,2-i)*4,-10+i*8),f'wave{i}')
        w=10-i if i>2 else 10
        box(s,-w//2,-w//2,-4,w,w,9,body,'scale'); box(s,-w//2+1,w//2-1,-4,max(1,w-2),2,9,belly,'scale'); box(s,-1,-w//2-4,-2,2,4,5,fin,'membrane')
    box(m.parts[-1],-5,-1,5,10,2,6,fin,'membrane')
    h=m.part('head',(0,3,-15),'head')
    box(h,-6,-6,-9,12,10,11,body,'scale'); box(h,-4,-1,-16,8,4,7,body,'scale'); box(h,-4,4,-14,8,2,10,belly,'scale')
    box(h,-1,-13,-4,2,7,8,fin,'membrane')
    for s in(-1,1):
        box(h,s*7-1,-7,-3,2,9,7,fin,'membrane'); box(h,s*3-1,2,-16,1,3,1,(250,250,240)); box(h,s*4-1,-10,0,2,4,2,fin)
    eyes(h,4,-4,-10,eye,3,2)
    n=m.part('neck',(0,19,-14),'neck'); box(n,-4,-16,-3,8,18,7,body,'scale'); box(n,-3,-16,-4,6,18,1,belly,'scale')
    return m

def golem(stone,moss,core):
    m=M(); b=m.part('body',(0,2,0))
    box(b,-11,-12,-7,22,16,14,stone,'stone'); box(b,-7,4,-5,14,7,10,mix(stone,.8),'stone'); box(b,-3,-7,-8,6,6,1,core,'glow')
    box(b,-12,-14,-8,10,4,12,moss,'fur'); box(b,4,-13,2,9,3,7,moss,'fur')
    for x,z in((-9,1),(6,-3),(1,3)): box(b,x,-19,z,4,7,4,core,'glow')
    h=m.part('head',(0,-10,-6),'head'); box(h,-5,-8,-5,10,9,9,stone,'stone'); box(h,-4,-5,-6,8,2,1,core,'glow'); box(h,-6,-10,-6,12,3,10,mix(stone,.75),'stone')
    for s,side in((-1,'l'),(1,'r')):
        a=m.part('arm_'+side,(s*14,-6,0),'arm_a' if s>0 else 'arm_b')
        box(a,-4,-5,-5,9,10,10,stone,'stone'); box(a,-3,5,-3,7,11,7,mix(stone,.82),'stone'); box(a,-5,15,-5,11,11,11,stone,'stone'); box(a,-4,-7,-4,7,2,8,moss,'fur')
        l=m.part('leg_'+side,(s*6,12,0),'leg_a' if s>0 else 'leg_b'); box(l,-4,0,-4,9,12,9,mix(stone,.9),'stone'); box(l,-5,9,-6,11,3,12,stone,'stone')
    return m

def treant(bark,leaf,eye):
    m=M(); b=m.part('body',(0,6,0))
    box(b,-8,-16,-6,16,30,12,bark,'bark'); box(b,-5,-4,-7,10,3,1,(30,18,10)); eyes(b,4,-11,-7,eye,3,3)
    for x,z,h in((-6,-4,8),(3,2,7),(-1,-2,10)): box(b,x,-16-h,z,3,h,3,bark,'bark')
    c=m.part('head',(0,-20,0),'head')
    box(c,-14,-10,-12,28,10,24,leaf,'fur'); box(c,-10,-17,-9,20,7,18,mix(leaf,1.15),'fur'); box(c,-5,-22,-5,10,5,10,mix(leaf,1.25),'fur')
    for x,z in((-12,-13),(8,-13),(-2,11),(13,0)): box(c,x,-4,z,3,3,2,(240,140,170),'glow')
    for s,side in((-1,'l'),(1,'r')):
        a=m.part('arm_'+side,(s*10,-6,0),'arm_a' if s>0 else 'arm_b')
        box(a,-2,-3,-3,6,22,6,bark,'bark'); box(a,-3,18,-4,8,5,8,bark,'bark'); box(a,-1,22,-4,2,5,2,bark,'bark'); box(a,2,22,1,2,5,2,bark,'bark'); box(a,-3,-6,-4,8,5,8,leaf,'fur')
        l=m.part('leg_'+side,(s*5,14,0),'leg_a' if s>0 else 'leg_b'); box(l,-4,0,-4,8,10,8,bark,'bark'); box(l,-5,8,-9,10,2,15,bark,'bark')
    return m

def scorpion(shell,dark,sting):
    m=M(); b=m.part('body',(0,17,0))
    box(b,-8,-4,-8,16,7,18,shell,'chitin')
    for z in(-6,0,6): box(b,-7,-6,z,14,2,4,dark,'chitin')
    h=m.part('head',(0,17,-9),'head'); box(h,-5,-3,-5,10,6,5,dark,'chitin'); eyes(h,2,-2,-6,sting)
    for s,side in((-1,'l'),(1,'r')):
        a=m.part('arm_'+side,(s*7,17,-7),'claw_r' if s>0 else 'claw_l',(0,-.25*s,0))
        box(a,-2,-2,-12,4,4,12,shell,'chitin'); box(a,-5,-4,-21,10,7,9,dark,'chitin'); box(a,(1 if s>0 else -5),-3,-28,4,5,7,shell,'chitin'); box(a,(-4 if s>0 else 2),-2,-26,2,3,5,shell,'chitin')
        for i,z in enumerate((-4,1,6)):
            l=m.part(f'leg{i}{side}',(s*8,17,z),'leg_a' if (i+(s>0))%2 else 'leg_b',(0,(.3-i*.3)*s,0))
            box(l,(0 if s>0 else -8),-4,-1,8,2,2,shell,'chitin'); box(l,(7 if s>0 else -9),-4,-1,2,11,2,dark,'chitin')
    t=m.part('tail',(0,15,9),'stinger')
    for i,(y,z) in enumerate(((-4,0),(-11,5),(-18,6),(-24,2),(-27,-5))): box(t,-3+i//2,y,z,6-i//2*2+ (2 if i>1 else 0),7,7,shell,'chitin')
    box(t,-3,-27,-11,6,6,6,dark,'chitin'); box(t,-1,-23,-14,2,7,3,sting,'glow')
    return m

def phoenix(body,wing,flame,eye):
    m=M(); b=m.part('body',(0,6,0))
    box(b,-5,-6,-7,10,12,15,body,'feather'); box(b,-4,-3,-9,8,9,3,flame,'feather')
    h=m.part('head',(0,-1,-8),'head'); box(h,-2,-9,-3,5,10,5,body,'feather'); box(h,-4,-15,-6,8,7,8,body,'feather')
    box(h,-2,-12,-11,4,3,5,(240,190,60)); eyes(h,3,-13,-7,eye,2,2)
    for x,hh in((-3,6),(0,10),(3,6)): box(h,x-1,-15-hh,-2,2,hh,2,flame,'glow')
    for s,side in((-1,'l'),(1,'r')):
        w=m.part('wing_'+side,(s*5,2,-3),'wing_r' if s>0 else 'wing_l',(0,0,-.25*s))
        def bx(x0,y,z,ww,hh,dd,c,k='feather'): box(w,(x0 if s>0 else -x0-ww),y,z,ww,hh,dd,c,k)
        bx(0,-1,-2,14,2,12,body); bx(13,-3,-1,12,2,13,wing); bx(24,-5,1,10,1,10,wing); bx(8,0,10,6,1,8,flame,'glow'); bx(16,-2,12,6,1,9,flame,'glow'); bx(27,-4,11,6,1,7,flame,'glow')
        l=m.part('leg_'+side,(s*3,12,2),'leg_a' if s>0 else 'leg_b'); box(l,-1,0,-1,2,11,2,(240,190,60)); box(l,-2,10,-4,4,2,6,(240,190,60))
    t=m.part('tail',(0,7,8),'tail',(-.25,0,0))
    for x,d,c in((-5,22,wing),(-1,28,flame),(3,22,wing)): box(t,x,0,0,3,1,d,c,'feather'); box(t,x-1,-1,d,5,2,5,flame,'glow')
    return m

def bat(body,wing,eye):
    m=M(); b=m.part('body',(0,8,0)); box(b,-5,-5,-4,10,12,8,body,'fur'); box(b,-3,-2,-5,6,7,1,mix(body,1.5),'fur')
    h=m.part('head',(0,2,-1),'head'); box(h,-5,-9,-5,10,9,8,body,'fur'); eyes(h,2,-6,-6,eye,2,2)
    for s in(-1,1): box(h,s*4-2,-17,-2,4,8,2,body,'fur'); box(h,s*4-1,-15,-3,2,5,1,(190,90,120)); box(h,s*2-1,-1,-6,1,3,1,(250,250,250))
    for s,side in((-1,'l'),(1,'r')):
        w=m.part('wing_'+side,(s*5,5,0),'wing_r' if s>0 else 'wing_l')
        def bx(x0,y,z,ww,hh,dd,c,k): box(w,(x0 if s>0 else -x0-ww),y,z,ww,hh,dd,c,k)
        bx(0,-3,-1,22,2,2,body,'fur'); bx(0,-2,0,10,16,1,wing,'membrane'); bx(10,-2,0,7,12,1,wing,'membrane'); bx(17,-2,0,7,8,1,wing,'membrane'); bx(21,-7,-1,2,5,2,(230,220,200),'skin')
        l=m.part('leg_'+side,(s*3,15,0),'leg_a' if s>0 else 'leg_b'); box(l,-1,0,-1,2,7,2,body,'fur'); box(l,-2,7,-3,4,2,4,body,'fur')
    return m

def slime(c,core,gold):
    m=M(); b=m.part('body',(0,24,0),'bounce')
    box(b,-12,-20,-12,24,20,24,c,'skin'); box(b,-14,-4,-14,28,4,28,mix(c,.85),'skin'); box(b,-8,-23,-8,16,3,16,mix(c,1.15),'skin')
    for s in(-1,1): box(b,s*5-3,-15,-13,6,6,1,(255,255,255),'glow'); box(b,s*5-1,-13,-14,3,4,1,(30,30,50))
    box(b,-4,-6,-13,8,2,1,(40,30,50))
    box(b,-7,-27,-7,14,4,14,gold,'skin')
    for x,z in((-7,-7),(4,-7),(-7,4),(4,4),(-1,-7)): box(b,x,-32,z,3,5,3,gold,'skin')
    box(b,-2,-26,-8,4,3,1,core,'glow')
    return m

def spirit(core,shell,eye):
    m=M(); b=m.part('body',(0,10,0),'float')
    box(b,-5,-6,-5,10,10,10,core,'glow'); box(b,-3,4,-3,6,4,6,shell,'glow'); box(b,-2,8,-2,4,4,4,shell,'glow'); box(b,-1,12,-1,2,3,2,shell,'glow')
    for s in(-1,1): box(b,s*2-1,-3,-6,2,3,1,eye,'skin')
    for x,hh in((-4,4),(-1,7),(2,5)): box(b,x,-6-hh,-1,2,hh,2,shell,'glow')
    o=m.part('orbit',(0,10,0),'orbit')
    for x,z in((-11,-1),(9,-1),(-1,-11),(-1,9)): box(o,x,-2,z,3,4,3,shell,'glow')
    return m

BEASTS={
 'spider':spider((54,40,66),(228,40,70),(255,40,60)),
 'spiderling':spider((92,80,70),(230,170,40),(255,180,20)),
 'fenrir':quadruped((228,234,246),(150,180,235),(40,200,255),(250,250,252)),
 'wolfcub':quadruped((150,116,86),(104,76,58),(255,190,30),(214,190,160)),
 'boar':quadruped((106,70,52),(58,38,32),(255,60,30),(150,110,86),boar=True),
 'dragon':dragon((178,34,34),(236,180,86),(120,24,44),(48,36,42),(255,200,20)),
 'frost_dragon':dragon((120,180,226),(234,246,255),(80,130,200),(240,250,255),(30,120,255)),
 'bone_dragon':dragon((200,192,168),(120,112,96),(62,52,78),(90,82,70),(90,255,150),bones=True),
 'serpent':serpent((30,128,122),(204,230,180),(100,60,170),(255,230,40)),
 'golem':golem((136,134,142),(84,132,62),(70,230,240)),
 'treant':treant((104,74,48),(62,140,70),(150,255,90)),
 'scorpion':scorpion((196,142,66),(110,70,40),(130,255,60)),
 'phoenix':phoenix((236,96,30),(206,40,40),(255,214,60),(255,255,220)),
 'bat':bat((58,44,74),(104,40,90),(255,40,40)),
 'slime_king':slime((90,190,120),(230,40,90),(240,196,60)),
 'spirit_fire':spirit((255,150,40),(255,60,20),(60,20,10)),
 'spirit_water':spirit((80,180,255),(40,100,230),(10,20,60)),
 'spirit_wind':spirit((200,250,230),(110,220,190),(10,60,50)),
 'spirit_earth':spirit((170,140,90),(100,150,60),(40,30,10)),
}
json.dump({k:build(k,m) for k,m in BEASTS.items()},open(RES+'beasts.json','w'),separators=(',',':'))
print(len(BEASTS),'существ')
