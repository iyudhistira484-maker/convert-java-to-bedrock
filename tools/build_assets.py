"""Original integer-grid atlas sprites; no external or Mojang imagery/font files."""
from pathlib import Path
import json, zipfile
from PIL import Image, ImageDraw, ImageFont
ROOT=Path(__file__).resolve().parents[1]
PALETTE=['#132232','#1B3047','#2B4A68','#6E4730','#8C5D40','#4A2E1E','#EFE6D2','#CBB994','#7AA7FF','#A7C5FF','#58C14D','#3B8F36','#8EB2C9','#0A121C']
sea,blue,edge,oak,oakhi,oaklo,cream,aged,peri,perihi,green,greenlo,slate,ink=PALETTE

def dump(path,obj):
 path.parent.mkdir(parents=True,exist_ok=True); path.write_text(json.dumps(obj,indent=2,ensure_ascii=True)+'\n')
def sprite(name,fill):
 im=Image.new('RGBA',(24,24));d=ImageDraw.Draw(im)
 d.polygon([(2,0),(21,0),(23,2),(23,21),(21,23),(2,23),(0,21),(0,2)],fill=ink)
 d.polygon([(2,1),(21,1),(22,2),(22,20),(20,22),(2,22),(1,21),(1,2)],fill=oak if name=='panel' else fill)
 d.line((2,1,21,1),fill=oakhi if name=='panel' else perihi)
 d.line((1,2,1,20),fill=oakhi if name=='panel' else slate)
 d.rectangle((3,3,20,19),fill=aged if name=='panel' else fill)
 d.rectangle((4,4,19,18),fill=fill)
 d.rectangle((2,20,21,22),fill=oaklo if name=='panel' else ink)
 if name=='panel':
  for x,y,sx,sy in [(2,2,1,1),(21,2,-1,1),(2,21,1,-1),(21,21,-1,-1)]:
   d.line((x,y,x+3*sx,y),fill=aged);d.line((x,y,x,y+3*sy),fill=aged)
 if name=='ribbon':
  d.polygon([(0,10),(2,12),(0,14)],fill=(0,0,0,0))
  d.polygon([(23,10),(21,12),(23,14)],fill=(0,0,0,0))
 return im

