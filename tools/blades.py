# Катаны: текстуры, модели и названия
import json
from PIL import Image
A='src/main/resources/assets/dndmod/'
B=[('blade_moon','Клинок лунной тени',(190,150,255),(40,30,80)),('blade_thunder','Клинок грозового шага',(255,226,80),(60,56,30)),
   ('blade_flame','Клинок алого пламени',(255,96,48),(70,20,20)),('blade_water','Клинок тихого течения',(80,170,255),(20,40,80))]
lang={}
for n,title,c,grip in B:
    im=Image.new('RGBA',(32,32),(0,0,0,0)); px=im.load()
    def dot(x,y,col):
        if 0<=x<32 and 0<=y<32: px[x,y]=col+(255,)
    for i in range(22):                      # изогнутое лезвие из нижнего левого угла вверх
        x=10+i; y=21-i+int((i/21)**2*-1+(i*(21-i))/55)
        dot(x,y,(236,240,248)); dot(x,y+1,c); dot(x-1,y,(150,158,176)); dot(x+1,y+1,tuple(v//2 for v in c))
    for k in range(-3,4): dot(9+k,22+k,(232,190,70)); dot(10+k,22+k,(160,120,40))
    for i in range(8):
        dot(8-i,23+i,grip); dot(9-i,23+i,c if i%2==0 else grip); dot(8-i,22+i,(30,30,36))
    dot(0,31,(232,190,70)); dot(1,31,(232,190,70))
    im.save(A+f'textures/item/{n}.png')
    json.dump({'parent':'minecraft:item/handheld','textures':{'layer0':f'dndmod:item/{n}'}},open(A+f'models/item/{n}.json','w'))
    lang['item.dndmod.'+n]=title
for l in ('ru_ru','en_us'):
    j=json.load(open(A+f'lang/{l}.json')); j.update(lang); json.dump(j,open(A+f'lang/{l}.json','w'),ensure_ascii=False)
