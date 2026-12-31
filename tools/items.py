import json, os
from PIL import Image, ImageDraw, ImageFont
A='src/main/resources/assets/dndmod/'
for d in('textures/item','models/item','lang'): os.makedirs(A+d,exist_ok=True)
STAFF={'fire_staff':('Посох пламени',(255,110,30),(255,220,80)),'ice_staff':('Посох льда',(90,190,255),(225,250,255)),
 'storm_staff':('Посох молний',(250,220,40),(255,255,200)),'life_staff':('Посох жизни',(70,200,100),(255,150,180)),
 'wind_staff':('Посох ветра',(170,220,220),(255,255,255)),'shadow_staff':('Посох теней',(120,60,190),(220,130,255))}
SWORD={'orc_cleaver':('Орочий тесак',(120,122,134),(190,40,35)),'dragon_blade':('Клинок дракона',(200,45,35),(255,200,70))}
names={}; icons=[]
def dk(c,k=0.55): return tuple(int(v*k) for v in c)+(255,)
for key,(title,a,b) in {**STAFF,**SWORD}.items():
    im=Image.new('RGBA',(32,32),(0,0,0,0)); d=ImageDraw.Draw(im)
    if key in STAFF:
        d.line([(4,28),(21,11)],fill=(92,58,34,255),width=3); d.line([(5,26),(20,11)],fill=(150,104,60,255),width=1)
        d.line([(3,29),(6,26)],fill=(230,190,80,255),width=3)
        d.arc([16,2,30,16],20,250,fill=(236,192,80,255),width=2)
        d.polygon([(23,3),(28,9),(23,15),(18,9)],fill=a+(255,),outline=dk(a))
        d.polygon([(23,5),(25,9),(22,9)],fill=b+(255,))
        for x,y in((29,2),(15,4),(29,17)): d.point([(x,y),(x+1,y)],fill=b+(255,))
    else:
        if key=='orc_cleaver':
            d.polygon([(10,18),(22,4),(30,3),(29,12),(26,11),(25,16),(22,15),(16,23)],fill=a+(255,),outline=dk(a))
        else:
            d.polygon([(10,19),(25,3),(30,2),(29,8),(14,23)],fill=a+(255,),outline=dk(a))
            for x,y in((15,11),(20,6),(23,16),(28,11)): d.polygon([(x,y),(x+2,y-3),(x+2,y+1)],fill=b+(255,))
        d.line([(13,19),(27,5)],fill=b+(255,),width=1)
        d.line([(3,29),(12,20)],fill=(84,52,32,255),width=4); d.line([(8,16),(17,25)],fill=(236,192,80,255),width=3)
        d.ellipse([1,27,5,31],fill=b+(255,))
    im.save(A+f'textures/item/{key}.png')
    json.dump({'parent':'minecraft:item/handheld','textures':{'layer0':f'dndmod:item/{key}'}},open(A+f'models/item/{key}.json','w'))
    names['item.dndmod.'+key]=title; icons.append((title,im))
