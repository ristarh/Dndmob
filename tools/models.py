# Модели всех NPC: пишет models.json, текстуры и превью из одного описания.
import json, math, os, random, zlib
from PIL import Image, ImageDraw, ImageFont
RES='src/main/resources/assets/dndmod/'
K=4          # точек текстуры на 1 пиксель модели
ATLAS=128    # ширина развёртки
PIVOT={'head':(0,0,0),'body':(0,0,0),'right_arm':(-5,2,0),'left_arm':(5,2,0),'right_leg':(-2,12,0),'left_leg':(2,12,0),
       'wound_r':(-5,2,0),'wound_l':(5,2,0),'wound_b':(0,0,0)}
RACES=['human','elf','highelf','snowelf','darkelf','dwarf','neko','kitsune','wolf','bunny','orc','goblin','demon','vampire','dragon','angel','fairy']
RULER_F={'elf','highelf','darkelf','neko','kitsune','bunny','vampire','fairy'}
# skin, eyes, trim, 3 цвета волос, 3 цвета одежды
C={
 'human':((250,212,180),(60,120,215),(225,185,80),[(140,84,45),(232,196,110),(52,40,38)],[(58,86,160),(140,50,55),(70,110,70)]),
 'elf':((250,224,196),(40,165,120),(225,230,200),[(236,200,100),(190,110,50),(150,100,60)],[(62,120,70),(120,130,60),(52,100,104)]),
 'highelf':((255,232,214),(70,110,230),(240,205,90),[(250,236,170),(245,245,250),(236,190,90)],[(236,232,220),(50,60,140),(130,60,130)]),
 'snowelf':((232,232,245),(90,200,240),(240,250,255),[(210,236,250),(250,250,255),(150,180,225)],[(90,140,190),(180,210,230),(60,80,130)]),
 'darkelf':((128,108,160),(232,45,80),(160,100,220),[(232,232,248),(180,150,210),(60,50,80)],[(48,36,72),(100,28,60),(28,58,70)]),
 'dwarf':((228,170,135),(90,60,40),(170,170,180),[(178,76,32),(90,62,44),(214,160,80)],[(112,76,48),(100,44,40),(66,76,100)]),
 'neko':((255,212,176),(232,180,25),(250,240,220),[(238,142,55),(240,238,235),(56,46,52)],[(190,62,70),(60,130,160),(226,150,60)]),
 'kitsune':((255,224,200),(235,140,20),(250,246,236),[(236,120,40),(245,240,235),(214,166,70)],[(190,35,45),(70,40,110),(230,226,215)]),
 'wolf':((226,180,146),(220,190,40),(190,180,160),[(110,110,120),(70,52,42),(215,215,220)],[(96,70,50),(60,80,60),(70,62,90)]),
 'bunny':((255,222,208),(215,50,90),(255,240,245),[(246,240,244),(210,160,130),(240,170,190)],[(220,110,150),(110,150,210),(90,160,110)]),
 'orc':((118,142,82),(190,40,35),(140,120,90),[(36,30,28),(80,40,28),(150,140,130)],[(92,56,38),(88,34,32),(70,70,52)]),
 'goblin':((142,170,70),(240,200,20),(170,140,90),[(60,50,30),(120,60,30),(40,60,40)],[(120,86,50),(86,96,50),(110,60,70)]),
 'demon':((216,160,176),(255,196,0),(200,35,45),[(72,20,44),(236,230,240),(24,18,30)],[(62,12,26),(36,26,48),(130,20,30)]),
 'vampire':((236,226,232),(214,20,40),(205,170,90),[(24,20,32),(225,225,235),(130,20,36)],[(70,10,30),(26,22,36),(60,30,80)]),
 'dragon':((222,170,130),(255,160,0),(236,190,70),[(200,50,35),(40,120,110),(232,190,90)],[(120,40,30),(30,80,76),(50,44,60)]),
 'angel':((255,230,212),(70,150,240),(245,208,92),[(252,230,150),(250,250,250),(214,150,90)],[(244,244,248),(150,190,235),(235,220,180)]),
 'fairy':((255,224,215),(160,70,220),(255,250,200),[(120,210,130),(245,140,190),(130,180,250)],[(110,190,140),(215,110,190),(230,190,70)]),
}
F_EARS={'elf':['elf_ears'],'highelf':['elf_ears'],'snowelf':['elf_ears'],'darkelf':['elf_ears'],'neko':['cat_ears','tail'],
 'kitsune':['fox_ears','foxtails'],'wolf':['fox_ears','wolftail'],'bunny':['bunny_ears'],'orc':['orc_ears','jaw','tusks','fist_r','fist_l'],
 'goblin':['orc_ears','elf_ears','fangs'],'demon':['horns','tail','wings_bat'],'vampire':['elf_ears','fangs'],
 'dragon':['horns','dragontail','wings_bat'],'angel':['halo','wings_angel'],'fairy':['elf_ears','antennae','wings_fairy'],'human':[],'dwarf':[]}
FEM=[['hair','longhair','chest','dress','sash','collar'],
     ['hair','ponytail','chest','skirt','belt','buckle','bracer_r','bracer_l','capelet'],
     ['hair','twintails','chest','dress','apron','collar']]
