"""Run from project root: python tests/check_64.py. No third-party packages needed."""
from pathlib import Path
import json, math
root=Path('src/main/resources'); a=root/'assets/rivercraft'; r=root/'data/rivercraft/recipes'
all_json=list(root.rglob('*.json'))
for f in all_json: json.loads(f.read_text())
eye_pixels=json.loads(Path("tests/portrait_eye_pixels.json").read_text())
ids='witch moon crypt raven rose frost ember mist thorn moth ink star ivy dusk pearl storm'.split()
for id in ids:
    # All five sizes must cover the same emissive area in source UV space.
    areas=[]
    for start,n in [(0,1),(1,2),(3,4),(7,9),(16,16)]:
        area=0
        for i in range(start,start+n):
            f=a/'models/block'/('alt_'+id+('' if i==0 else '_part'+str(i))+'.json')
            m=json.loads(f.read_text())
            for e in m['elements']:
                face=e['faces']['north']; glow=face.get('forge_data')
                if glow:
                    assert glow['block_light']==glow['sky_light']==15 and not e['shade']
                    u,v,U,V=face['uv']; area+=(U-u)*(V-v)
        areas.append(area)
    expected=len(eye_pixels["alt_"+id])*4/256
    assert all(math.isclose(x,expected,abs_tol=1e-4) for x in areas), (id,areas,expected)
foods='fish_sandwich fish_chips fish_pie river_chowder infernal_stew chorus_salad honey_fillet'.split()
reg=Path('src/main/java/com/rivercraft/fishing/RiverCraft.java').read_text()
for id in foods:
    assert f'ITEMS.register("{id}"' in reg
    assert json.loads((r/(id+'.json')).read_text())['result']['item']=='rivercraft:'+id
    assert (a/'textures/item'/(id+'.png')).exists()
    assert json.loads((a/'models/item'/(id+'.json')).read_text())['textures']['layer0']=='rivercraft:item/'+id
    for lang in ['ru_ru','en_us']:
        assert 'item.rivercraft.'+id in json.loads((a/'lang'/(lang+'.json')).read_text())
for id in ['river_chowder','infernal_stew','chorus_salad']:
    recipe=json.loads((r/'compat/farmersdelight'/(id+'.json')).read_text())['recipes'][0]
    assert recipe['conditions'][0]['modid']=='farmersdelight' and recipe['recipe']['container']['item']=='minecraft:bowl'
print(f'{len(all_json)} JSON, 512 portrait models, 7 meals and 3 optional FD recipes OK')

# 6.4.2: no duplicate roll, 12 redrawn food icons.
assert 'ITEMS.register("fish_roll"' not in reg
assert not list(root.rglob('fish_roll.*'))
assert all('rivercraft:fish_roll' not in p.read_text() for p in all_json)
for id in 'raw_fillet cooked_fillet cooked_slice fish_skewer fish_soup fish_sandwich fish_chips fish_pie river_chowder infernal_stew chorus_salad honey_fillet'.split():
    tex=a/'textures/item'/(id+'.png')
    assert tex.read_bytes()[16:24]==b'\x00\x00\x00@\x00\x00\x00@', id
print('12 food textures (64x64), no duplicate fish roll')