for l in('ru_ru','en_us'): json.dump(names,open(A+f'lang/{l}.json','w'),ensure_ascii=False)
font=ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf',20)
s=Image.new('RGB',(1000,500),(214,218,228)); d=ImageDraw.Draw(s)
for i,(t,im) in enumerate(icons):
    x,y=(i%4)*250,(i//4)*250; big=im.resize((192,192),Image.NEAREST)
    s.paste(big,(x+29,y+10),big); d.text((x+125,y+225),t,font=font,fill=(30,30,40),anchor='mm')
s.save('/tmp/weapons.png')

# монеты и зелья
extra={}; pics=[]
def save(key,title,im):
    im.save(A+f'textures/item/{key}.png')
    json.dump({'parent':'minecraft:item/generated','textures':{'layer0':f'dndmod:item/{key}'}},open(A+f'models/item/{key}.json','w'))
    extra['item.dndmod.'+key]=title; pics.append((title,im))
for key,title,c in(('silver_coin','Серебряная крона',(200,210,226)),('gold_coin','Золотая крона',(246,196,60))):
    im=Image.new('RGBA',(32,32),(0,0,0,0)); d=ImageDraw.Draw(im)
    d.ellipse([3,3,29,29],fill=c+(255,),outline=dk(c),width=2); d.ellipse([8,8,24,24],outline=dk(c,0.75),width=1)
    d.polygon([(9,21),(9,11),(13,16),(16,9),(19,16),(23,11),(23,21)],fill=dk(c,0.6)); d.arc([5,5,27,27],180,260,fill=(255,255,255,255),width=2)
    save(key,title,im)
for key,title,c in(('potion_health','Зелье лечения',(230,40,70)),('potion_strength','Зелье силы',(240,130,30)),('potion_speed','Зелье скорости',(80,200,250)),
        ('potion_stone','Зелье каменной кожи',(150,150,166)),('potion_night','Зелье кошачьего глаза',(120,80,220)),('potion_antidote','Противоядие',(90,200,90))):
    im=Image.new('RGBA',(32,32),(0,0,0,0)); d=ImageDraw.Draw(im)
    d.ellipse([6,11,26,30],fill=(214,236,244,255),outline=(70,90,110,255),width=2); d.chord([8,13,24,28],0,180,fill=c+(255,)); d.rectangle([8,19,24,21],fill=c+(255,))
    d.rectangle([13,5,19,13],fill=(214,236,244,255),outline=(70,90,110,255)); d.rectangle([12,2,20,6],fill=(150,104,60,255),outline=(80,50,30,255))
    d.line([(10,17),(11,23)],fill=(255,255,255,255),width=2); d.point([(19,23),(16,25),(21,20)],fill=(255,255,255,255))
    save(key,title,im)
for l in('ru_ru','en_us'):
    all_=json.load(open(A+f'lang/{l}.json')); all_.update(extra); json.dump(all_,open(A+f'lang/{l}.json','w'),ensure_ascii=False)
s=Image.new('RGB',(1000,500),(214,218,228)); d=ImageDraw.Draw(s)
for i,(t,im) in enumerate(pics):
    x,y=(i%4)*250,(i//4)*250; big=im.resize((192,192),Image.NEAREST); s.paste(big,(x+29,y+10),big); d.text((x+125,y+225),t,font=font,fill=(30,30,40),anchor='mm')
s.save('/tmp/coins.png')

# новые мечи, посохи, книги, свиток и круг призыва
new={}
def put(key,title,im,parent='generated'):
    im.save(A+f'textures/item/{key}.png')
    json.dump({'parent':f'minecraft:item/{parent}','textures':{'layer0':f'dndmod:item/{key}'}},open(A+f'models/item/{key}.json','w'))
    new['item.dndmod.'+key]=title
def blank(): im=Image.new('RGBA',(32,32),(0,0,0,0)); return im,ImageDraw.Draw(im)
for key,title,blade,gem in(('steel_sword','Стальной клинок',(196,206,220),(70,110,220)),('mithril_sword','Мифриловый меч',(150,236,240),(250,250,255)),('obsidian_sword','Обсидиановый двуручник',(64,42,92),(196,90,255))):
    im,d=blank(); wide=key=='obsidian_sword'
    d.polygon([(10,19),(26,3),(30,2),(29,7),(14,23)] if not wide else [(8,18),(22,4),(30,1),(31,11),(16,25)],fill=blade+(255,),outline=dk(blade))
    d.line([(13,19),(27,5)],fill=gem+(255,),width=1)
    d.line([(3,29),(12,20)],fill=(70,44,30,255),width=4); d.line([(7,15),(18,26)],fill=(236,192,80,255),width=3); d.ellipse([1,27,5,31],fill=gem+(255,))
    put(key,title,im,'handheld')
for key,title,a,b in(('earth_staff','Посох камня',(150,110,70),(120,170,80)),('light_staff','Посох света',(255,236,150),(255,255,255)),
        ('blood_staff','Кровавый посох',(170,10,30),(255,90,100)),('poison_staff','Посох яда',(110,190,40),(200,255,90)),('meteor_staff','Посох метеора',(255,80,20),(255,230,90))):
    im,d=blank()
    d.line([(4,28),(21,11)],fill=(92,58,34,255),width=3); d.line([(3,29),(6,26)],fill=(230,190,80,255),width=3)
    d.arc([16,2,30,16],20,250,fill=(236,192,80,255),width=2)
    d.polygon([(23,3),(28,9),(23,15),(18,9)],fill=a+(255,),outline=dk(a)); d.polygon([(23,5),(25,9),(22,9)],fill=b+(255,))
    put(key,title,im,'handheld')
for spell,title,c in(('fire','Пламя',(216,80,30)),('ice','Ледяная буря',(90,170,230)),('lightning','Молния',(230,196,40)),('heal','Исцеление',(60,170,90)),
        ('wind','Порыв ветра',(130,190,190)),('shadow','Теневой рывок',(100,50,160)),('earth','Каменные шипы',(130,96,60)),('light','Святой свет',(236,214,130)),
        ('blood','Кровавая жатва',(150,20,36)),('poison','Ядовитое облако',(90,150,40)),('meteor','Метеор',(200,56,20))):
    im,d=blank()
    d.rectangle([7,3,26,28],fill=c+(255,),outline=dk(c),width=2); d.rectangle([4,3,8,28],fill=dk(c,0.65)); d.rectangle([10,28,26,30],fill=(240,230,200,255))
    d.ellipse([12,9,22,19],outline=(250,226,130,255),width=2); d.polygon([(17,10),(20,16),(14,16)],fill=(255,255,255,255))
    for x,y in((10,5),(23,5),(10,24),(23,24)): d.rectangle([x,y,x+1,y+1],fill=(250,226,130,255))
    put('book_'+spell,'Книга: '+title,im)
im,d=blank()
d.rectangle([7,6,25,26],fill=(238,222,180,255),outline=(150,120,80,255)); d.rectangle([5,4,27,8],fill=(196,160,110,255),outline=(110,80,50,255)); d.rectangle([5,24,27,28],fill=(196,160,110,255),outline=(110,80,50,255))
d.ellipse([11,11,21,21],outline=(180,30,40,255),width=2); d.line([(16,11),(16,21)],fill=(180,30,40,255)); d.line([(11,16),(21,16)],fill=(180,30,40,255))
put('contract_scroll','Свиток контракта',im)
# круг призыва: плоский блок
os.makedirs(A+'textures/block',exist_ok=True); os.makedirs(A+'models/block',exist_ok=True); os.makedirs(A+'blockstates',exist_ok=True)
import math
S=64; c=Image.new('RGBA',(S,S),(0,0,0,0)); d=ImageDraw.Draw(c)
for r,w,col in((31,3,(196,90,255)),(24,1,(255,200,255)),(12,2,(120,220,255))): d.ellipse([S/2-r,S/2-r,S/2+r-1,S/2+r-1],outline=col+(255,),width=w)
pts=[(S/2+28*math.cos(-math.pi/2+i*4*math.pi/5),S/2+28*math.sin(-math.pi/2+i*4*math.pi/5)) for i in range(5)]
d.line(pts+[pts[0]],fill=(236,130,255,255),width=2)
for i in range(16):
    a=i*math.pi/8; x,y=S/2+27*math.cos(a),S/2+27*math.sin(a); d.rectangle([x-1,y-1,x+1,y+1],fill=(255,236,150,255))
c.save(A+'textures/block/summon_circle.png')
json.dump({'parent':'minecraft:block/carpet','render_type':'minecraft:cutout','textures':{'wool':'dndmod:block/summon_circle'}},open(A+'models/block/summon_circle.json','w'))
json.dump({'variants':{'':{'model':'dndmod:block/summon_circle'}}},open(A+'blockstates/summon_circle.json','w'))
json.dump({'parent':'minecraft:item/generated','textures':{'layer0':'dndmod:block/summon_circle'}},open(A+'models/item/summon_circle.json','w'))
new['block.dndmod.summon_circle']='Круг призыва'
for l in('ru_ru','en_us'):
    all_=json.load(open(A+f'lang/{l}.json')); all_.update(new); json.dump(all_,open(A+f'lang/{l}.json','w'),ensure_ascii=False)
