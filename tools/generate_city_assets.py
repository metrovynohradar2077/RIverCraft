from pathlib import Path
import json

ROOT=Path(__file__).resolve().parents[1]
ASSETS=ROOT/'src/main/resources/assets/rivercraft'
DATA=ROOT/'src/main/resources/data/rivercraft'
FAMILIES={
    'astral':('astral_planks','astral_planks'),
    'tideworn_slate':('tideworn_slate','tideworn_slate'),
    'royal_marble':('royal_marble','royal_marble'),
}
NAMES={
    'astral_stairs':'Астральные ступени','astral_slab':'Астральная плита',
    'tideworn_slate_stairs':'Ступени из приливного сланца','tideworn_slate_slab':'Плита из приливного сланца',
    'royal_marble_stairs':'Ступени из королевского мрамора','royal_marble_slab':'Плита из королевского мрамора',
}

def write(path,data):
    path.parent.mkdir(parents=True,exist_ok=True)
    path.write_text(json.dumps(data,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')

for family,(base,texture) in FAMILIES.items():
    stairs=f'{family}_stairs' if family!='astral' else 'astral_stairs'
    slab=f'{family}_slab' if family!='astral' else 'astral_slab'
    tex={face:f'rivercraft:block/{texture}' for face in ['side','top','bottom']}
    for suffix,parent in [('', 'stairs'),('_inner','inner_stairs'),('_outer','outer_stairs')]:
        write(ASSETS/f'models/block/{stairs}{suffix}.json',{'parent':f'minecraft:block/{parent}','textures':tex})
    write(ASSETS/f'models/block/{slab}.json',{'parent':'minecraft:block/slab','textures':tex})
    write(ASSETS/f'models/block/{slab}_top.json',{'parent':'minecraft:block/slab_top','textures':tex})
    variants={}
    for facing,yaw in [('east',0),('south',90),('west',180),('north',270)]:
        for half,xrot in [('bottom',0),('top',180)]:
            for shape,suffix in [('straight',''),('inner_left','_inner'),('inner_right','_inner'),('outer_left','_outer'),('outer_right','_outer')]:
                entry={'model':f'rivercraft:block/{stairs}{suffix}','y':yaw,'uvlock':True}
                if xrot:entry['x']=xrot
                variants[f'facing={facing},half={half},shape={shape}']=entry
    write(ASSETS/f'blockstates/{stairs}.json',{'variants':variants})
    write(ASSETS/f'blockstates/{slab}.json',{'variants':{
        f'type=bottom':{'model':f'rivercraft:block/{slab}'},
        f'type=top':{'model':f'rivercraft:block/{slab}_top'},
        f'type=double':{'model':f'rivercraft:block/{base}'},
    }})
    write(ASSETS/f'models/item/{stairs}.json',{'parent':f'rivercraft:block/{stairs}'})
    write(ASSETS/f'models/item/{slab}.json',{'parent':f'rivercraft:block/{slab}'})
    write(DATA/f'recipes/{stairs}.json',{'type':'minecraft:crafting_shaped','category':'building','pattern':['#  ','## ','###'],
        'key':{'#':{'item':f'rivercraft:{base}'}},'result':{'item':f'rivercraft:{stairs}','count':4},'show_notification':True})
    write(DATA/f'recipes/{slab}.json',{'type':'minecraft:crafting_shaped','category':'building','pattern':['###'],
        'key':{'#':{'item':f'rivercraft:{base}'}},'result':{'item':f'rivercraft:{slab}','count':6},'show_notification':True})

for lang in ['ru_ru','en_us']:
    path=ASSETS/f'lang/{lang}.json'
    data=json.loads(path.read_text(encoding='utf-8'))
    for key,name in NAMES.items():data[f'block.rivercraft.{key}']=name
    write(path,data)
print(f'Generated {len(FAMILIES)*2} ocean building variants with models and recipes')
