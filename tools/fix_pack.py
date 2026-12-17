#!/usr/bin/env python3
"""
fix_pack.py - Perbaikan pack WeaponsLegends (Java -> Bedrock / Geyser)
========================================================================
Sumber data (diurutkan dari yang paling baru):
  - mcaddon terbaru (BP + RP)         : work/mcaddon_new/
  - mapping Geyser v2                 : work/geyser_v2/custom_mappings/weaponslegends.json
  - archive plugin server (16 Des)    : work/archive16/  (MMOItems, ModelEngine, MythicMobs)
  - archive ItemsAdder contents       : work/archive16b/ + work/ia_uji/
  - pack Java utama (generated 13)    : work/extracted/

Fix yang dikerjakan:
  1. Mapping tambahan untuk item yang di-spawn MythicMobs/MMOItems tapi CMD-nya
     tidak ada di pack (drift): michael angel_dashes (…77), flamos_scythe_shiny
     (CMD 2), scythe_reaper (2049/2050), null armor (2007), ENVY (456789).
  2. Konversi model 3D scythe_reaper -> geo + items3d + attachable + animasi.
  3. Clone attachable untuk varian shiny yang modelnya menumpuk dengan base.
  4. Icon flat untuk armor null (item/generated).
  5. Bump versi manifest (1.0.0 -> 1.1.0) supaya update benar-benar terpasang.
  6. Repack: Geyser mcpack, RP mcpack, mcaddon, mapping json, CARA-PASANG.
"""
import json, os, glob, shutil, struct, zipfile, sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
W = os.path.join(ROOT, 'work')
RP_SRC = os.path.join(W, 'mcaddon_new/WeaponsLegends_RP')
BP_SRC = os.path.join(W, 'mcaddon_new/WeaponsLegends_BP')
MAP_SRC = os.path.join(W, 'geyser_v2/custom_mappings/weaponslegends.json')
JAVA = os.path.join(W, 'extracted')
OUT = os.path.join(ROOT, 'out')

RP = os.path.join(OUT, 'WeaponsLegends_RP')
BP = os.path.join(OUT, 'WeaponsLegends_BP')

log = []
def L(*a):
    s = ' '.join(str(x) for x in a)
    log.append(s); print(s)

def png_dims(p):
    b = open(p, 'rb').read(24)
    if b[:8] != b'\x89PNG\r\n\x1a\n': return None
    return struct.unpack('>II', b[16:24])

def read(p):
    return json.load(open(p, encoding='utf-8'))

def write(p, obj):
    os.makedirs(os.path.dirname(p), exist_ok=True)
    with open(p, 'w', encoding='utf-8') as f:
        json.dump(obj, f, ensure_ascii=False, separators=(',', ':'))

def copy(p):
    d = os.path.join(RP if p.startswith(RP_SRC) else BP_SRC, '')  # placeholder
    raise RuntimeError('unused')

# ---------------------------------------------------------------- bootstrap
def bootstrap():
    if os.path.exists(OUT): shutil.rmtree(OUT)
    os.makedirs(OUT)
    shutil.copytree(RP_SRC, RP)
    shutil.copytree(BP_SRC, BP)
    L('[boot] base RP+BP disalin dari mcaddon terbaru')

# ---------------------------------------------------------------- helpers RP
def add_item_texture(key, tex_path_without_ext):
    p = os.path.join(RP, 'textures/item_texture.json')
    d = read(p)
    d['texture_data'][key] = {'textures': tex_path_without_ext}
    write(p, d)

def add_lang(ident, name):
    p = os.path.join(RP, 'texts/en_US.lang')
    line = f'item.{ident.replace(":", ".")}.name={name}\n'
    with open(p, encoding='utf-8') as f: lines = f.readlines()
    key = f'item.{ident.replace(":", ".")}.name='
    if any(l.startswith(key) for l in lines): return
    with open(p, 'a', encoding='utf-8') as f: f.write(line)

