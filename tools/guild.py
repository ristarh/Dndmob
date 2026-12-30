# Здание гильдии: пишет guild.json (его читает мод) и рисует схему тех же блоков.
import json
from PIL import Image, ImageDraw
B={}
def put(x,y,z,s): B[(x,y,z)]=s
def fill(x1,y1,z1,x2,y2,z2,s):
    for x in range(x1,x2+1):
        for y in range(y1,y2+1):
            for z in range(z1,z2+1): put(x,y,z,s)
X,Z=14,10
fill(-X-3,1,-Z-7,X+3,20,Z+3,'air'); fill(-X-3,-1,-Z-7,X+3,-1,Z+3,'dirt'); fill(-X-3,0,-Z-7,X+3,0,Z+3,'grass_block')
fill(-X,0,-Z,X,0,Z,'spruce_planks')
for x in range(-X,X+1):
    for z in range(-Z,Z+1):
        if abs(x)>=X-1 or abs(z)>=Z-1: put(x,0,z,'dark_oak_planks')
fill(-1,0,-Z-7,1,0,-Z-1,'polished_andesite'); fill(-1,1,-Z+1,1,1,Z-4,'red_carpet')
# стены: каменный цоколь и фахверк
for x in range(-X,X+1):
    for z in range(-Z,Z+1):
        if abs(x)!=X and abs(z)!=Z: continue
        along=x if abs(z)==Z else z
        post=(abs(x)==X and abs(z)==Z) or along%5==0
        for y in range(1,9):
            if post: s='dark_oak_log'
            elif y<=2: s='stone_bricks'
            elif y in(6,8): s='stripped_dark_oak_log[axis=%s]'%('x' if abs(z)==Z else 'z')
            else: s='stripped_birch_wood'
            put(x,y,z,s)
        # окна (кроме задней стены с картинами)
        if z!=Z and abs(along)%5 in(2,3):
            for y in(3,4,5): put(x,y,z,'glass_pane')
# вход
fill(-2,1,-Z,2,5,-Z,'stone_bricks'); fill(-1,1,-Z,1,4,-Z,'air'); put(-1,4,-Z,'stone_brick_stairs[facing=west,half=top]'); put(1,4,-Z,'stone_brick_stairs[facing=east,half=top]')
for x in(-3,3):
    put(x,5,-Z-1,'red_wall_banner[facing=north]'); put(x,1,-Z-1,'stone_brick_wall'); put(x,2,-Z-1,'lantern')
fill(-3,6,-Z-2,3,6,-Z-1,'dark_oak_slab')
# крыша
for i in range(0,Z+2):
    y=9+i; z=Z+1-i
    if z<0: break
    for x in range(-X-1,X+2):
        edge=abs(x)==X+1
        put(x,y,-z,'dark_oak_planks' if z==0 else ('dark_oak_stairs' if edge else 'deepslate_tile_stairs')+'[facing=south]')
        put(x,y,z,'dark_oak_planks' if z==0 else ('dark_oak_stairs' if edge else 'deepslate_tile_stairs')+'[facing=north]')
    for x in(-X,X): fill(x,y,-z+1,x,y,z-1,'stripped_birch_wood') if z>0 else None
for x in(-X,X):
    fill(x,11,-1,x,13,1,'yellow_stained_glass')
    fill(x,9,0,x,10,0,'dark_oak_log')
# камины-трубы
for x in(-10,10): fill(x,9,6,x,20,6,'bricks'); put(x,21,6,'campfire[lit=true]')
# стойка регистрации
for x in range(-5,6):
    put(x,1,5,'barrel[facing=up]' if abs(x)==5 else 'stripped_spruce_wood'); put(x,2,5,'dark_oak_slab')
