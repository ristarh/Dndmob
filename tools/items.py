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
s.save('/home/claude/weapons.png')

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
s.save('/home/claude/coins_potions.png')