def build():
 bed=ROOT/'packs/bedrock'; java=ROOT/'packs/java'
 sprites={n:sprite(n,f) for n,f in [('panel',sea),('button',oak),('button_hover',peri),('button_primary',greenlo),('button_disabled',edge),('ribbon',aged)]}
 divider=Image.new('RGBA',(24,24)); d=ImageDraw.Draw(divider)
 for x in range(1,24,4): d.line((x,12,x+1,12),fill=slate)
 d.polygon([(12,9),(15,12),(12,15),(9,12)],fill=aged);d.point((12,12),fill=sea)
 sprites['divider']=divider
 crest=Image.new('RGBA',(16,16));d=ImageDraw.Draw(crest)
 d.polygon([(7,0),(10,5),(15,7),(10,10),(7,15),(5,10),(0,7),(5,5)],fill=ink)
 d.polygon([(7,2),(9,6),(13,7),(9,9),(7,13),(6,9),(2,7),(6,6)],fill=slate)
 d.polygon([(7,2),(7,7),(2,7),(6,6)],fill=cream);d.rectangle((6,6,8,8),fill=green)
 sprites['crest']=crest
 for name,im in sprites.items():
  path=bed/f'textures/ui/celestiaui/{name}.png';path.parent.mkdir(parents=True,exist_ok=True);im.save(path)
  dump(path.with_suffix('.json'),{'nineslice_size':4 if name!='crest' else 0,'base_size':list(im.size)})
 for name,source in [('button','button'),('button_highlighted','button_hover'),('button_disabled','button_disabled')]:
  path=java/f'assets/minecraft/textures/gui/sprites/widget/{name}.png';path.parent.mkdir(parents=True,exist_ok=True);sprites[source].save(path)
  dump(Path(str(path)+'.mcmeta'),{'gui':{'scaling':{'type':'nine_slice','width':24,'height':24,'border':4}}})
 path=java/'assets/celestiaearth/textures/ui/crest.png';path.parent.mkdir(parents=True,exist_ok=True);crest.save(path)
 dump(java/'assets/celestiaearth/font/ui.json',{'providers':[{'type':'bitmap','file':'celestiaearth:ui/crest.png','ascent':12,'height':16,'chars':['\ue800']}]})
 dump(java/'pack.mcmeta',{'pack':{'description':'CelestiaUI - Astral Sea & Warm Oak Atlas (tombol global)','min_format':[75,0],'max_format':[75,0]}})
 # Stable, unique v4 IDs: retain identities when regenerating this pack.
 dump(bed/'manifest.json',{'format_version':2,'header':{'name':'CelestiaUI - Atlas','description':'Form CelestiaEarth bertag; font dan HUD vanilla tidak diubah.','uuid':'b10be867-2985-4323-907f-93ca5f607764','version':[1,0,0],'min_engine_version':[1,21,0]},'modules':[{'type':'resources','uuid':'f3c98ad6-7f18-418f-b6c3-51624dcf5e1b','version':[1,0,0]}]})
 make_ui(bed)
 preview(sprites)
 (ROOT/'dist').mkdir(exist_ok=True)
 for folder,filename in [(bed,'CelestiaUI-Bedrock.mcpack'),(java,'CelestiaUI-Java-RP.zip')]:
  with zipfile.ZipFile(ROOT/'dist'/filename,'w',zipfile.ZIP_DEFLATED) as z:
   for p in sorted(folder.rglob('*')):
    if p.is_file():
     info=zipfile.ZipInfo(str(p.relative_to(folder)),(2026,12,18,0,0,0));info.compress_type=zipfile.ZIP_DEFLATED
     z.writestr(info,p.read_bytes())