put(-3,3,5,'lantern'); put(3,3,5,'flower_pot')
fill(-13,1,8,-12,3,9,'bookshelf'); fill(12,1,8,13,3,9,'bookshelf')
# столы и стулья
for tx in(-9,9):
    for tz in(-5,1):
        put(tx,1,tz,'spruce_fence'); put(tx,2,tz,'spruce_pressure_plate')
        put(tx-1,1,tz,'spruce_stairs[facing=west]'); put(tx+1,1,tz,'spruce_stairs[facing=east]')
        put(tx,1,tz-1,'spruce_stairs[facing=north]'); put(tx,1,tz+1,'spruce_stairs[facing=south]')
for x in(-13,13):
    for z in(-9,-8): put(x,1,z,'barrel[facing=up]')
    put(x,2,-9,'barrel[facing=up]'); put(x,1,4,'potted_azalea_bush')
    # очаг
    put(x,1,-2,'campfire[lit=true]'); put(x,1,-3,'bricks'); put(x,1,-1,'bricks'); fill(x,3,-3,x,3,-1,'brick_slab')
# люстры и фонари
fill(-13,8,0,13,8,0,'stripped_dark_oak_log[axis=x]')
for x in(-8,0,8):
    put(x,7,0,'chain'); put(x,6,0,'dark_oak_fence')
    for dx,dz in((1,0),(-1,0),(0,1),(0,-1)): put(x+dx,6,dz,'dark_oak_fence'); put(x+dx,5,dz,'lantern[hanging=true]')
for x in(-12,-4,4,12):
    for z in(-9,9): put(x,7,z,'lantern[hanging=true]'); put(x,8,z,'dark_oak_planks')
# сад
for x in range(-X,X+1):
    if abs(x)>3:
        put(x,1,-Z-1,['flowering_azalea_leaves[persistent=true]','poppy','cornflower','allium','oxeye_daisy'][abs(x)%5])
for x in(-X-2,-4,4,X+2):
    for y in(1,2,3): put(x,y,-Z-5,'dark_oak_fence')
    put(x,4,-Z-5,'lantern')
# крыши: двускатная (готова), крепость с зубцами, пагода
GABLE=dict(B)
def clear_roof():
    for k in [k for k in B if k[1]>=9]: B[k]='air'
clear_roof(); fill(-X,9,-Z,X,9,Z,'deepslate_tile_slab')
for x in range(-X,X+1):
    for z in range(-Z,Z+1):
        if abs(x)==X or abs(z)==Z:
            put(x,9,z,'stone_bricks')
            if (x+z)%2==0: put(x,10,z,'stone_bricks')
for x in(-X,X):
    for z in(-Z,Z):
        fill(x-1,1,z-1,x+1,13,z+1,'stone_bricks'); fill(x-1,14,z-1,x+1,14,z+1,'dark_oak_planks'); put(x,15,z,'lantern')
FORT=dict(B)
B.clear(); B.update(GABLE); clear_roof()
def tier(y,x,z):
    for k in range(3):
        for a in range(-x+k,x-k+1):
            put(a,y+k,-z+k,'deepslate_tile_stairs[facing=south]'); put(a,y+k,z-k,'deepslate_tile_stairs[facing=north]')
        for c in range(-z+k+1,z-k):
            put(-x+k,y+k,c,'deepslate_tile_stairs[facing=east]'); put(x-k,y+k,c,'deepslate_tile_stairs[facing=west]')
    fill(-x+3,y+2,-z+3,x-3,y+2,z-3,'dark_oak_planks')
    for a in(-x,x):
        for c in(-z,z): put(a,y+1,c,'dark_oak_stairs'); put(a,y-1,c,'lantern[hanging=true]')
tier(9,X+2,Z+2); fill(-8,12,-4,8,14,4,'stripped_birch_wood'); fill(-7,12,-3,7,14,3,'air')
for a in(-8,-4,0,4,8):
    for c in(-4,4): fill(a,12,c,a,14,c,'dark_oak_log')
tier(15,10,6); fill(0,18,0,0,21,0,'dark_oak_fence'); put(0,22,0,'lantern')
PAGODA=dict(B)
SHAPES={'gable':GABLE,'fort':FORT,'pagoda':PAGODA}