def add_bp_item(ident, icon, name, group='itemGroup.name.sword'):
    p = os.path.join(BP, 'items', ident.split(':')[-1] + '.json')
    if os.path.exists(p): return
    body = {
        "format_version": "1.20.80",
        "minecraft:item": {
            "description": {"identifier": ident, "menu_category": {"category": "equipment", "group": group}},
            "components": {
                "minecraft:icon": {"texture": icon},
                "minecraft:display_name": {"value": name},
                "minecraft:max_stack_size": 1,
                "minecraft:hand_equipped": False,
                "minecraft:damage": 7,
                "minecraft:durability": {"max_durability": 2031},
                "minecraft:enchantable": {"value": 10, "slot": "sword"},
            },
        },
    }
    write(p, body)

def clone_attachable(src_name, dst_name, ident_dst):
    """Clone attachable: identifier baru, geo/anim/texture ikut sumber."""
    src = os.path.join(RP, 'attachables', src_name + '.json')
    d = read(src)
    desc = d['minecraft:attachable']['description']
    desc['identifier'] = ident_dst
    write(os.path.join(RP, 'attachables', dst_name + '.json'), d)
    # animasi: pakai animasi sumber (sudah ada)
    # geo: ikut sumber (dipakai bareng)
    return desc.get('geometry', {}).get('default'), desc.get('textures', {}).get('default')

def clone_bp_and_lang(src_ident, dst_ident, icon, name, group='itemGroup.name.sword'):
    add_bp_item(dst_ident, icon, name, group)
    add_lang(dst_ident, name)

# ---------------------------------------------------------------- mapping
def load_mapping():
    return read(MAP_SRC)

def mapping_has(m, base, cmd):
    return any(e['custom_model_data'] == cmd for e in m['items'].get('minecraft:' + base, []))

def add_mapping(m, base, cmd, ident, name, icon, extra_opts=None):
    opts = {'icon': icon}
    if extra_opts: opts.update(extra_opts)
    m['items'].setdefault('minecraft:' + base, []).append({
        'type': 'legacy',
        'custom_model_data': cmd,
        'bedrock_identifier': ident,
        'display_name': name,
        'bedrock_options': opts,
    })

# ---------------------------------------------------------------- konversi geo
def resolve_texture(model_ref, model_path, model_json):
    """Resolve path png untuk texture reference model (ia:NNN / ns:path / #)."""
    tex = model_json.get('textures', {})
    ref = None
    for k in ('0', 'layer0', 'particle'):
        if k in tex: ref = tex[k]; break
    if ref is None and tex: ref = list(tex.values())[0]
    if not ref or ref.startswith('#'): return None
    # kandidat berdasarkan nama model (konvensi pack ini: texture se-namespace dengan nama mirip)
    ns = model_ref.split(':')[0] if ':' in model_ref else 'minecraft'
    mname = os.path.basename(model_path[:-5])
    dirs = glob.glob(os.path.join(JAVA, 'assets', ns, 'textures', '**'), recursive=True)
    cands = []
    # 1. nama persis
    for d in set(os.path.dirname(x) for x in glob.glob(os.path.join(JAVA, 'assets', ns, 'textures', '**', '*.png'), recursive=True)):
        p = os.path.join(d, mname + '.png')
        if os.path.exists(p): cands.append(p)
    # 2. fuzzy: strip underscore
    if not cands:
        m2 = mname.replace('_', '')
        for f in glob.glob(os.path.join(JAVA, 'assets', ns, 'textures', '**', '*.png'), recursive=True):
            if os.path.basename(f)[:-4].replace('_', '') == m2: cands.append(f)
    # 3. referensi eksplisit ns:path
    if not cands and ':' in ref:
        rns, rp = ref.split(':', 1)
        p = os.path.join(JAVA, 'assets', rns, 'textures', rp + '.png')
        if os.path.exists(p): cands.append(p)
    # 4. angka ia:NNN -> cari di folder texture namespace tsb file N.png
    if not cands and ref.startswith('ia:'):
        num = ref.split(':')[1]
        for f in glob.glob(os.path.join(JAVA, 'assets', ns, 'textures', '**', num + '.png'), recursive=True):
            cands.append(f)
    return cands[0] if cands else None