def make_ui(bed):
 tags=['§b§c§e§p','§b§c§e§m']
 untagged="(((#title_text - '"+tags[0]+"') = #title_text) and ((#title_text - '"+tags[1]+"') = #title_text))"
 def global_bind(name):return {'binding_name':name,'binding_type':'global'}
 def visible(expr):return [global_bind('#title_text'),{'binding_type':'view','source_property_name':expr,'target_property_name':'#visible'}]
 def image(name):return {'type':'image','texture':'textures/ui/celestiaui/'+name,'size':['100%','100%']}
 ui={'namespace':'server_form',
 'main_screen_content':{'modifications':[{'array_name':'controls','operation':'insert_back','value':[{'celestia_factory':{'type':'factory','control_ids':{'long_form':'@server_form.celestia_atlas'}}}]}]},
 'long_form':{'bindings':visible(untagged)},
 'celestia_atlas':{'type':'panel','size':['90%','90%'],'max_size':[420,420],'layer':20,'bindings':visible('(not '+untagged+')'),'controls':[
  {'background':image('panel')},
  {'header':dict(image('ribbon'),size=['100% - 28px',28],anchor_from='top_middle',anchor_to='top_middle',offset=[0,8],layer=1)},
  {'title':{'type':'label','text':'#text','size':['100% - 48px',24],'anchor_from':'top_middle','anchor_to':'top_middle','offset':[0,12],'layer':3,'color':[0.0745,0.1333,0.1961],'bindings':[global_bind('#title_text'),{'binding_type':'view','source_property_name':"(#title_text - '"+tags[0]+"' - '"+tags[1]+"' - '§r')",'target_property_name':'#text'}]}},
  {'scroll@common.scrolling_panel':{'anchor_from':'top_middle','anchor_to':'top_middle','offset':[0,44],'size':['100% - 28px','100% - 60px'],'$show_background':False,'$scrolling_content':'server_form.celestia_content','$scroll_size':[5,'100% - 4px'],'$scrolling_pane_size':['100% - 4px','100% - 2px'],'$scrolling_pane_offset':[2,0],'$scroll_bar_right_padding_size':[0,0],'layer':2}}
 ]},
 'celestia_content':{'type':'stack_panel','orientation':'vertical','size':['100% - 4px','100%c'],'anchor_from':'top_left','anchor_to':'top_left','controls':[
  {'body':{'type':'label','text':'#form_text','size':['100%','default'],'color':[0.937,0.902,0.824],'text_alignment':'left','bindings':[global_bind('#form_text')]}},
  {'spacer':{'type':'panel','size':['100%',8]}},
  {'meridian':dict(image('divider'),size=['100%',8])},
  {'buttons':{'type':'stack_panel','orientation':'vertical','size':['100%','100%c'],'collection_name':'form_buttons','factory':{'name':'buttons','control_ids':{'button':'server_form.celestia_button'}},'bindings':[{'binding_name':'#form_button_contents','binding_name_override':'#collection_length'}]}}
 ]},
 'celestia_button':{'type':'panel','size':['100%',34],'controls':[
  {'action@common_buttons.light_text_button':{'size':['100%',30],'anchor_from':'top_left','anchor_to':'top_left','$pressed_button_name':'button.form_button_click','$button_text':'#form_button_text','$button_text_binding_type':'collection','$button_text_grid_collection_name':'form_buttons','$button_text_max_size':['100% - 32px',20],
   '$default_button_texture':'textures/ui/celestiaui/button','$hover_button_texture':'textures/ui/celestiaui/button_hover','$pressed_button_texture':'textures/ui/celestiaui/button_primary','$locked_button_texture':'textures/ui/celestiaui/button_disabled','$default_text_color':[0.937,0.902,0.824],'$hover_text_color':[0.039,0.071,0.110],'$pressed_text_color':[0.937,0.902,0.824],'bindings':[{'binding_type':'collection_details','binding_collection_name':'form_buttons'}]}},
  {'icon':{'type':'image','size':[16,16],'anchor_from':'top_left','anchor_to':'top_left','offset':[8,7],'layer':5,'bindings':[{'binding_name':'#form_button_texture','binding_name_override':'#texture','binding_type':'collection','binding_collection_name':'form_buttons'},{'binding_name':'#form_button_texture_file_system','binding_name_override':'#texture_file_system','binding_type':'collection','binding_collection_name':'form_buttons'},{'binding_type':'view','source_property_name':"(not (#texture = ''))",'target_property_name':'#visible'}]}}
 ]}}
 # Only our own action controls are specialized; other plugins retain vanilla controls.
 import copy
 action=ui['celestia_button']['controls'][0]['action@common_buttons.light_text_button']
 primary=copy.deepcopy(action)
 expr="((#form_button_text = 'Teleport Acak') or (#form_button_text = 'Mulai Main') or (#form_button_text = 'Buka Peta Web') or (#form_button_text = 'Saya Setuju'))"
 binding={'binding_name':'#form_button_text','binding_type':'collection','binding_collection_name':'form_buttons'}
 action['bindings'] += [binding,{'binding_type':'view','source_property_name':'(not '+expr+')','target_property_name':'#visible'}]
 primary['$default_button_texture']='textures/ui/celestiaui/button_primary'
 primary['bindings'] += [binding,{'binding_type':'view','source_property_name':expr,'target_property_name':'#visible'}]
 ui['celestia_button']['controls'].insert(1,{'primary@common_buttons.light_text_button':primary})
 dump(bed/'ui/server_form.json',ui)