# материалы регионов: пол, тёмное дерево, бревно, стены, цоколь, крыша, ковёр
def pal(floor,plank,log,wall,base,roof,roofstairs,roofslab,carpet,shape,title):
    return {'shape':shape,'title':title,'swap':{'spruce_planks':floor,'dark_oak_planks':plank,'dark_oak_log':log,'stripped_dark_oak_log':log,
        'stripped_birch_wood':wall,'stone_bricks':base,'deepslate_tile_stairs':roofstairs,'deepslate_tile_slab':roofslab,'red_carpet':carpet}}
T=pal
REG={
 'human':T('spruce_planks','dark_oak_planks','dark_oak_log','stripped_birch_wood','stone_bricks','',  'deepslate_tile_stairs','deepslate_tile_slab','red_carpet','gable','Аркадия'),
 'elf':T('birch_planks','spruce_planks','oak_log','birch_planks','mossy_stone_bricks','','oak_stairs','oak_slab','lime_carpet','gable','Сильванор'),
 'highelf':T('smooth_quartz','prismarine_bricks','quartz_pillar','quartz_bricks','quartz_block','','dark_prismarine_stairs','dark_prismarine_slab','light_blue_carpet','pagoda','Элиарион'),
 'snowelf':T('spruce_planks','spruce_planks','stripped_spruce_log','snow_block','packed_ice','','prismarine_brick_stairs','prismarine_brick_slab','white_carpet','gable','Фростхейм'),
 'darkelf':T('deepslate_tiles','polished_blackstone','polished_basalt','deepslate_bricks','cobbled_deepslate','','purpur_stairs','purpur_slab','purple_carpet','fort','Нокстерра'),
 'dwarf':T('smooth_stone','polished_andesite','chiseled_stone_bricks','stone_bricks','cobblestone','','cut_copper_stairs','cut_copper_slab','orange_carpet','fort','Железный Пик'),
 'neko':T('spruce_planks','spruce_planks','stripped_spruce_log','sandstone','smooth_sandstone','','acacia_stairs','acacia_slab','orange_carpet','pagoda','Мяури'),
 'kitsune':T('cherry_planks','mangrove_planks','stripped_mangrove_log','white_concrete','stone_bricks','','nether_brick_stairs','nether_brick_slab','red_carpet','pagoda','Инари'),
 'wolf':T('spruce_planks','dark_oak_planks','spruce_log','spruce_planks','cobblestone','','dark_oak_stairs','dark_oak_slab','gray_carpet','gable','Фенрир'),
 'bunny':T('birch_planks','cherry_planks','cherry_log','white_terracotta','bricks','','cherry_stairs','cherry_slab','pink_carpet','gable','Морковный Холм'),
 'orc':T('coarse_dirt','spruce_planks','spruce_log','packed_mud','cobblestone','','spruce_stairs','spruce_slab','brown_carpet','fort','Гарх-Дум'),
 'goblin':T('packed_mud','oak_planks','oak_log','mud_bricks','mossy_cobblestone','','mud_brick_stairs','mud_brick_slab','green_carpet','fort','Гнилушка'),
 'demon':T('polished_blackstone','nether_bricks','obsidian','red_nether_bricks','polished_blackstone_bricks','','nether_brick_stairs','nether_brick_slab','black_carpet','fort','Бездна'),
 'vampire':T('dark_oak_planks','dark_oak_planks','stripped_dark_oak_log','polished_blackstone_bricks','blackstone','','nether_brick_stairs','nether_brick_slab','red_carpet','pagoda','Кармилла'),
 'dragon':T('blackstone','polished_basalt','basalt','red_terracotta','gilded_blackstone','','red_nether_brick_stairs','red_nether_brick_slab','yellow_carpet','pagoda','Игнарис'),
 'angel':T('white_concrete','gold_block','quartz_pillar','quartz_block','smooth_quartz','','quartz_stairs','quartz_slab','yellow_carpet','gable','Элизиум'),
 'fairy':T('moss_block','stripped_cherry_log','mushroom_stem','pink_terracotta','mossy_stone_bricks','','cherry_stairs','cherry_slab','magenta_carpet','pagoda','Люмиры'),
}
def themed(race):
    reg=REG[race]; out={}
    for k,v in SHAPES[reg['shape']].items():
        name,br,rest=v.partition('['); out[k]=reg['swap'].get(name,name)+br+rest
    return out