def java_face_uv(face, w, h, d, u, v):
    """UV 4 titik (x1,y1,x2,y2) dalam satuan texture_size untuk sebuah face."""
    if 'uv' in face:
        x1, y1, x2, y2 = face['uv']
        return x1, y1, x2, y2
    # layout default java
    if face in ('north',):  return u + d, v + d, u + d + w, v + d + h
    if face in ('south',):  return u + 2 * d + w, v + d, u + 2 * d + 2 * w, v + d + h
    if face in ('east',):   return u + d + w, v + d, u + d + w + d, v + d + h
    if face in ('west',):   return u, v + d, u + d, v + d + h
    if face in ('up',):     return u + d, v, u + d + w, v + d
    if face in ('down',):   return u + d + w, v, u + d + w + w, v + d
    return 0, 0, 0, 0

def convert_model_to_bedrock(wl_name, model_ref, model_path, model_json, out_suffix=''):
    """Konversi java item model -> geo + items3d + attachable + animation."""
    tex_png = resolve_texture(model_ref, model_path, model_json)
    if not tex_png:
        L(f'  [skip] {wl_name}: texture tidak ditemukan untuk {model_ref}')
        return False
    tw, th = png_dims(tex_png)
    tsize = model_json.get('texture_size') or [16, 16]
    tsx, tsy = (tsize + [16, 16])[:2] if isinstance(tsize, list) else (16, 16)
    kx, ky = tw / tsx, th / tsy

    elements = model_json.get('elements', [])
    if not elements:
        L(f'  [skip] {wl_name}: model tanpa elements')
        return False

    bones = []
    for i, el in enumerate(elements):
        fr, to = el['from'], el['to']
        o = [fr[0] - 8, fr[1] - 8, fr[2] - 8]
        size = [abs(to[j] - fr[j]) for j in range(3)]
        # plane zero-thickness -> beri ketipisan minimum
        for j in range(3):
            if size[j] < 0.02: size[j] = 0.011
        w, h, d = abs(to[0]-fr[0]), abs(to[1]-fr[1]), abs(to[2]-fr[2])
        uvmap = {}
        for fname in ('north','south','east','west','up','down'):
            f = el.get('faces', {}).get(fname)
            if not f: continue
            x1, y1, x2, y2 = java_face_uv(fname, w, h, d,
                                           el.get('uv', [0,0])[0] if 'uv' in el else 0,
                                           el.get('uv', [0,0])[1] if 'uv' in el else 0)
            uvmap[fname] = {
                'uv': [round(x1 * kx, 3), round(y1 * ky, 3)],
                'uv_size': [round((x2 - x1) * kx, 3), round((y2 - y1) * ky, 3)],
            }
        cube = {'origin': [round(x, 4) for x in o],
                'size': [round(x, 4) for x in size],
                'uv': uvmap}
        rot = el.get('rotation')
        if rot and rot.get('angle'):
            ax = rot.get('axis', 'x'); ang = rot['angle']
            r = [0.0, 0.0, 0.0]
            r['xyz'.index(ax)] = float(ang)   # konvensi sama seperti converter asli
            cube['rotation'] = r
        bones.append({'name': f'bone{i}', 'pivot': [0, 0, 0], 'cubes': [cube]})

    geo = {
        'format_version': '1.12.0',
        'minecraft:geometry': [{
            'description': {
                'identifier': f'geometry.{wl_name}',
                'texture_width': tw, 'texture_height': th,
                'visible_bounds_width': 4, 'visible_bounds_height': 4,
                'visible_bounds_offset': [0, 1, 0],
            },
            'bones': bones,
        }],
    }
    write(os.path.join(RP, 'models/entity', wl_name + '.geo.json'), geo)
    shutil.copy(tex_png, os.path.join(RP, 'textures/items3d', wl_name + '.png'))

    attach = {
        'format_version': '1.10.0',
        'minecraft:attachable': {'description': {
            'identifier': f'wl:{wl_name}',
            'materials': {'default': 'entity_alphatest'},
            'textures': {'default': f'textures/items3d/{wl_name}'},
            'geometry': {'default': f'geometry.{wl_name}'},
            'animations': {
                'third_person': f'animation.{wl_name}.third_person',
                'first_person': f'animation.{wl_name}.first_person',
            },
            'scripts': {'animate': [
                {'third_person': '!c.is_first_person'},
                {'first_person': 'c.is_first_person'},
            ]},
            'render_controllers': ['controller.render.wl.item'],
        }},
    }
    write(os.path.join(RP, 'attachables', wl_name + '.json'), attach)
    anim = {
        'format_version': '1.8.0',
        'animations': {
            f'animation.{wl_name}.third_person': {'loop': True, 'bones': {'root': {'rotation': [0,0,0], 'position': [0,0,0], 'scale': 1}}},
            f'animation.{wl_name}.first_person': {'loop': True, 'bones': {'root': {'rotation': [0,0,0], 'position': [0,0,0], 'scale': 1}}},
        },
    }
    write(os.path.join(RP, 'animations', wl_name + '.animation.json'), anim)
    L(f'  [ok] {wl_name}: geo({len(bones)} cube) + items3d {tw}x{th} + attachable')
    return True