# Original 5x7 display glyphs, not a Mojang font; only used to draw the preview.
GLYPHS={
'A':[14,17,17,31,17,17,17], 'B':[30,17,17,30,17,17,30], 'C':[14,17,16,16,16,17,14],
'D':[30,17,17,17,17,17,30], 'E':[31,16,16,30,16,16,31], 'F':[31,16,16,30,16,16,16],
'G':[14,17,16,23,17,17,15], 'H':[17,17,17,31,17,17,17], 'I':[7,2,2,2,2,2,7],
'J':[7,2,2,2,18,18,12], 'K':[17,18,20,24,20,18,17], 'L':[16,16,16,16,16,16,31],
'M':[17,27,21,21,17,17,17], 'N':[17,25,21,19,17,17,17], 'O':[14,17,17,17,17,17,14],
'P':[30,17,17,30,16,16,16], 'Q':[14,17,17,17,21,18,13], 'R':[30,17,17,30,20,18,17],
'S':[15,16,16,14,1,1,30], 'T':[31,4,4,4,4,4,4], 'U':[17,17,17,17,17,17,14],
'V':[17,17,17,17,17,10,4], 'W':[17,17,17,21,21,21,10], 'X':[17,17,10,4,10,17,17],
'Y':[17,17,10,4,4,4,4], 'Z':[31,1,2,4,8,16,31],
'0':[14,17,19,21,25,17,14], '1':[4,12,4,4,4,4,14], '2':[14,17,1,2,4,8,31],
'3':[30,1,1,14,1,1,30], '4':[2,6,10,18,31,2,2], '5':[31,16,16,30,1,1,30],
'6':[14,16,16,30,17,17,14], '7':[31,1,2,4,8,8,8], '8':[14,17,17,14,17,17,14],
'9':[14,17,17,15,1,1,14], ' ':[0]*7, '.':[0,0,0,0,0,12,12], ',':[0,0,0,0,0,4,8],
';':[0,12,12,0,0,4,8], ':':[0,12,12,0,12,12,0], '/':[1,1,2,4,8,16,16], '-':[0,0,0,31,0,0,0],
'+':[0,4,4,31,4,4,0], '&':[12,18,20,8,21,18,13], '?':[14,17,1,2,4,0,4]
}
def preview(sprites):
 im=Image.new('RGB',(960,540),sea);d=ImageDraw.Draw(im);font=None
 def txt(x,y,s,c=cream):
  # Hand-authored five-by-seven bitmap alphabet for this PNG only.
  for ch in s.upper():
   rows=GLYPHS.get(ch,GLYPHS['?'])
   for yy,row in enumerate(rows):
    for xx in range(5):
     if row & (1 << (4-xx)):d.point((x+xx,y+yy+2),fill=c)
   x+=6
 def line(x,y,w):
  for i in range(x,x+w,6): d.line((i,y,i+2,y),fill=edge)
  mid=x+w//2;d.polygon([(mid,y-3),(mid+3,y),(mid,y+3),(mid-3,y)],fill=aged)
 def frame(x,y,w,h):
  d.rectangle((x,y,x+w,y+h),fill=ink);d.rectangle((x+1,y+1,x+w-1,y+h-1),fill=oak)
  d.rectangle((x+4,y+4,x+w-4,y+h-4),fill=aged);d.rectangle((x+5,y+5,x+w-5,y+h-5),fill=blue)
  for a,b,sx,sy in [(x+2,y+2,1,1),(x+w-2,y+2,-1,1),(x+2,y+h-2,1,-1),(x+w-2,y+h-2,-1,-1)]:
   d.line((a,b,a+9*sx,b),fill=cream);d.line((a,b,a,b+9*sy),fill=cream)
 def button(x,y,w,label,primary=False):
  d.rectangle((x,y,x+w,y+21),fill=ink);d.rectangle((x+1,y+1,x+w-1,y+18),fill=greenlo if primary else oak)
  d.line((x+2,y+1,x+w-2,y+1),fill=green if primary else oakhi);txt(x+8,y+4,label)
 txt(28,17,'CELESTIA EARTH',perihi);txt(28,34,'ASTRAL SEA & WARM OAK ATLAS',slate)
 txt(510,18,'PASPOR PEMAIN  /  ANTARMUKA NON-INVENTORY',cream)
 txt(510,35,'Mockup ilustratif - bukan tangkapan layar klien',slate)
 line(28,57,904)
 txt(28,70,'01  JAVA / DIALOG PAPER',peri);txt(500,70,'02  BEDROCK / FORM JSON UI',peri)
 # Java: intentionally native layout, not a custom atlas panel unavailable in Paper.
 d.rectangle((28,90,460,402),fill=blue)
 txt(150,100,'PASPOR PEMAIN',cream)
 txt(44,119,'Avatar: kepala pemain native, tanpa CMD',slate)
 txt(44,139,'IDENTITAS',peri);txt(44,154,'Nama: Penjelajah   Pangkat: Anggota')
 txt(44,168,'Gelar: Pelaut   Status: Daring / Java')
 txt(44,182,'Waktu main: 24 jam   Lencana: 7')
 line(44,202,398)
 txt(44,212,'EKONOMI & WILAYAH',peri)
 txt(44,227,'Saldo: 24.800   Koin: 120   Tim: Samudra')
 txt(44,241,'Blok klaim tersisa: 1.250')
 line(44,261,398)
 txt(44,271,'PROGRES & PERTARUNGAN',peri)
 txt(44,286,'Kekuatan: 86   Pekerjaan: 2   Vote: 18')
 txt(44,300,'Membunuh: 4   Mati: 2')
 for i,label in enumerate(['Keahlian','Pekerjaan','Misi','Tas','Tim','Peta Dunia']):
  button(44+(i%2)*202,321+(i//2)*25,194,label)
 txt(210,397,'Tutup',slate)
 # Bedrock vertical buttons + scrollbar reflect real SimpleForm structure.
 frame(500,90,432,312)
 d.polygon([(518,98),(914,98),(908,111),(914,124),(518,124),(524,111)],fill=aged)
 txt(665,104,'PASPOR PEMAIN',sea)
 txt(519,136,'IDENTITAS',peri);txt(519,151,'Nama: Penjelajah   Pangkat: Anggota')
 txt(519,165,'Gelar: Pelaut   Status: Daring / Bedrock')
 txt(519,179,'Waktu main: 24 jam   Lencana: 7')
 line(519,198,390)
 txt(519,208,'EKONOMI & WILAYAH',peri)
 txt(519,223,'Saldo: 24.800   Koin: 120   Tim: Samudra')
 txt(519,237,'Blok klaim tersisa: 1.250')
 txt(519,258,'PROGRES & PERTARUNGAN',peri)
 txt(519,273,'Kekuatan: 86   Pekerjaan: 2   Vote: 18')
 txt(519,287,'Membunuh: 4   Mati: 2')
 button(519,311,388,'Keahlian');button(519,337,388,'Pekerjaan');button(519,363,388,'Misi')
 d.rectangle((916,137,919,386),fill=ink);d.rectangle((916,137,919,230),fill=slate)
 txt(28,415,'Dialog native; RP opsional hanya mengubah tombol.',slate)
 txt(500,415,'Gulir untuk Tas, Tim, Peta Dunia, dan Tutup.',slate)
 for i,(title,sub,action) in enumerate([
  ('SAMBUTAN','Jelajahi bumi bersama.','Mulai Main'),('MENU CEPAT','8 pintasan server.','Teleport Acak'),
  ('PETA DUNIA','Squaremap + titik lokasi.','Buka Peta Web'),('BILAH KOORDINAT','X 4 / Y 24 / Z 32 / S','/coords - awalnya mati')]):
  x=28+i*230;d.rectangle((x,444,x+214,446),fill=oakhi);txt(x,453,title,peri);txt(x,468,sub,slate)
  if i<3:button(x,485,214,action,True)
  else:txt(x,490,action,cream)
 txt(28,522,'Data contoh. Font piksel ilustrasi saja; dalam gim tetap memakai font asli Minecraft.',slate)
 im.resize((1920,1080),Image.Resampling.NEAREST).save(ROOT/'celestiaui-preview.png')
if __name__=='__main__': build()
