# Трон, гербы и знамя королевства
import json, os, math
from PIL import Image, ImageDraw
A='src/main/resources/assets/dndmod/'
for d in('textures/block','models/block','models/item','blockstates'): os.makedirs(A+d,exist_ok=True)
S=64
def tex(n,im): im.save(A+f'textures/block/{n}.png')
def star(d,x,y,r,c,n=5):
    d.polygon([(x+(r if i%2==0 else r*.45)*math.sin(i*math.pi/n),y-(r if i%2==0 else r*.45)*math.cos(i*math.pi/n)) for i in range(2*n)],fill=c)
GOLD=(246,200,70,255); DG=(150,104,30,255)
def crown(d,x,y,w):
    d.polygon([(x-w,y+w*.55),(x-w,y-w*.45),(x-w*.5,y),(x,y-w*.75),(x+w*.5,y),(x+w,y-w*.45),(x+w,y+w*.55)],fill=GOLD,outline=DG)
    for i,c in((-1,(220,40,60,255)),(0,(60,140,240,255)),(1,(220,40,60,255))): d.ellipse([x+i*w*.55-2,y+w*.2-2,x+i*w*.55+2,y+w*.2+2],fill=c)
def shield(bg,kind):
    im=Image.new('RGBA',(S,S),(0,0,0,0)); d=ImageDraw.Draw(im)
    p=[(6,6),(58,6),(58,32),(50,48),(32,62),(14,48),(6,32)]
    d.polygon(p,fill=bg+(255,)); d.line(p+[p[0]],fill=GOLD,width=4); d.line(p+[p[0]],fill=DG,width=1)
    if kind=='asteria': crown(d,32,19,13); star(d,32,42,14,(255,255,255,255),8); star(d,32,42,7,GOLD,8)
    if kind=='dragon':
        d.polygon([(10,18),(26,28),(32,14),(38,28),(54,18),(46,40),(38,38),(32,54),(26,38),(18,40)],fill=GOLD,outline=DG)
        for x in(28,36): d.ellipse([x-2,28,x+2,32],fill=(200,20,40,255))
    if kind=='tree':
        d.rectangle([29,34,35,52],fill=GOLD)
        for x,y,r in((32,20,11),(22,30,9),(42,30,9)): d.ellipse([x-r,y-r,x+r,y+r],fill=(150,240,150,255),outline=GOLD)
    return im
EMB={'emblem_asteria':((30,52,140),'asteria','Герб Астерии'),'emblem_dragon':((140,22,34),'dragon','Герб дракона'),'emblem_tree':((24,100,62),'tree','Герб леса')}
names={}
def facing(n):
    json.dump({'variants':{f'facing={f}':{'model':f'dndmod:block/{n}','y':y} for f,y in(('north',0),('east',90),('south',180),('west',270))}},open(A+f'blockstates/{n}.json','w'))
def face(t,uv=(0,0,16,16)): return {'texture':t,'uv':list(uv)}
def box(a,b,t): return {'from':a,'to':b,'faces':{f:face(t) for f in('north','south','east','west','up','down')}}
def item(n,icon=None):
    json.dump({'parent':f'dndmod:block/{n}'} if icon is None else {'parent':'minecraft:item/generated','textures':{'layer0':icon}},open(A+f'models/item/{n}.json','w'))
for n,(bg,kind,title) in EMB.items():
    tex(n,shield(bg,kind))
    json.dump({'render_type':'minecraft:cutout','textures':{'p':f'dndmod:block/{n}','particle':'minecraft:block/gold_block'},
        'elements':[{'from':[-6,-6,15],'to':[22,22,15.9],'faces':{'north':face('#p')}}]},open(A+f'models/block/{n}.json','w'))
    facing(n); item(n,f'dndmod:block/{n}'); names['block.dndmod.'+n]=title
# знамя: полотнище с гербом, свисает на 2 блока
im=Image.new('RGBA',(32,S),(0,0,0,0)); d=ImageDraw.Draw(im)
d.polygon([(3,3),(28,3),(28,60),(16,50),(3,60)],fill=(36,58,150,255),outline=GOLD)
d.line([(6,6),(6,52)],fill=GOLD); d.line([(25,6),(25,52)],fill=GOLD)
crown(d,16,16,8); star(d,16,32,8,(255,255,255,255),8); star(d,16,32,4,GOLD,8)
d.rectangle([0,0,31,3],fill=DG); tex('royal_banner',im)
json.dump({'render_type':'minecraft:cutout','textures':{'p':'dndmod:block/royal_banner','particle':'minecraft:block/blue_wool'},
    'elements':[{'from':[0,-16,15],'to':[16,16,15.8],'faces':{'north':face('#p')}}]},open(A+'models/block/royal_banner.json','w'))
facing('royal_banner'); item('royal_banner','dndmod:block/royal_banner'); names['block.dndmod.royal_banner']='Королевское знамя'
# трон
el=[box([-4,0,0],[20,3,16],'#s'), box([-1,3,2],[17,8,13],'#g'), box([0,8,1],[16,10,12],'#r'),
    box([-4,3,1],[-1,13,14],'#g'), box([17,3,1],[20,13,14],'#g'), box([-5,13,0],[0,15,14],'#r'), box([16,13,0],[21,15,14],'#r'),
    box([-2,8,12],[18,28,15],'#g'), box([1,10,11],[15,25,12],'#r'), box([1,28,12],[15,30,15],'#g'), box([5,30,12],[11,32,15],'#g'),
    box([-3,28,12],[0,31,15],'#g'), box([16,28,12],[19,31,15],'#g'), box([6,26,11],[10,30,12],'#j')]
el.append({'from':[3,13,10.8],'to':[13,23,11],'faces':{'north':face('#e')}})
json.dump({'render_type':'minecraft:cutout','textures':{'s':'minecraft:block/polished_deepslate','g':'minecraft:block/gold_block','r':'minecraft:block/red_wool',
    'j':'minecraft:block/diamond_block','e':'dndmod:block/emblem_asteria','particle':'minecraft:block/gold_block'},'elements':el,
    'display':{'gui':{'rotation':[20,200,0],'translation':[0,-3,0],'scale':[0.4,0.4,0.4]}}},open(A+'models/block/royal_throne.json','w'))
facing('royal_throne'); item('royal_throne'); names['block.dndmod.royal_throne']='Королевский трон'
names['itemGroup.dndmod']='Королевство Астерия'
for l in('ru_ru','en_us'):
    j=json.load(open(A+f'lang/{l}.json')); j.update(names); json.dump(j,open(A+f'lang/{l}.json','w'),ensure_ascii=False)
os.makedirs('src/main/resources/data/dndmod/loot_table/blocks',exist_ok=True)
for n in list(EMB)+['royal_banner','royal_throne']:
    json.dump({'type':'minecraft:block','pools':[{'rolls':1,'entries':[{'type':'minecraft:item','name':f'dndmod:{n}'}]}]},open(f'src/main/resources/data/dndmod/loot_table/blocks/{n}.json','w'))