json.dump({'shapes':{n:[[x,y,z,s] for (x,y,z),s in sorted(S.items(),key=lambda t:(t[0][1],t[0][0],t[0][2]))] for n,S in SHAPES.items()},'regions':REG},
          open('src/main/resources/dndmod_guild.json','w'),separators=(',',':'),ensure_ascii=False)

# ---- схема (не скриншот из игры): изометрия, цвет на блок ----
COL={'grass_block':(108,160,74),'dirt':(120,86,60),'spruce_planks':(118,88,54),'dark_oak_planks':(70,46,28),'polished_andesite':(140,142,142),
'red_carpet':(176,38,38),'dark_oak_log':(60,42,26),'stone_bricks':(126,126,128),'stripped_birch_wood':(212,192,138),'stripped_dark_oak_log':(92,70,46),
'glass_pane':(160,212,232),'stone_brick_stairs':(126,126,128),'red_wall_banner':(190,34,40),'stone_brick_wall':(120,120,122),'lantern':(255,190,80),
'dark_oak_slab':(78,52,30),'dark_oak_stairs':(84,54,32),'deepslate_tile_stairs':(58,58,70),'yellow_stained_glass':(250,206,90),'bricks':(158,86,70),
'campfire':(255,130,40),'barrel':(128,94,56),'stripped_spruce_wood':(140,108,66),'flower_pot':(160,80,60),'bookshelf':(150,104,62),
'spruce_fence':(110,82,50),'spruce_pressure_plate':(150,116,72),'spruce_stairs':(132,100,62),'potted_azalea_bush':(90,150,70),'brick_slab':(150,80,66),
'chain':(70,74,90),'dark_oak_fence':(66,44,28),'flowering_azalea_leaves':(104,150,82),'poppy':(220,50,40),'cornflower':(80,110,220),'allium':(190,110,220),'oxeye_daisy':(240,240,226)}
def draw(blocks,out,S=13):
    items=[((x,y,z),s.split('[')[0]) for (x,y,z),s in blocks.items() if s!='air' and y>=0]
    def iso(x,y,z): return ((x-z)*0.866*S, (x+z)*0.5*S - y*S)
    pts=[iso(x+dx,y+dy,z+dz) for (x,y,z),_ in items for dx in(0,1) for dy in(0,1) for dz in(0,1)]
    mx,my=min(p[0] for p in pts),min(p[1] for p in pts)
    im=Image.new('RGB',(int(max(p[0] for p in pts)-mx)+40,int(max(p[1] for p in pts)-my)+40),(182,212,240)); d=ImageDraw.Draw(im)
    P=lambda *p:[(iso(*q)[0]-mx+20,iso(*q)[1]-my+20) for q in p]
    for (x,y,z),n in sorted(items,key=lambda t:(t[0][0]+t[0][2]+t[0][1],t[0][1])):
        c=COL.get(n,(150,150,150)); h=1
        x0,x1,z0,z1=x,x+1,z,z+1
        if n=='red_carpet': h=0.08
        if n in('lantern','poppy','cornflower','allium','oxeye_daisy','chain','flower_pot','dark_oak_fence','spruce_fence'):
            x0,x1,z0,z1=x+0.3,x+0.7,z+0.3,z+0.7
        sh=lambda k:tuple(min(255,int(v*k)) for v in c)
        d.polygon(P((x0,y+h,z0),(x1,y+h,z0),(x1,y+h,z1),(x0,y+h,z1)),fill=sh(1.12))
        d.polygon(P((x0,y,z1),(x1,y,z1),(x1,y+h,z1),(x0,y+h,z1)),fill=sh(0.84))
        d.polygon(P((x1,y,z0),(x1,y,z1),(x1,y+h,z1),(x1,y+h,z0)),fill=sh(0.66))
    im.save(out)
