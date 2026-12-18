"""Offline structural validation, NOT a Bedrock client or Java compiler."""
from pathlib import Path
from io import BytesIO
import json, re, uuid, zipfile, hashlib
from PIL import Image
import yaml
ROOT=Path(__file__).resolve().parents[1]
counts={'json':0,'yaml':0,'png':0,'archives':0,'texture_refs':0}
# Confirmed at Mojang/bedrock-samples commit 8f675ac1018d3c170a8cc1027421275c7867ad2b.
VANILLA={'textures/items/book_normal'}
def no_duplicates(pairs):
 out={}
 for k,v in pairs:
  assert k not in out, f'Duplicate JSON key: {k}'
  out[k]=v
 return out
def parse(data):return json.loads(data,object_pairs_hook=no_duplicates)
def walk(obj):
 yield obj
 if isinstance(obj,dict):
  for v in obj.values():yield from walk(v)
 elif isinstance(obj,list):
  for v in obj:yield from walk(v)
for root in [ROOT/'packs',ROOT/'CelestiaUI',ROOT/'.github']:
 for path in root.rglob('*'):
  if not path.is_file() or 'build' in path.parts:continue
  if path.suffix in {'.json','.mcmeta'}:parse(path.read_text());counts['json']+=1
  if path.suffix in {'.yml','.yaml'}:yaml.safe_load(path.read_text());counts['yaml']+=1
  if path.suffix=='.png':
   with Image.open(path) as im:
    assert im.mode in {'RGB','RGBA'};im.verify()
   counts['png']+=1
for folder,archive in [('bedrock','CelestiaUI-Bedrock.mcpack'),('java','CelestiaUI-Java-RP.zip')]:
 root=ROOT/'packs'/folder
 with zipfile.ZipFile(ROOT/'dist'/archive) as z:
  assert z.testzip() is None
  names=z.namelist();assert len(names)==len(set(names))
  assert set(names)=={str(p.relative_to(root)) for p in root.rglob('*') if p.is_file()}
  for name in names:
   assert name.isascii() and '..' not in Path(name).parts and not name.startswith('/')
   assert z.read(name)==(root/name).read_bytes(),f'Stale archive: {name}'
   assert not re.search(r'(^font/|\.ttf$|\.otf$|assets/minecraft/font/|assets/minecraft/items/|boss_bar/|container/|shaders/)',name),name
   if folder=='bedrock' and name.startswith('ui/'):assert name=='ui/server_form.json'
   if name.endswith('.png'):
    with Image.open(BytesIO(z.read(name))) as im:im.verify()
  counts['archives']+=1
bed=ROOT/'packs/bedrock';java=ROOT/'packs/java'
manifest=parse((bed/'manifest.json').read_text());assert manifest['format_version']==2
ids=[manifest['header']['uuid'],manifest['modules'][0]['uuid']]
assert len(set(ids))==2 and all(uuid.UUID(i).version==4 for i in ids)
assert manifest['modules'][0]['type']=='resources'
meta=parse((java/'pack.mcmeta').read_text())['pack']
assert meta['min_format']==[75,0] and meta['max_format']==[75,0]
assert 'supported_formats' not in meta
ui=parse((bed/'ui/server_form.json').read_text());assert ui['namespace']=='server_form'
assert 'custom_form' not in ui and 'dynamic_button' not in ui
assert '§b§c§e§p' in json.dumps(ui,ensure_ascii=False) and '§b§c§e§m' in json.dumps(ui,ensure_ascii=False)
for node in walk(ui):
 if isinstance(node,str) and node.startswith('textures/'):
  assert (bed/(node+'.png')).is_file() or node in VANILLA,node
  counts['texture_refs']+=1
 if isinstance(node,dict):
  assert 'font_type' not in node and '$font_type' not in node
  if node.get('operation')=='replace':assert node.get('array_name')=='controls'
  if node.get('text') in {'#form_text','#title_text'}:assert 'bindings' in node
for p in (bed/'textures').rglob('*.png'):
 sidecar=parse(p.with_suffix('.json').read_text())
 with Image.open(p) as im:
  assert sidecar['base_size']==list(im.size)
  assert len(im.getcolors(256))<=15
  assert sidecar['nineslice_size']>=0
for p in (java/'assets/minecraft/textures/gui/sprites').rglob('*.png'):
 meta=parse(Path(str(p)+'.mcmeta').read_text())['gui']['scaling']
 assert meta['type']=='nine_slice' and meta['border']==4
 with Image.open(p) as im:assert list(im.size)==[meta['width'],meta['height']]
for font in (java/'assets/celestiaearth/font').glob('*.json'):
 for provider in parse(font.read_text())['providers']:
  assert provider['type']=='bitmap'
  assert all(0xe800<=ord(c)<=0xf1ff for row in provider['chars'] for c in row)
  namespace,texture=provider['file'].split(':');assert (java/f'assets/{namespace}/textures/{texture}').is_file()
config=yaml.safe_load((ROOT/'CelestiaUI/src/main/resources/config.yml').read_text())
assert all(v is False for v in config['intercept'].values())
assert config['map']['coordinate-link'] is False
assert config['cooldown-ms']>=500
assert len(config['menu']['buttons'])==8
assert len(config['profile']['buttons'])==12
for b in config['profile']['buttons']+config['menu']['buttons']:
 assert b['action_type'] in {'run','suggest','open_url','dialog_pay','dialog_msg','confirm_tpa','open_module'}
 assert b['visibility'] in {'all','self','other'}
source='\n'.join(p.read_text() for p in (ROOT/'CelestiaUI/src/main/java').rglob('*.java'))
for forbidden in ['createInventory(', 'openInventory(', 'getNewScoreboard(', 'setCustomModelData(', 'dispatchCommand(Bukkit.getConsoleSender']:
 assert forbidden not in source,forbidden
for p in (ROOT/'CelestiaUI/src/main/java').rglob('*.java'):
 if 'import org.geysermc.' in p.read_text():assert p.name=='FloodgateBridge.java'
 if 'import me.clip.' in p.read_text():assert p.name=='PapiBridge.java'
for texture in re.findall(r'"(textures/[^"\s]+)"',source):assert texture in VANILLA
with Image.open(ROOT/'celestiaui-preview.png') as im:
 assert im.size==(1920,1080);im.verify()
print('LULUS validasi struktur lokal:', counts)
print('Tidak membuktikan kompilasi Java, schema runtime JSON UI, atau kompatibilitas pack utama.')
for name in ['CelestiaUI-Bedrock.mcpack','CelestiaUI-Java-RP.zip']:
 print(hashlib.sha256((ROOT/'dist'/name).read_bytes()).hexdigest(),name)