def add_flat_icon(wl_name, png_src, icon_key=None):
    icon_key = icon_key or wl_name
    dst = os.path.join(RP, 'textures/items', icon_key + '.png')
    if not os.path.exists(dst):
        shutil.copy(png_src, dst)
    add_item_texture(icon_key, f'textures/items/{icon_key}')
    L(f'  [ok] icon flat: {icon_key}')

# ---------------------------------------------------------------- main fixes
def main():
    bootstrap()
    m = load_mapping()
    existing_ids = set()
    for v in m['items'].values():
        for e in v: existing_ids.add(e['bedrock_identifier'])

    # ---- 1. michael angel_dashes: MythicMobs Model ...77 vs pack ...76 --------
    L('== 1. michael angel_dashes (CMD drift 76->77) ==')
    angel_pairs = [
        (22235776, 22235777, 'michael_angel_dashes_1'),
        (22245776, 22245777, 'michael_angel_dashes_2'),
        (22255776, 22255777, 'michael_angel_dashes_3'),
        (22265776, 22265777, 'michael_angel_dashes_4'),
        (22275776, 22275777, 'michael_angel_dashes_5'),
        (22285776, 22285777, 'michael_angel_dashes_1_a'),
        (22295776, 22295777, 'michael_angel_dashes_2_a'),
        (22256776, 22256777, 'michael_angel_dashes_3_a'),
        (22266776, 22266777, 'michael_angel_dashes_4_a'),
        (22277776, 22277777, 'michael_angel_dashes_5_a'),
    ]
    for old_cmd, new_cmd, base_name in angel_pairs:
        new_id = f'wl:{base_name}_mm'
        if mapping_has(m, 'paper', new_cmd): continue
        clone_attachable(base_name, base_name + '_mm', new_id)
        add_mapping(m, 'paper', new_cmd, new_id, base_name.replace('_', ' ').title(), base_name)
        clone_bp_and_lang(f'wl:{base_name}', new_id, base_name, base_name.replace('_', ' ').title())
        L(f'  paper {new_cmd} -> {new_id} (clone dari {base_name})')

    # ---- 2. flamos_scythe_shiny: MythicMobs CMD 2 vs pack CMD 34 -------------
    L('== 2. flamos_scythe_shiny (MythicMobs stone_sword CMD 2) ==')
    if not mapping_has(m, 'stone_sword', 2):
        clone_attachable('flamos_scythe_shiny', 'flamos_scythe_shiny_mm', 'wl:flamos_scythe_shiny_mm')
        add_mapping(m, 'stone_sword', 2, 'wl:flamos_scythe_shiny_mm', 'Flamos Scythe Shiny', 'flamos_scythe_shiny')
        clone_bp_and_lang('wl:flamos_scythe_shiny', 'wl:flamos_scythe_shiny_mm', 'flamos_scythe_shiny', 'Flamos Scythe Shiny')
        L('  stone_sword 2 -> wl:flamos_scythe_shiny_mm')

    # ---- 3. scythe_reaper / shiny (MythicMobs 2049/2050) -> konversi penuh --
    L('== 3. scythe_reaper + shiny (stone_sword 2049/2050) ==')
    for cmd, wl, mname in [
        (2049, 'reaper_scythe_reaper', 'scythe_reaper'),
        (2050, 'reaper_scythe_reaper_shiny', 'scythe_reaper_shiny'),
    ]:
        if mapping_has(m, 'stone_sword', cmd): continue
        mp = os.path.join(JAVA, 'assets/reaper/models/reaper_model', mname + '.json')
        if not os.path.exists(mp):
            L(f'  [skip] model {mname} tidak ada'); continue
        if convert_model_to_bedrock(wl, f'reaper:reaper_model/{mname}', mp, read(mp)):
            add_item_texture(wl, f'textures/items3d/{wl}')  # icon = texture model (items3d)
            # icon butuh file di textures/items juga
            shutil.copy(os.path.join(RP, 'textures/items3d', wl + '.png'),
                        os.path.join(RP, 'textures/items', wl + '.png'))
            add_mapping(m, 'stone_sword', cmd, f'wl:{wl}', mname.replace('_', ' ').title(), wl,
                        {'display_handheld': True, 'creative_category': 'equipment'})
            add_bp_item(f'wl:{wl}', wl, mname.replace('_', ' ').title())
            add_lang(f'wl:{wl}', mname.replace('_', ' ').title())

    # ---- 4. null armor (leather_* CMD 2007) -> icon flat ---------------------
    L('== 4. null armor (leather_* CMD 2007) ==')
    for part, base in [('helmet','leather_helmet'), ('chestplate','leather_chestplate'),
                       ('leggings','leather_leggings'), ('boots','leather_boots')]:
        cmd = 2007
        if mapping_has(m, base, cmd): continue
        wl = f'null_armor_null_{part}'
        src = os.path.join(JAVA, 'assets/null_armor/textures', f'null_{part}.png')
        if not os.path.exists(src):
            L(f'  [skip] texture null_{part}.png tidak ada'); continue
        add_flat_icon(wl, src)
        add_mapping(m, base, cmd, f'wl:{wl}', f'Null {part.title()}', wl)
        add_bp_item(f'wl:{wl}', wl, f'Null {part.title()}',
                    {'helmet':'itemGroup.name.helmet','chestplate':'itemGroup.name.chestplate',
                     'leggings':'itemGroup.name.leggings','boots':'itemGroup.name.boots'}[part])
        add_lang(f'wl:{wl}', f'Null {part.title()}')

    # ---- 5. ENVY (MMOItems stick CMD 456789) -> icon crossbow envy ----------
    L('== 5. ENVY crossbow (MMOItems stick CMD 456789) ==')
    if not mapping_has(m, 'stick', 456789):
        icon = 'minecraft_crossbow_of_envious_evo'
        add_mapping(m, 'stick', 456789, 'wl:crossbow_of_envious_whisper',
                    'Crossbow of Envious Whisper', icon,
                    {'display_handheld': True, 'creative_category': 'equipment'})
        add_bp_item('wl:crossbow_of_envious_whisper', icon,
                    'Crossbow of Envious Whisper')
        add_lang('wl:crossbow_of_envious_whisper', 'Crossbow of Envious Whisper')
        L('  stick 456789 -> wl:crossbow_of_envious_whisper (icon flat)')

    # ---- 6. shiny variants (java orphan: model file hilang) -> clone base ----
    L('== 6. monk_gauntlet_shiny / artificer_blaster_shiny (clone base) ==')
    for cmd, base_wl, base_cmd_item in [(2061, 'monk_gauntlet', 'stone_sword'),
                                        (2063, 'artificer_blaster', 'stone_sword')]:
        if mapping_has(m, base_cmd_item, cmd): continue
        wl = base_wl + '_shiny'
        if not os.path.exists(os.path.join(RP, 'attachables', base_wl + '.json')):
            L(f'  [skip] attachable base {base_wl} tidak ada'); continue
        clone_attachable(base_wl, wl, f'wl:{wl}')
        add_mapping(m, base_cmd_item, cmd, f'wl:{wl}', base_wl.replace('_',' ').title() + ' Shiny', base_wl)
        clone_bp_and_lang(f'wl:{base_wl}', f'wl:{wl}', base_wl, base_wl.replace('_',' ').title() + ' Shiny')
        L(f'  {base_cmd_item} {cmd} -> wl:{wl} (clone {base_wl})')

    # ---- 7. bump versi manifest --------------------------------------------
    L('== 7. bump versi manifest ==')
    for path, ver in [(os.path.join(RP, 'manifest.json'), [1, 1, 0]),
                      (os.path.join(BP, 'manifest.json'), [1, 1, 0])]:
        d = read(path)
        d['header']['version'] = ver
        write(path, d)
        L(f'  {os.path.basename(os.path.dirname(path))}: version -> {ver}')

    # ---- 8. simpan mapping --------------------------------------------------
    mp_out = os.path.join(OUT, 'weaponslegends_v2.json')
    write(mp_out, m)
    total = sum(len(v) for v in m['items'].values())
    L(f'[map] total mapping: {total} entries -> weaponslegends_v2.json')

    # ---- 9. repack ----------------------------------------------------------
    L('== 9. repack ==')
    def zipdir(src, dst, skip_prefixes=()):
        with zipfile.ZipFile(dst, 'w', zipfile.ZIP_DEFLATED) as z:
            for root, dirs, files in os.walk(src):
                for fn in files:
                    fp = os.path.join(root, fn)
                    rel = os.path.relpath(fp, src).replace(os.sep, '/')
                    if any(rel.startswith(p) for p in skip_prefixes): continue
                    z.write(fp, rel)
        L(f'  {os.path.basename(dst)}: {os.path.getsize(dst)//1024} KB')

    zipdir(RP, os.path.join(OUT, 'WeaponsLegends_Geyser_v3.mcpack'),
           skip_prefixes=('sounds/', 'textures/java/'))
    zipdir(RP, os.path.join(OUT, 'WeaponsLegends_RP_v2.mcpack'))
    # mcaddon: dua folder di root
    with zipfile.ZipFile(os.path.join(OUT, 'WeaponsLegends_v2.mcaddon'), 'w', zipfile.ZIP_DEFLATED) as z:
        for pack_name, pack_dir in [('WeaponsLegends_BP', BP), ('WeaponsLegends_RP', RP)]:
            for root, dirs, files in os.walk(pack_dir):
                for fn in files:
                    fp = os.path.join(root, fn)
                    rel = pack_name + '/' + os.path.relpath(fp, pack_dir).replace(os.sep, '/')
                    z.write(fp, rel)
    L(f'  WeaponsLegends_v2.mcaddon: {os.path.getsize(os.path.join(OUT,"WeaponsLegends_v2.mcaddon"))//1024} KB')

    # ---- 10. validasi akhir -------------------------------------------------
    L('== 10. validasi ==')
    validate(m)

    with open(os.path.join(OUT, 'FIX-LOG.txt'), 'w', encoding='utf-8') as f:
        f.write('\n'.join(log))
    L('[done] selesai. Lihat out/')