MAL=[['hair','collar','tabard','belt','buckle','bracer_r','bracer_l'],
     ['hair','ponytail','pauldron_l','belt','buckle','bracer_r','cape','quiver','arrows'],
     ['hair','longhair','dress','sash','capelet','collar']]

def sh(c,k):
    r,g,b=c
    if k<1: r,g,b=r*k*0.97,g*k*0.98,b*min(1,k*1.07)
    else: r,g,b=r*k*1.02,g*k,b*k*0.96
    return tuple(max(0,min(255,int(v))) for v in (r,g,b))
def q(v): return round(v*4)/4          # всё кратно четверти пикселя: текстура ложится ровно

def build(race,look,hollow=False):
    sk,eye,trim,hairs,cloths=C[race]
    fem=look<3 or (look==7 and race in RULER_F)
    v=look%3 if look<6 else (0 if look==6 else 2)
    hair=hairs[v]; main=cloths[v]; second=cloths[(v+1)%3]
    if look==6: main,second=sh(cloths[0],0.75),cloths[1]
    leather=(112,72,50); dark=(58,40,34); boot=(78,52,44); white=(240,236,228); gold=(236,196,88)
    iron=(140,146,164); silver=(202,212,228); wood=(132,86,48); bone=(232,222,192); red=(160,44,40); gem=(80,226,220)
    orc=race in('orc','goblin')
    scar = orc or look in(1,3,6)
    B=[]
    def box(g,x,y,z,w,h,d,c,trim=None,face=None,grain=0.05,strand=False):
        px,py,pz=PIVOT[g]
        B.append((g,q(x-px),q(y-py),q(z-pz),max(0.25,q(w)),max(0.25,q(h)),max(0.25,q(d)),c,trim,face,grain,strand))
    # ---- лицо (16x16) ----
    brow=sh(hair,0.7); lash=(58,36,52); lip=(206,98,108)
    def face(i,j):
        if hollow:                                  # опустошённый взгляд: тусклые глаза без бликов, тени под ними
            for x0 in(2,10):
                if x0<=i<=x0+3:
                    if j==9: return (58,44,50)
                    if j in(10,11): return (168,166,170) if i in(x0,x0+3) else (108,104,112)
                    if j==12: return sh(sk,0.72)
                    if j==13: return sh(sk,0.84)
            if j==14 and i in(6,7,8,9): return sh(sk,0.62)
            if j<8 or j>14: return None
        if scar:
            if look==6 and 3<=i<=4 and 6<=j<=14 and not (9<=j<=12): return sh(sk,0.66)
            if look==3 and (i,j) in((10,7),(11,8),(11,9),(12,13),(12,14),(13,15)): return sh(sk,0.66)
            if look==1 and (i,j) in((10,14),(11,13),(12,13),(13,12)): return sh(sk,0.7)
        if look==5 and not fem:                     # повязка на глаз
            if 2<=i<=6 and 8<=j<=12: return (36,28,32)
            if j==7 and i<=8: return (36,28,32)
        if orc:
            if j==7 and (2<=i<=6 or 9<=i<=13): return sh(sk,0.55)
            if j==8 and (3<=i<=5 or 10<=i<=12): return sh(sk,0.6)
            if j in(9,10) and (3<=i<=5 or 10<=i<=12): return eye if i in(4,11) or (j==10 and i in(5,10)) else (236,232,208)
            return None
        for x0,flip in((2,False),(10,True)):
            c=(x0+3-(i-x0)-x0) if flip else (i-x0)      # 0 = внешний край глаза
            if flip: c=3-(i-x0)
            else: c=i-x0
            if 0<=c<=3:
                if j==7 and 1<=c<=2: return brow
                if fem:
                    if j==9: return lash
                    if 10<=j<=12:
                        if c==0: return (255,255,255) if j<12 else None
                        if j==10: return (255,255,255) if c==2 else sh(eye,0.5)
                        if j==11: return eye
                        return sh(eye,1.55)
                    if j==8 and c==0: return lash
                else:
                    if j==10: return lash
                    if 11<=j<=12: return (255,255,255) if c==0 or (j==11 and c==2) else (sh(eye,0.6) if j==11 else sh(eye,1.3))
        if fem and j==13 and (i in(1,2) or i in(13,14)): return (246,164,160)
        if j==14 and i in(7,8): return lip if fem else sh(sk,0.7)
        return None
    box('head',-4,-8,-4,8,8,8,sk,face=face,grain=0.012)
    # ---- причёска ----
    helmet=look==6
    hooded = look==0 and race not in('neko','kitsune','bunny','wolf','dragon','demon','angel')
    bald = race=='orc' and look in(3,6)
    if not bald:
        box('head',-4.25,-8.5,-4.25,8.5,1.5,8.5,hair,strand=True)
        cuts=((-4.25,1.5,3.5),(-2.75,1.25,2.5),(-1.5,1.25,3),(-0.25,1,2),(0.75,1.5,2.75),(2.25,1,2.25),(3.25,1,3.75))
        for n,(x,w,h) in enumerate(cuts):
            if v==1: x,h=-x-w,h
            if orc and look!=0: break
            box('head',x,-8,-4.5,w,h if fem or n%2 else h-0.75,0.5,hair,strand=True)
        box('head',-4.25,-7,3,8.5,6,1.5,hair,strand=True)
        for s in(-1,1):
            length=9.5 if fem else (4 if look!=5 else 8)
            x=3.5 if s>0 else -4.5
            box('head',x,-7,-4.25,1,length,1.25,hair,strand=True)
            if fem: box('head',x+0.25,-7+length,-4,0.5,2,1,hair,strand=True)
    if fem and look in(0,7):
        box('head',-4,-7,2.5,8,13,2,hair,strand=True)
    if look==1:                                   # хвост
        box('head',-1.5,-7.5,4.25,3,2,2,gold if fem else leather); box('head',-1.5,-6,5,3,8,2,hair,strand=True); box('head',-1,2,5.25,2,3,1.5,hair,strand=True)
    if look==2 and fem:                           # два хвоста
        for x in(-6,4):
            box('head',x,-7,0,2,2,3,second); box('head',x-0.25,-5,0.25,2.5,7,2.5,hair,strand=True); box('head',x+0.25,2,0.75,1.5,3,1.5,hair,strand=True)
    if look==4 and not orc:                       # длинный хвост назад
        box('head',-1.25,-5,4.25,2.5,9,1.5,hair,strand=True)
    hood=sh(main,0.75)
    if hooded:
        box('head',-5,-9.75,-3.5,10,1.5,8.75,hood)
        for x in(-5.25,4): box('head',x,-8.5,-3.5,1.25,9,8.5,hood,trim=trim)
        box('head',-5,-8.5,4.25,10,9.5,1.25,hood); box('head',-5,-10,-4.5,10,1.25,1.25,trim)
        for x in(-5.25,4.5): box('head',x,-8.75,-4.25,0.75,8.5,0.75,trim)
        box('head',-0.75,-10.25,-4.75,1.5,1.5,0.5,gem)
    if look==2 and race in('human','highelf','vampire','demon','fairy'):   # шляпа чародейки
        box('head',-7,-9,-7,14,0.75,14,hood,trim=trim); box('head',-4,-11.5,-4,8,2.75,8,hood); box('head',-4.25,-9.75,-4.25,8.5,1,8.5,trim)
        box('head',-2.5,-14,-2,5,2.5,5,hood); box('head',-1,-16,0,3,2,3,hood); box('head',0,-17,2,2,1.5,3,hood)
    if helmet:
        box('head',-4.5,-9.25,-4.5,9,3,9,iron,trim=gold)
        for x in(-4.75,3.75): box('head',x,-6.25,-4.5,1,5,7,iron,trim=gold)
        box('head',-4.5,-6.25,3.75,9,5,1,iron); box('head',-0.75,-12,-3,1.5,3,7,red,strand=True)
    if look==7:                                   # корона
        box('head',-4.75,-9.75,-4.75,9.5,1.5,0.75,gold); box('head',-4.75,-9.75,4,9.5,1.5,0.75,gold)
        for x in(-4.75,4): box('head',x,-9.75,-4,0.75,1.5,8,gold)
        for x in(-4.75,-2.5,1.75,4): box('head',x,-11.5,-4.75,0.75,1.75,0.75,gold)
        box('head',-1,-12.5,-4.75,2,3,0.75,gold); box('head',-0.5,-11.5,-5,1,1,0.25,red)
        if race=='dwarf' or (not fem and v==2): pass
    if race=='dwarf' and not fem:
        box('head',-3.75,-2.25,-5,7.5,4,1.25,hair,strand=True); box('head',-2.75,1.75,-4.75,5.5,3,1,hair,strand=True)
        for x in(-2,1): box('head',x,4.75,-4.75,1,2.5,1,hair,strand=True); box('head',x-0.25,5.75,-5,1.5,0.75,1.5,gold)
        box('head',-3,-3,-5,6,1,1,hair,strand=True)
    # ---- расовые черты ----
    def long_ears(n):
        for s in(-1,1):
            for dx,dy,h in((4.75,-5.25,2.5),(6,-6,2),(7.25,-6.5,1.25),(8.25,-7,0.75))[:n]:
                box('head',dx if s>0 else -dx-1.25,dy,-1.25,1.25,h,1,sk,grain=0.01)
    if race in('elf','highelf','snowelf','darkelf'): long_ears(4)
    if race in('vampire','fairy'): long_ears(2)
    if race=='goblin': long_ears(4)
    if race=='orc': long_ears(3)
    if orc:
        big=1.0 if race=='orc' else 0.8
        box('head',-4.5*big,-2,-5.25,9*big,2.75,3,sh(sk,0.92))
        for x in(-3.5,2.25):
            box('head',x*big,-3.75,-5.75,1.25,2.25,1,bone); box('head',x*big+0.25,-4.75,-5.5,0.75,1,0.75,bone)
        box('head',-1.25,-4,-5,2.5,2,1.25,sk)
        for x in(-6.25,5.25): box('head',x,-3.5,-1.5,1,1.75,0.5,gold)
        if race=='orc' and look in(3,5): box('head',-1,-10.75,-3.75,2,2.75,8,(44,30,28) if look==5 else red,strand=True)
    if race=='neko' or race=='wolf':
        for s in(-1,1):
            x=1.25 if s>0 else -4.25
            box('head',x,-10.5,-1,3,2,1.5,hair,strand=True); box('head',x+0.5,-11.75,-1,2,1.25,1.5,hair); box('head',x+(1.25 if s>0 else 0.75),-12.75,-1,1,1,1.5,hair)
            box('head',x+0.75,-10.5,-1.25,1.5,1.75,0.25,(248,170,186))
    if race=='kitsune':
        for x in(-5,1):
            box('head',x,-11.5,-1,4,3,2,hair,strand=True); box('head',x+0.5,-13.25,-1,3,1.75,2,hair); box('head',x+1,-14.5,-1,2,1.25,2,white)
    if race=='bunny':
        for x in(-3.5,1.25):
            box('head',x,-17,-1,2.25,9,1.25,hair); box('head',x+0.5,-16,-1.25,1.25,7,0.25,(248,170,186))
    if race in('demon','dragon'):
        horn=(64,44,54) if race=='demon' else (236,218,176)
        for s in(-1,1):
            for dx,dy,w,h in((3,-10,2.25,2.25),(4.25,-11.75,1.75,2.25),(5.25,-13.5,1.25,2.25),(5,-14.75,0.75,1.5)):
                box('head',dx if s>0 else -dx-w,dy,-1.5 if race=='demon' else 1,w,h,w,horn)
    if race in('vampire','goblin'):
        for x in(-2,1.25): box('head',x,-1.5,-4.25,0.75,1.25,0.25,white)
    if race=='angel':
        for x,z,w,d in((-4,-4,8,1),(-4,3,8,1),(-4,-3,1,6),(3,-3,1,6)): box('head',x,-13.5,z,w,0.75,d,(255,232,130))
    if race=='fairy':
        for x in(-2,1.25): box('head',x,-12,-3,0.5,3.5,0.5,trim); box('head',x-0.25,-13,-3.25,1,1,1,(255,240,150))
    # ---- тело ----
    wide=1.25 if race=='orc' and not fem else 1.0
    bw=(7 if fem else 8)*wide; x0=-bw/2
    box('body',-1.5,-0.25,-1.5,3,1,3,sk)
    robe = look==5 or (fem and look in(2,7)) or (look==7)
    armor = look in(3,6)
    skin_body = race=='orc' and look in(3,5)
    torso = sk if skin_body else (white if fem and look in(1,2) else main)
    box('body',x0,0.25,-2,bw,11.5,4,torso)
    if fem: box('body',-3.25,2,-2.75,6.5,2.5,1,torso if not skin_body else leather)
    if skin_body:
        for x in(x0+0.25,0.25): box('body',x,1,-2.75,bw/2-0.5,3,1,sk)
        for n in range(9): box('body',x0+0.25+n*(bw-2)/8,1+n,-3.25,1.75,1.5,0.5,leather)
        for n,(x,y) in enumerate(((1,5),(1.75,5.75),(2.5,6.5),(-3,7.5),(-2.25,8))): box('body',x,y,-2.25,0.75,0.75,0.25,sh(sk,0.6))
    if fem and look==1:                           # корсет со шнуровкой
        box('body',x0-0.25,4.5,-2.25,bw+0.5,5.5,4.5,leather,face=lambda i,j:(232,214,160) if (abs(i-(bw))<=1 and j%3==1) else None)
    if not fem and not armor and not skin_body:
        box('body',-0.75,0.5,-2.25,1.5,8,0.25,second,face=lambda i,j:gold if j%4==1 else None)
    if look in(3,4):                              # перевязь
        for n in range(8): box('body',x0+n*(bw-1.5)/7,1+n*1.15,-2.75,1.75,1.5,0.5,leather)
    if armor:
        metal=iron if race!='dragon' else (150,60,40)
        box('body',x0-0.5,0.5,-3,bw+1,6,6,metal,trim=gold)
        box('body',-1,2,-3.5,2,2.5,0.5,gem if look==6 else red)
    box('body',x0-0.25,9.25,-2.5,bw+0.5,1.75,5,dark); box('body',-1.25,9,-3,2.5,2.25,0.5,gold)
    box('body',x0,10,-3.5,2,3,1.5,leather,trim=gold)
    if orc and look in(3,6): box('body',-1.75,9.5,-3.75,3.5,3.25,0.75,bone,face=lambda i,j:dark if (j in(2,3) and i in(1,2,4,5)) else None)
    if look in(0,1,2,4,5,7):                      # накидка на плечах
        if look in(0,2,7):
            box('body',x0-1.75,0,-3,bw+3.5,2.25,6,sh(main,0.75) if look!=2 else white,trim=trim)
            box('body',x0-0.75,2,-3.25,3,1.75,6.5,sh(main,0.75),trim=trim); box('body',-x0-2.25,2,-3.25,3,1.75,6.5,sh(main,0.75),trim=trim)
            box('body',-0.75,1.25,-3.75,1.5,1.75,0.75,gem)
        else:
            box('body',x0-0.25,-0.25,-2.75,bw+0.5,1.75,5.5,second,trim=trim)
    if race=='wolf' or (race=='orc' and look in(4,7)): box('body',-6,-0.75,-3.25,12,2,6.5,(160,140,116),grain=0.2,strand=True)
    # юбка, полы, плащ
    if fem:
        length=3 if look==1 else 4
        layers=((10.75,3,8,5.25),(13.25,2.75,9.25,6),(15.5,2.75,10.5,6.5),(17.75,3,11.5,7.25))[:2 if look in(1,6) else length]
        for n,(y,h,w,d) in enumerate(layers):
            box('body',-w/2,y,-d/2,w,h,d,main if look!=1 else second,trim=trim if n==len(layers)-1 else None)
        if look in(0,2): box('body',-1.75,11,-4,3.5,8.5,0.5,white,trim=trim)
    else:
        if robe:
            for y,h,w,d in((10.75,4,8.75,5.5),(14.5,4,9.5,6.25),(18.25,3.25,10.25,7)):
                box('body',-w/2,y,-d/2,w,h,d,main,trim=trim if y>18 else None)
        box('body',-2,10.75,-3.75,4,7.5,0.75,second if not orc else red,trim=trim)
    if look in(0,3,6,7):
        cape=red if look==7 else sh(main if look!=3 else second,0.7)
        box('body',-4.5,0.75,2.75,9,19,0.75,cape,trim=trim)
    if look in(1,4) and race not in('angel','demon','dragon','fairy','kitsune'):   # колчан
        box('body',1,-0.5,2.5,2.75,11,2.25,leather,trim=silver)
        for x,y in((1.25,-3.5),(2.25,-4.5),(3,-3)): box('body',x,y,3.25,0.5,3,0.5,wood); box('body',x-0.25,y-1,3,1,1.25,1,red)
    if race in('neko','demon'):
        for x,y,z,w,h,d in((-1,9,2,2,2,4),(-1,8,5,2,2,3),(-1,5,6.5,2,4,2),(-1,3,7,2,2.5,2)):
            box('body',x,y,z,w,h,d,hair if race=='neko' else sh(sk,0.8),strand=race=='neko')
    if race=='wolf':
        for x,y,z,w,h,d in((-1.5,9,2,3,3,4),(-2,10,5,4,4,4),(-1.5,12,8,3,4,3),(-1,15,9,2,2,2)): box('body',x,y,z,w,h,d,hair,strand=True)
    if race=='kitsune':
        for x,y in((-2,8),(-7,5),(3,5),(-9,10),(5,10)):
            box('body',x,y,3,4,4,4,hair,strand=True); box('body',x+(-1 if x<-2 else 1 if x>-2 else 0),y-3,5,4,4,4,hair,strand=True); box('body',x+(-1.5 if x<-2 else 1.5 if x>-2 else 0.5),y-4.5,5.5,3,2,3,white)
    if race=='bunny': box('body',-1.5,9,2.25,3,3,2.5,white,grain=0.1)
    if race=='dragon':
        for x,y,z,w,h,d in((-2,9,2,4,4,4),(-1.5,12,5,3,3,4),(-1,14,8,2,2,4),(-2,14.5,11,4,1,3)): box('body',x,y,z,w,h,d,sh(hair,0.8))
    if race in('demon','dragon','angel','fairy'):
        wc={'demon':sh(cloths[0],1.1),'dragon':sh(hair,0.7),'angel':(250,250,255),'fairy':(196,244,255)}[race]
        shapes={'demon':((2,0,5,1.5),(6,-6,1.5,9),(7.5,-4,3,8),(10.5,-3,3,5),(13.5,-2,1.5,3)),
                'angel':((2,-2,4,5),(5,-5,4,9),(8,-7,3,10),(10.5,-5,3,12),(13,-2,2,8)),
                'fairy':((2,-5,4,6),(5,-8,4,7),(2,2,3,4),(4,4,3,5))}
        for x,y,w,h in shapes['demon' if race=='dragon' else race]:
            for s in(-1,1): box('body',x if s>0 else -x-w,y,3.5+x*0.12,w,h,0.5,wc,grain=0.02 if race=='fairy' else 0.07,strand=race=='angel')
    # ---- руки и ноги ----
    aw=(2.75 if fem else 4.25 if race=='orc' else 3.25)
    for g,s in(('right_arm',-1),('left_arm',1)):
        x=(bw/2) if s>0 else -bw/2-aw
        sleeve=sk if skin_body or (orc and look in(4,6)) else (white if fem and look in(1,2) else main)
        box(g,x,0.75,-1.5,aw,4,3,sleeve)
        if fem and look in(0,2,7): box(g,x-0.25,4,-2,aw+0.5,4,4,white if look!=7 else main,trim=trim)
        else: box(g,x,4.5,-1.5,aw,3.5,3,sleeve)
        if race=='orc' and not fem:
            box(g,x-0.25,7.5,-2.25,aw+0.5,4,4.5,leather,trim=iron); box(g,x,11.25,-2,aw,3,4,sk)
        else:
            box(g,x+0.125,7.75,-1.5,aw-0.25,3.75,3,leather,trim=gold); box(g,x+0.25,11.25,-1.25,aw-0.5,1.75,2.5,sk)
        if scar and skin_body and s<0: box(g,x+0.75,2,-1.75,0.5,3,0.25,sh(sk,0.6))
        big = look==6 or (look in(3,7) and s>0) or (look==4 and s<0)
        if big:
            m=iron if look!=7 else gold
            box(g,x-0.5 if s<0 else x-0.75,-0.75,-2.75,aw+1.25,3.25,5.5,m,trim=gold)
            box(g,x if s<0 else x-0.25,-1.75,-2,aw+0.25,1.25,4,m)
            if race in('orc','demon','dragon'):
                for z in(-1.5,1): box(g,x+aw/2-0.5,-3.75,z,1,2,1,bone); box(g,x+aw/2-0.25,-4.75,z+0.25,0.5,1,0.5,bone)
        elif fem and look in(0,2,7): box(g,x-0.25,0.25,-2,aw+0.5,1.75,4,trim)
    # оружие в руках
    hx=-bw/2-aw
    if look==6:                                   # копьё стража
        box('right_arm',hx-0.5,-9,-2.25,0.75,31,0.75,wood); box('right_arm',hx-1,-11,-2.25,1.75,2.5,0.75,silver); box('right_arm',hx-0.5,-13,-2.25,0.75,2,0.75,silver); box('right_arm',hx-1.25,-8.75,-2.5,2.25,1,1.25,red)
    elif look==3:                                 # топор или меч
        if orc or race=='dwarf':
            box('right_arm',hx+0.5,3,-3.5,1,18,1,wood); box('right_arm',hx-3,3.25,-3.5,3.5,6,0.75,iron); box('right_arm',hx-4,2.25,-3.5,1,8,0.75,silver); box('right_arm',hx+1.5,4.5,-3.5,2,3,0.75,iron)
        else:
            box('right_arm',hx+0.5,10,-3.25,1,4,1,leather); box('right_arm',hx-1,14,-3.5,4,1,1.5,gold); box('right_arm',hx+0.25,15,-3,1.5,9,0.5,silver); box('right_arm',hx+0.5,24,-3,1,1,0.5,silver)
    elif look in(1,4) and race not in('angel','demon','dragon','fairy','kitsune'):   # лук
        for dx,dy,h in((0,0,2.5),(0.75,2.25,3),(1.5,5,3.5),(2,8.25,4.5),(1.5,12.5,3.5),(0.75,15.75,3),(0,18.5,2.5)):
            box('right_arm',hx-dx,dy+1,-3.25,1,h,1,wood)
        box('right_arm',hx+0.25,2,-3,0.25,19,0.25,white)
    elif look==5 or (look==2 and race in('highelf','human','vampire','demon','fairy')):   # посох
        box('right_arm',hx-0.25,-3,-2.75,0.75,24,0.75,wood); box('right_arm',hx-1,-6,-3.25,2.25,2.25,1.75,gem if v!=1 else (220,90,220)); box('right_arm',hx-1.5,-4,-3,3.25,1,1.25,gold)
    pants=sh(second,0.6)
    for g,x in(('right_leg',-3.25),('left_leg',0.25)):
        legc=sk if fem and look==1 else pants
        box(g,x,11.75,-1.5,3,6,3,legc)
        tall=4 if look==1 else 0
        box(g,x-0.25,17.5-tall,-1.75,3.5,4.75+tall,3.5,boot); box(g,x-0.5,17.25-tall,-2,4,1.25,4,leather,trim=silver)
        box(g,x-0.25,22,-2.75,3.5,2,4.75,dark if not armor else iron)
        if armor: box(g,x-0.25,15.5,-2.25,3.5,2.5,1,iron,trim=gold)
    # ---- жестокие детали орков, гоблинов и драконидов ----
    brutal = look>=3
    if race=='orc' and brutal and not fem:
        for s in(-1,1):
            x=bw/2+0.5 if s>0 else -bw/2-3.5
            for dx,h in((0,3),(1.25,4),(2.5,2.5)): box('left_arm' if s>0 else 'right_arm',x+dx,-1.75-h,-0.5,0.75,h,0.75,bone)
        for n,x in enumerate((-3.5,-1.25,1,3)): box('body',x,3+(n%2),-4,1.5,1.75,0.75,bone,face=lambda i,j:dark if j==2 and i in(0,2) else None)
        for x,y in((-3.75,-6.5),(2.75,-6.5)): box('head',x,y,-4.25,1,4.5,0.25,red)
        box('head',-0.75,-2.5,-5.75,1.5,1.5,0.5,gold)
        for y in(1,4,7): box('body',-0.5,y,2.75,1,1.5,1.5,bone)
    if race=='goblin':
        box('head',-0.75,-4.5,-6.5,1.5,1.75,2.5,sh(sk,0.9)); box('head',-0.5,-3,-6.75,1,1,0.75,sh(sk,0.8))
        if brutal:
            box('head',-4.5,-9,-4.5,9,1.5,9,(96,30,30),grain=0.15); box('head',-1,-8,4.5,2,5,0.75,(96,30,30))
            box('body',-3,1,2.25,6,7,3.5,(128,100,62),grain=0.2); box('body',-1.5,-0.5,3,3,1.75,2,leather)
            hk=-bw/2-aw
            box('right_arm',hk+0.75,11,-3.5,0.75,3,0.75,dark); box('right_arm',hk+0.25,14,-3.75,1.75,0.75,1.25,iron); box('right_arm',hk+0.5,14.75,-3.5,1.25,5,0.5,(170,170,176),face=lambda i,j:red if j>6 else None)
    if race=='dragon':
        scale=sh(hair,0.85); claw=(236,228,206)
        if brutal:
            box('head',-2.5,-4.5,-7,5,2.5,3.25,scale,grain=0.18); box('head',-2.25,-2,-6.75,4.5,1.25,3,sh(scale,0.7),grain=0.18)
            for x in(-2,-0.75,0.5,1.5): box('head',x,-2.25,-7,0.5,0.75,0.5,claw)
            for x in(-1.75,1): box('head',x,-4.75,-7.25,0.75,0.5,0.25,dark)
            for x in(-4.75,3.75): box('head',x,-6.5,-4.75,1,1.25,5,scale,grain=0.18)
        for y,h in((0.5,2.5),(3.5,2),(6.5,1.75)): box('body',-0.5,y,2.75,1,h,2.5,claw)
        for g,s in(('right_arm',-1),('left_arm',1)):
            x=bw/2 if s>0 else -bw/2-aw
            box(g,x-0.25,9.5,-2,aw+0.5,3.75,4,scale,grain=0.2)
            for k in range(3): box(g,x+k*(aw-0.5)/2,13,-2.25,0.5,1.75,0.5,claw)
        for g,x in(('right_leg',-3.25),('left_leg',0.25)):
            box(g,x-0.5,21,-2.75,4,3,5,scale,grain=0.2)
            for k in range(3): box(g,x-0.25+k*1.5,22.75,-4,0.5,1.25,1.5,claw)
    # ---- раны (в игре появляются после ударов) ----
    blood=(132,14,18); hk=-bw/2-aw
    def cut(g,x,y,z):
        box(g,x,y,z,0.5,2.5,0.25,blood); box(g,x+0.5,y+1,z,1,0.75,0.25,(176,26,28)); box(g,x+0.25,y+2.5,z,0.25,2,0.25,blood)
    cut('wound_r',hk+0.75,4.5,-2.5); cut('wound_l',bw/2+0.75,2,-2.5)
    cut('wound_b',-2.5,3,-4.25); cut('wound_b',1,6,-4.25)
    return B

