# Настенное оружие: пиксельные текстуры 32x32, модели и названия
import json
from PIL import Image, ImageDraw
A='src/main/resources/assets/dndmod/'
STEEL=(214,222,232,255); DARK=(92,100,116,255); WOOD=(128,86,48,255); DW=(74,48,28,255); GOLD=(240,190,60,255); RED=(170,36,48,255); BLUE=(40,62,150,255)
def canvas():
    im=Image.new('RGBA',(32,32),(0,0,0,0)); return im,ImageDraw.Draw(im)
def sword(d,a,b,grip):
    d.line([a,b],fill=DARK,width=4); d.line([a,b],fill=STEEL,width=2)
    d.line([(a[0]-grip*3,a[1]-3),(a[0]+grip*3,a[1]+3)],fill=GOLD,width=2)
    d.line([a,(a[0]-grip*5,a[1]+5)],fill=DW,width=3); d.point((a[0]-grip*6,a[1]+6),fill=GOLD)
def swords():
    im,d=canvas(); sword(d,(8,23),(28,3),1); sword(d,(23,23),(3,3),-1); return im
def axes():
    im,d=canvas()
    for s in(1,-1):
        x=lambda v:16+s*v
        d.line([(x(-11),29),(x(9),5)],fill=WOOD,width=3)
        d.polygon([(x(6),3),(x(14),3),(x(15),13),(x(10),14),(x(9),8)],fill=STEEL,outline=DARK)
    return im
def spears():
    im,d=canvas()
    d.rectangle([2,22,29,24],fill=DW)
    for x in(7,16,25):
        d.line([(x,8),(x,31)],fill=WOOD,width=2); d.polygon([(x,0),(x+3,6),(x,9),(x-3,6)],fill=STEEL,outline=DARK)
    return im
def bow():
    im,d=canvas()
    d.arc([0,2,24,30],-75,75,fill=WOOD,width=3); d.line([(15,3),(15,29)],fill=STEEL)
    d.line([(5,16),(29,16)],fill=DW,width=2); d.polygon([(31,16),(26,13),(26,19)],fill=STEEL)
    d.polygon([(5,16),(1,12),(7,14),(7,18),(1,20)],fill=RED)
    return im
def shield():
    im,d=canvas(); sword(d,(7,25),(29,3),1); sword(d,(24,25),(2,3),-1)
    d.polygon([(8,8),(24,8),(24,18),(16,27),(8,18)],fill=BLUE,outline=GOLD)
    d.polygon([(16,11),(18,15),(22,16),(18,18),(16,23),(14,18),(10,16),(14,15)],fill=GOLD)
    return im
W=[('wall_swords',swords,'Скрещённые мечи'),('wall_axes',axes,'Секиры на стене'),('wall_spears',spears,'Стойка с копьями'),('wall_bow',bow,'Лук на стене'),('wall_shield',shield,'Щит с мечами')]
names={}
for n,f,title in W:
    f().save(A+f'textures/block/{n}.png')
    json.dump({'render_type':'minecraft:cutout','textures':{'p':f'dndmod:block/{n}','particle':'minecraft:block/iron_block'},
        'elements':[{'from':[0,0,15],'to':[16,16,15.8],'faces':{'north':{'texture':'#p','uv':[0,0,16,16]}}}]},open(A+f'models/block/{n}.json','w'))
    json.dump({'variants':{f'facing={d}':{'model':f'dndmod:block/{n}','y':y} for d,y in(('north',0),('east',90),('south',180),('west',270))}},open(A+f'blockstates/{n}.json','w'))
    json.dump({'parent':'minecraft:item/generated','textures':{'layer0':f'dndmod:block/{n}'}},open(A+f'models/item/{n}.json','w'))
    json.dump({'type':'minecraft:block','pools':[{'rolls':1,'entries':[{'type':'minecraft:item','name':f'dndmod:{n}'}]}]},open(f'src/main/resources/data/dndmod/loot_table/blocks/{n}.json','w'))
    names['block.dndmod.'+n]=title
for l in('ru_ru','en_us'):
    j=json.load(open(A+f'lang/{l}.json')); j.update(names); json.dump(j,open(A+f'lang/{l}.json','w'),ensure_ascii=False)