def validate(m):
    itd = read(os.path.join(RP, 'textures/item_texture.json'))['texture_data']
    att = set(os.path.basename(f)[:-5] for f in glob.glob(os.path.join(RP, 'attachables/*.json')))
    geo_ids = set()
    for f in glob.glob(os.path.join(RP, 'models/entity/*.geo.json')):
        for g in read(f).get('minecraft:geometry', []):
            geo_ids.add(g['description']['identifier'])
    bp_ids = set()
    for f in glob.glob(os.path.join(BP, 'items/*.json')):
        bp_ids.add(read(f)['minecraft:item']['description']['identifier'])
    errs = []
    n = 0
    for base, entries in m['items'].items():
        for e in entries:
            n += 1
            ident = e['bedrock_identifier']; name = ident.split(':')[-1]
            icon = (e.get('bedrock_options') or {}).get('icon')
            if icon and icon not in itd: errs.append(f'icon missing: {icon} ({ident})')
            if icon:
                tp = itd[icon]['textures']
                tp = tp if isinstance(tp, str) else tp.get('default')
                if not os.path.exists(os.path.join(RP, tp + '.png')):
                    errs.append(f'icon png missing: {tp}.png ({ident})')
            if ident not in bp_ids: errs.append(f'BP item missing: {ident}')
            if name in att:
                a = read(os.path.join(RP, 'attachables', name + '.json'))
                d = a['minecraft:attachable']['description']
                g = d['geometry']['default']
                if g not in geo_ids: errs.append(f'geo missing: {g} ({ident})')
                t = d['textures']['default']
                if not os.path.exists(os.path.join(RP, t + '.png')):
                    errs.append(f'items3d missing: {t}.png ({ident})')
    L(f'[validasi] {n} mapping entries, {len(errs)} error')
    for e in errs[:40]: L('   ERR', e)
    if len(errs) > 40: L(f'   ... +{len(errs)-40} lagi')
    return errs

if __name__ == '__main__':
    main()