def footprint(b):
    w,h,d=b[4],b[5],b[6]
    return math.ceil(2*(w+d)), math.ceil(d+h)
def faces(u,v,w,h,d):
    return {'front':(u+d,v+d,w,h),'back':(u+2*d+w,v+d,w,h),'xn':(u,v+d,d,h),'xp':(u+d+w,v+d,d,h),'top':(u+d,v,w,d),'bot':(u+d+w,v,w,d)}

def pack(B):
    pos=[None]*len(B); x=y=row=0
    for i in sorted(range(len(B)),key=lambda i:-footprint(B[i])[1]):
        w,h=footprint(B[i])
        if x+w>ATLAS: x=0; y+=row; row=0
        pos[i]=(x,y); x+=w; row=max(row,h)
    H=64
    while H<y+row: H*=2
    return pos,H

def paint(B,pos,H,seed):
    rng=random.Random(seed)
    im=Image.new('RGBA',(ATLAS*K,H*K),(0,0,0,0)); dr=ImageDraw.Draw(im)
    for b,(u,v) in zip(B,pos):
        g,x,y,z,w,h,d,c,trim,face,grain,strand=b
        for name,(fu,fv,fw,fh) in faces(u,v,w,h,d).items():
            X,Y,WW,HH=round(fu*K),round(fv*K),round(fw*K),round(fh*K)
            nx,ny=max(1,math.ceil(WW/2)),max(1,math.ceil(HH/2))   # «пиксель» рисунка = 2x2 точки
            cols=[rng.uniform(0.86,1.12) for _ in range(nx)]
            side=name not in('top','bot')
            for i in range(nx):
                for j in range(ny):
                    col=c; k=1.07-0.2*j/max(1,ny-1)
                    k*=cols[i] if strand else rng.uniform(1-grain,1+grain)
                    if side and nx>3 and ny>3 and i in(0,nx-1): k*=0.86
                    if side and ny>3 and j==ny-1: k*=0.82
                    if trim and side and j>=ny-2: col=trim
                    if face and name=='front':
                        p=face(i,j)
                        if p: col=p; k=1
                    dr.rectangle([X+i*2,Y+j*2,min(X+WW,X+i*2+2)-1,min(Y+HH,Y+j*2+2)-1],fill=sh(col,k)+(255,))
    return im