COL.update({'birch_planks':(196,176,122),'oak_log':(108,86,52),'mossy_stone_bricks':(108,128,96),'oak_stairs':(160,128,76),'smooth_quartz':(238,232,224),
'prismarine_bricks':(96,168,154),'quartz_pillar':(232,226,216),'quartz_bricks':(234,228,220),'quartz_block':(236,230,222),'dark_prismarine_stairs':(52,96,84),
'light_blue_carpet':(80,170,220),'snow_block':(248,252,252),'packed_ice':(146,178,246),'stripped_spruce_log':(116,90,54),'prismarine_brick_stairs':(96,168,154),
'white_carpet':(236,238,238),'deepslate_tiles':(56,56,58),'polished_blackstone':(54,48,58),'polished_basalt':(96,96,100),'deepslate_bricks':(72,72,76),
'cobbled_deepslate':(78,78,82),'purpur_stairs':(170,120,170),'purple_carpet':(122,42,172),'smooth_stone':(160,160,160),'cut_copper_stairs':(192,108,80),
'chiseled_stone_bricks':(120,118,120),'cobblestone':(120,120,120),'orange_carpet':(236,118,20),'sandstone':(218,204,160),'smooth_sandstone':(224,212,170),
'acacia_stairs':(168,90,50),'cherry_planks':(226,178,172),'mangrove_planks':(116,54,48),'stripped_mangrove_log':(122,54,48),'white_concrete':(208,214,216),
'nether_brick_stairs':(48,24,30),'spruce_log':(62,44,22),'gray_carpet':(62,68,72),'cherry_log':(54,32,44),'white_terracotta':(210,178,162),'cherry_stairs':(226,178,172),
'pink_carpet':(238,142,172),'coarse_dirt':(120,86,60),'packed_mud':(142,106,80),'brown_carpet':(114,72,40),'mud_bricks':(138,104,80),'mossy_cobblestone':(108,124,94),
'mud_brick_stairs':(138,104,80),'oak_planks':(162,130,78),'green_carpet':(84,108,28),'nether_bricks':(44,22,26),'obsidian':(24,18,38),'red_nether_bricks':(72,8,10),
'polished_blackstone_bricks':(48,42,50),'black_carpet':(22,22,26),'blackstone':(42,36,40),'basalt':(80,80,86),'red_terracotta':(144,62,48),'gilded_blackstone':(110,88,40),
'red_nether_brick_stairs':(96,14,16),'yellow_carpet':(248,196,40),'gold_block':(246,208,62),'quartz_stairs':(236,230,222),'quartz_slab':(236,230,222),
'moss_block':(90,110,46),'stripped_cherry_log':(214,146,148),'mushroom_stem':(204,196,186),'pink_terracotta':(162,78,78),'magenta_carpet':(190,68,180),
'deepslate_tile_slab':(58,58,70),'purpur_slab':(170,120,170),'cut_copper_slab':(192,108,80),'nether_brick_slab':(48,24,30),'red_nether_brick_slab':(96,14,16),'mud_brick_slab':(138,104,80),'spruce_slab':(114,84,50),'oak_slab':(160,128,76)})
import os
from PIL import ImageFont
tiles=[]
for race in ['human','elf','highelf','darkelf','dwarf','kitsune','demon','angel','orc']:
    draw({(-x,y,-z):s for (x,y,z),s in themed(race).items()},'/tmp/g.png',S=9); tiles.append((REG[race]['title'],Image.open('/tmp/g.png').copy()))
cw=max(t.width for _,t in tiles); ch=max(t.height for _,t in tiles)+44
sheet=Image.new('RGB',(cw*3,ch*3),(182,212,240)); d=ImageDraw.Draw(sheet); f=ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf',30)
for i,(t,im) in enumerate(tiles):
    x,y=(i%3)*cw,(i//3)*ch; sheet.paste(im,(x+(cw-im.width)//2,y+ch-44-im.height)); d.text((x+cw//2,y+ch-24),t,font=f,fill=(30,30,50),anchor='mm')
sheet.save('/home/claude/guilds.png')