def render(B,pos,tex,yaw=0.45,pitch=0.2,S=8):
    cy,sy,cp,sp=math.cos(yaw),math.sin(yaw),math.cos(pitch),math.sin(pitch)
    def pr(x,y,z):
        y-=10; x,z=x*cy+z*sy,-x*sy+z*cy; y,z=y*cp-z*sp,y*sp+z*cp
        return x,y,z
    Q=[]
    for b,(u,v) in zip(B,pos):
        if b[0].startswith('wound'): continue
        g,x,y,z,w,h,d=b[:7]; px,py,pz=PIVOT[g]; x+=px; y+=py; z+=pz
        pts={'front':lambda a,c:(x+a*w,y+c*h,z),'back':lambda a,c:(x+w-a*w,y+c*h,z+d),'xn':lambda a,c:(x,y+c*h,z+d-a*d),
             'xp':lambda a,c:(x+w,y+c*h,z+a*d),'top':lambda a,c:(x+a*w,y,z+d-c*d),'bot':lambda a,c:(x+a*w,y+h,z+c*d)}
        light={'front':1.0,'back':0.7,'xn':0.74,'xp':0.74,'top':1.12,'bot':0.55}
        for name,(fu,fv,fw,fh) in faces(u,v,w,h,d).items():
            nx,ny=max(1,math.ceil(fw*2)),max(1,math.ceil(fh*2))
            for i in range(nx):
                for j in range(ny):
                    c=tex.getpixel((min(tex.width-1,int((fu+(i+0.5)*fw/nx)*K)),min(tex.height-1,int((fv+(j+0.5)*fh/ny)*K))))
                    qd=[pr(*pts[name]((i+a)/nx,(j+e)/ny)) for a,e in((0,0),(1,0),(1,1),(0,1))]
                    Q.append((sum(p[2] for p in qd)/4,[(p[0],p[1]) for p in qd],sh(c[:3],light[name])))
    W,Hh=36,46
    im=Image.new('RGBA',(W*S*2,Hh*S*2),(0,0,0,0)); dr=ImageDraw.Draw(im)
    for _,qd,col in sorted(Q,key=lambda t:-t[0]):
        dr.polygon([((W/2+a)*S*2,(b+29)*S*2) for a,b in qd],fill=col+(255,))
    return im.resize((W*S,Hh*S),Image.LANCZOS)

models={}
os.makedirs(RES+'textures/entity',exist_ok=True)
for f in os.listdir(RES+'textures/entity'): os.remove(RES+'textures/entity/'+f)
for race in RACES:
    for look in range(8):
        key=f'{race}_{look}'
        B=build(race,look); pos,H=pack(B)
        paint(B,pos,H,zlib.crc32(key.encode())).save(RES+f'textures/entity/{key}.png')
        parts={g:[] for g in PIVOT}
        for b,(u,v) in zip(B,pos): parts[b[0]].append([u,v,*b[1:7]])
        models[key]={'w':ATLAS,'h':H,'parts':parts}
        E=build(race,look,True); assert pack(E)==(pos,H)
        paint(E,pos,H,zlib.crc32(key.encode())).save(RES+f'textures/entity/{key}_e.png')
json.dump(models,open(RES+'models.json','w'),separators=(',',':'))

font=ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf',22)
def sheet(items,cols,out):
    cw,ch=36*8,46*8+40; rows=(len(items)+cols-1)//cols
    s=Image.new('RGB',(cols*cw,rows*ch),(214,218,228)); d=ImageDraw.Draw(s)
    for i,(label,race,look) in enumerate(items):
        key=f'{race}_{look}'; B=build(race,look); pos,H=pack(B)
        m=render(B,pos,Image.open(RES+f'textures/entity/{key}.png'))
        x,y=(i%cols)*cw,(i//cols)*ch; s.paste(m,(x,y),m); d.text((x+cw//2,y+ch-22),label,font=font,fill=(30,30,40),anchor='mm')
    s.save(out)
sheet([('Орк-берсерк','orc',3),('Вождь орков','orc',7),('Гоблин-головорез','goblin',3),('Гоблин-вор','goblin',4),
       ('Драконид-воин','dragon',3),('Страж-драконид','dragon',6),('Владыка драконов','dragon',7),('Гоблинша','goblin',1)],4,'/home/claude/brutal.png')

# сравнение размеров в одном масштабе (как в игре)
H={'orc':1.18,'elf':1.08}
SIZE={7:1.22,6:1.13,3:1.08,4:1.0,5:1.0,0:0.93,1:0.93,2:0.93}
items=[('Вождь','orc',7),('Страж','orc',6),('Воин','orc',3),('Орчиха','orc',0),('Эльфийка','elf',1),('Королева','elf',7)]
s=Image.new('RGB',(6*200,520),(214,218,228)); d=ImageDraw.Draw(s)
for i,(label,race,look) in enumerate(items):
    key=f'{race}_{look}'; B=build(race,look); pos,h=pack(B)
    m=render(B,pos,Image.open(RES+f'textures/entity/{key}.png'))
    k=H[race]*SIZE[look]*0.85
    m=m.resize((int(m.width*k),int(m.height*k)),Image.LANCZOS)
    s.paste(m,(i*200+100-m.width//2,int(470-344*k)),m)
    d.text((i*200+100,498),label,font=font,fill=(30,30,40),anchor='mm')
s.save('/home/claude/sizes.png')
