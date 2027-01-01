#!/usr/bin/env python3
"""Saca el bestiario de los dos reglamentos a monstruos.json y sus dibujos a ilustraciones/monstruo_*.webp.

Uso (desde la raíz del repositorio):
    python3 scripts/extract_monstruos.py LORE/Cronicasdelamarca.pdf LORE/caja_roja.pdf \\
        app/src/main/assets/monstruos.json app/src/main/assets/ilustraciones

Necesita pymupdf, pdfimages (poppler) y Pillow. Las páginas son las del PDF, no las impresas.

- Crónicas de la Marca manda: todas sus fichas y una por cada variante de sus tablas (dragones, osos, elementales...).
- De la caja roja solo entra lo que Crónicas no tiene, con la CA ascendente que el libro da entre corchetes.
- PG: media de los dados de golpe (Crónicas) o la media impresa (caja roja).
- «dibujo» es nulo si ningún libro dibuja la criatura; varias variantes pueden compartir dibujo.
"""
import warnings;warnings.filterwarnings('ignore')
import fitz,glob,json,os,re,subprocess,sys,tempfile,unicodedata

if len(sys.argv) != 5:
    sys.exit(__doc__)
PC, PJ, SALIDA, ILUS = sys.argv[1:]
C = fitz.open(PC)
J = fitz.open(PJ)

def lineas(doc,pn):
    """(col,y,x,size,font,text) en orden de lectura"""
    pg=doc[pn-1];W=pg.rect.width;out=[]
    for b in pg.get_text('dict')['blocks']:
        for l in b.get('lines',[]):
            t=''.join(s['text'] for s in l['spans'])
            if not t.strip():continue
            s=l['spans'][0];x0,y0,x1,y1=l['bbox']
            out.append((0 if x0<W/2-5 else 1,round(y0),round(x0),round(s['size'],1),s['font'],t,x1))
    return sorted(out)
cl=lambda t:re.sub(r'\s+',' ',t).strip()
def une(ls):
    o=''
    for t in ls:
        t=cl(t)
        o=(o[:-1]+t) if re.search(r'[a-záéíóúñü]-$',o) and re.match(r'[a-záéíóúñü]',t) else (o+' '+t).strip()
    return o
def parrafos(ls):
    """ls: (p,c,y,txt,bold)"""
    ps=[];cur=[];ant=None
    for p,c,y,t,b in ls:
        nuevo=ant and ((ant[0],ant[1])==(p,c) and y-ant[2]>14)
        if nuevo and cur: ps.append(une(cur));cur=[]
        cur.append(t);ant=(p,c,y)
    if cur: ps.append(une(cur))
    return [x for x in ps if x]
slug=lambda s:re.sub(r'[^a-z0-9]+','_',unicodedata.normalize('NFD',s.lower()).encode('ascii','ignore').decode()).strip('_')
KEY=r'(Número de criaturas|Tamaño|DG|Movimiento|CA|Ataques?|Especial|Salvación|Inteligencia|Alineamiento|Tipo|Moral|Valor de tesoro|Valor PX)\s*:\s*(.*)'
def leer(doc,a,b,minh):
    out=[]
    for p in range(a,b+1):
        for c,y,x,s,f,t,x1 in lineas(doc,p):
            if 'UnZ' in f:
                if s>=minh:
                    if s<20: out.append({'n':cl(t),'p':p,'h':s,'ls':[]})
                continue
            if s<=9.6 or not out: continue
            out[-1]['ls'].append((p,c,y,t,'Bold' in f))
    return out
def pgm(dg):
    m=re.match(r'(\d+)\s*\(d(\d+)\)',dg)
    return int(int(m[1])*(int(m[2])+1)/2) if m else None
res=[]
def add(nombre,o,pag,st,texto,grupo='',id=None):
    e=dict(id=('' if o=='Crónicas' else 'cr_')+slug(id or nombre),nombre=nombre,grupo=grupo,origen='Crónicas de la Marca' if o=='Crónicas' else 'Caja roja',pagina=pag)
    e.update(st);e['texto']=texto;res.append(e);return e
N={'Número de criaturas':'numero','Tamaño':'tamano','DG':'dg','Movimiento':'movimiento','CA':'ca','Ataque':'ataques','Ataques':'ataques','Especial':'especial','Salvación':'salvacion','Inteligencia':'inteligencia','Alineamiento':'alineamiento','Tipo':'tipo','Moral':'moral','Valor de tesoro':'tesoro','Valor PX':'px','Número':'numero','Valor tesoro':'tesoro'}
fix=lambda st:{**{k:v.rstrip(' .') if k!='ataques' else v for k,v in st.items()},'pg':pgm(st.get('dg',''))}
grupos={}
for m in leer(C,164,199,14):
    st={};body=[];k=None
    for l in m['ls']:
        mm=re.match(KEY,cl(l[3])) if 'px' not in st or k!='fin' else None
        if k=='fin': body.append(l);continue
        if mm:
            k=N[mm[1]]
            if k in st and k=='ataques': k='especial'
            st[k]=mm[2]
            if k=='px': k='fin'
        elif k: st[k]=une([st[k],l[3]])
        else: body.append(l)
    if st: add(m['n'],'Crónicas',m['p'],fix(st),parrafos(body))
    grupos[m['n']]=(m['p'],parrafos(body))
# tablas
def tabla(doc,p,rotulos,bbox=None):
    """filas reconstruidas por columnas a partir de la posición de los encabezados"""
    L=[l for l in doc[p-1].get_text('dict')['blocks'] for l in l.get('lines',[])]
    it=[((l['bbox'][0]+l['bbox'][2])/2,(l['bbox'][1]+l['bbox'][3])/2,l['spans'][0]['size'],l['spans'][0]['font'],cl(''.join(s['text'] for s in l['spans']))) for l in L]
    it=[i for i in it if i[2]<=9.6 and i[4]]
    t=[t for t in doc[p-1].find_tables().tables if len(t.rows)>8][0]
    xs=[]
    for n in rotulos: xs.append(next(i[0] for i in it if slug(i[4])==slug(n)))
    filas={}
    for r in t.rows[1:]:
        y0,y1=r.bbox[1],r.bbox[3]
        f=[i for i in it if y0<=i[1]<y1]
        lab=min(f,key=lambda i:i[0]);c=[[] for _ in rotulos]
        for i in sorted(f,key=lambda i:i[1]):
            if i is lab: continue
            # una línea que abarca varias columnas no debería existir
            j=min(range(len(xs)),key=lambda j:abs(xs[j]-i[0]));c[j].append(i[4])
        filas[lab[4]]=[une(x) for x in c]
    return [{k:v[j] for k,v in filas.items()} for j in range(len(rotulos))]
def tc(p,rot,nombres,g):
    pag,tx=grupos[g]
    for r,n,st in zip(rot,nombres,tabla(C,p,rot)):
        st={N[k.strip()]:v for k,v in st.items()}
        prop=[t for t in tx if re.match(re.escape(n)+r'\b|'+re.escape(r)+r':',t,re.I) or t.lower().startswith(n.lower().replace('gigante de ','gigantes de ').replace('gigantes de piedra','gigantes de la piedra')+':')]
        gen=[t for t in tx if not re.match(r'(Elemental|Gigantes|Gólem) de[^:]{2,20}:|(Negro|Pardo|Polar|Cavernas):',t)]
        yield n,pag,st,prop,gen
ESC=lambda s,i:s.split('/')[i] if '/' in s and len(s.split('/'))==3 else s
for g,p,rot,nom in [('Animales comunes',164,['Águila','Búho','Comadreja','Cuervo','Gato','Sapo'],None),('Arañas',165,['Pequeña','Mediana','Grande'],['Araña pequeña','Araña mediana','Araña grande']),('Dragón',171,['Blanco','Negro','Verde','Azul','Rojo','Dorado'],['Dragón blanco','Dragón negro','Dragón verde','Dragón azul','Dragón rojo','Dragón dorado']),('Elemental',173,['Agua','Aire','Fuego','Tierra'],['Elemental de agua','Elemental de aire','Elemental de fuego','Elemental de tierra']),('Gigantes',178,['Colinas','Piedra','Escarcha','Fuego','Nubes','Tormentas'],['Gigante de las colinas','Gigante de piedra','Gigante de la escarcha','Gigante de fuego','Gigante de las nubes','Gigante de las tormentas']),('Gólem',180,['Carne','Arcilla','Piedra','Hierro'],['Gólem de carne','Gólem de arcilla','Gólem de piedra','Gólem de hierro']),('Oso',191,['Negro','Pardo','Polar','Cavernas'],['Oso negro','Oso pardo','Oso polar','Oso de las cavernas'])]:
    for n,pag,st,prop,gen in tc(p,rot,nom or rot,g):
        if g=='Elemental':
            for i,t in enumerate(['menor','medio','mayor']):
                s=dict(st)
                for k in ('dg','ca','px','tesoro'): s[k]=ESC(st[k].replace(' (d8)',''),i)+(' (d8)' if k=='dg' else '')
                s['ataques']=re.sub(r'(\d+d\d+)/(\d+d\d+)/(\d+d\d+)',lambda m:'('+m[i+1]+')',st['ataques'])
                add(f'{n} {t}','Crónicas',p,fix(s),prop+gen,g)
        else: add(n,'Crónicas',p,fix(st),prop+gen,g)
# hidra por cabezas
h=next(e for e in res if e['nombre']=='Hidra');res.remove(h)
vt=h['tesoro'].split('/');px=h['px'].split('/')
for i,c in enumerate(range(5,13)):
    s={k:h[k] for k in ('numero','tamano','movimiento','especial','salvacion','inteligencia','alineamiento','tipo','moral')}
    s.update(dg=f'{c} (d8)',ca=str(10+c),ataques=f'{c} cabezas, mordisco (1d10)',tesoro=vt[i],px=px[i])
    add(f'Hidra de {c} cabezas','Crónicas',h['pagina'],fix(s),h['texto'],'Hidra')
# espumario
a=next(e for e in res if e['nombre']=='Aboleth')
ie=next(i for i,t in enumerate(a['texto']) if t.startswith('Espumario;'));a['texto'].pop(ie)
add('Espumario','Crónicas',164,dict(tamano='mediano',dg='2 (d8)',pg=9,alineamiento='N',movimiento='10 metros nadando',ca='13',salvacion='F',moral='7',tesoro='ninguno',px='36',ataques='mordisco (1d6)',especial='nada'),[next(t for t in a['texto'] if 'espumario' in t)])
nc=len(res)
# caja roja: solo lo que falta
CJ=leer(J,145,178,11)
AL={'Neutral':'N','Caótico':'C','Legal':'L'}
def ficha(b):
    m=re.search(r'CA (-?\d+) \[(\d+)\], DG (.+?)(?: \((\d+) pg[^)]*\))?, ATQ (.+?), BA ([^,]+), MV (.+?), TS ([^,]+), ML ([^,]+), VT (.+?), AL ([^,]+), PX ([\d.]+)',b)
    return m and dict(ca=m[2],dg=m[3],pg=int(m[4]) if m[4] else (1 if m[3].startswith('1 pg') else None),ataques=m[5],ba=m[6],movimiento=m[7].replace('metros','m').strip()+' m',salvacion=m[8],moral=m[9],tesoro=m[10],alineamiento=AL.get(m[11],m[11]),px=m[12])
FALTAN={'Berserker':0,'Bocón barbotante':0,'Cíclope':0,'Chillón':0,'Dragón tortuga':0,'Escorpión gigante':0,'Gusano carroñero':0,'Hormiga gigante':0,'Lamia':0,'Mimeto':0,'Ojo tirano':0,'Pudin negro':0,'Lobos gigantes':('Lobo gigante','Lobo'),'Rata común':('Rata común','Rata'),'Araña cangrejo':('Araña cangrejo','Arañas'),'Viuda negra':('Viuda negra','Arañas'),'Tarántula gigante':('Tarántula gigante','Arañas')}
for s in ('Cobra escupidora','Corredora gigante','Víbora con orificios','Serpiente marina','Cascabel gigante','Pitón de las rocas'): FALTAN[s]=(s,'Serpiente')
for s in ('Tiburón toro','Tiburón mako','Tiburón blanco'): FALTAN[s]=(s,'Tiburón')
vis=set()
for i,m in enumerate(CJ):
    if m['n'] not in FALTAN: continue
    L=m['ls'];j=next(k for k,l in enumerate(L) if re.search(r'CA -?\d+ ?\[',l[3]));b='';k=j
    while not re.search(r'PX [\d.]+\.?$',b): b=une([b,L[k][3]]);k+=1
    st=ficha(b);assert st,(m['n'],b)
    nn,g=FALTAN[m['n']] or (m['n'],'');vis.add(m['n'])
    add(nn,'caja',m['p'],st,parrafos(L[:j]+L[k:]),g)
assert vis==set(FALTAN), set(FALTAN)-vis
def tj(p,rot): return tabla(J,p,rot)
fel={m['n']:parrafos(m['ls']) for m in CJ}
for n,st in zip(['León','León montañés','Pantera','Tigre','Dientes de sable'],tj(157,['León','León montañés','Pantera','Tigre','Dientes de sable'])):
    if n!='Tigre': add(n,'caja',157,ficha('CA %s, DG %s, ATQ %s, BA %s, MV %s, TS %s, ML %s, VT %s, AL %s, PX %s'%tuple(st[k] for k in ('CA','DG','ATQ','BA','MV','TS','ML','VT','AL','PX'))),fel[n],'Felinos')
for n,st in zip(['madera','carne','ámbar','bronce'],tj(159,['Madera','Carne','Ámbar','Bronce'])):
    if n!='carne': add('Gólem de '+n,'caja',159,ficha('CA %s, DG %s, ATQ %s, BA %s, MV %s, TS %s, ML %s, VT %s, AL %s, PX %s'%tuple(st[k] for k in ('CA','DG','ATQ','BA','MV','TS','ML','VT','AL','PX'))),fel['Golem de '+n],'Gólem')

# ---------- correcciones y limpieza ----------
def junta(ps):
    o=[]
    for t in ps:
        if o and (not re.match(r'[A-ZÁÉÍÓÚÑ¿¡«"(\d]',t) or not re.search(r'[.:!?»)]$',o[-1])): o[-1]=une([o[-1],t]).replace(' .','.')
        else: o.append(t)
    return o
GEN={'pequeña':'pequeño','mediana':'mediano','media':'mediano'}
for e in res:
    e['texto']=junta(e['texto'])
    e['px']=e['px'].rstrip('.')
    for k in ('tamano','tipo','ataques','especial','tesoro','inteligencia','movimiento'):
        if e.get(k): e[k]=e[k][0].lower()+e[k][1:]
    if 'tamano' in e: e['tamano']=GEN.get(e['tamano'],e['tamano'])
    if 'ba' in e:
        e['movimiento']=e['movimiento'].replace('30 nadando, 20 en tierra m','20 m en tierra, 30 m nadando').replace('9 levitando m','9 m levitando')
        if re.fullmatch(r'[\d.]+',e['tesoro']): e['tesoro']+=' mo'
    e.pop('grupo') if not e['grupo'] else None
P={e['nombre']:e for e in res}
P['Moho amarillo'].update(dg='1 pg',pg=1)
# El manual imprime «DG: (d8)», sin el número. Otras criaturas de 10 PX tienen 2 DG.
P['Zombi'].update(dg='2 (d8)',pg=9,nota='El manual no imprime el número de dados de golpe; se han puesto 2 por su valor de 10 PX.')
P['Gigante de las nubes']['especial']='levitar, visión en la oscuridad'

# La caja roja no trae lista de habilidades: este resumen está escrito a mano a partir de su texto.
ESPECIAL_CAJA={
 "cr_arana_cangrejo": "camuflaje (sorprende con 1-4 en 1d6 en su primer ataque), veneno (salvación contra veneno con +2 o muerte en 1d4 asaltos)",
 "cr_berserker": "furia (pelea hasta la muerte, puede atacar a los suyos), +2 al daño contra humanos y humanoides",
 "cr_bocon_barbotante": "hasta 6 escupitajos ácidos por asalto, engullir (daño de 5 mordiscos por asalto hasta liberarse)",
 "cr_cascabel_gigante": "veneno (salvación contra veneno o muerte en 1d6 asaltos), ataca dos veces por asalto",
 "cr_chillon": "alarma (reacciona a la luz a 20 metros y al movimiento a 10; con 4-6 en 1d6 por asalto llega un monstruo errante en 2d6 asaltos)",
 "cr_ciclope": "un solo ojo (-2 a sus ataques), lanzar rocas hasta 60 metros, maldición una vez por semana (salvación contra conjuros)",
 "cr_cobra_escupidora": "escupir veneno hasta 2 metros (salvación contra veneno o ceguera), veneno al morder (salvación contra veneno o muerte en 1d10 turnos)",
 "cr_corredora_gigante": "muy veloz, sin veneno",
 "cr_dientes_de_sable": "nada",
 "cr_dragon_tortuga": "aliento de vapor 3 veces al día (30 x 15 metros, daño igual a sus puntos de golpe actuales)",
 "cr_escorpion_gigante": "si acierta con una pinza, +2 al ataque con el aguijón; veneno (salvación contra veneno o muerte en 1d4 asaltos)",
 "cr_golem_de_ambar": "rastrear, detectar criaturas invisibles a 20 metros",
 "cr_golem_de_bronce": "calor (+1d10 al daño de su golpe salvo resistencia al fuego), sangre ardiente (quien lo hiera con arma cortante: salvación contra armas de aliento o 2d6), inmunidad al fuego",
 "cr_golem_de_madera": "-1 a la iniciativa, inmunidad al frío, vulnerabilidad al fuego (-2 a la salvación y +1 al daño que recibe)",
 "cr_gusano_carronero": "trepar por paredes y techos, parálisis (salvación contra parálisis; dura 2d4 turnos), devora al paralizado en 3 asaltos si no lo atacan",
 "cr_hormiga_gigante": "ataca en grupos (14d6), ácido fórmico (1d4 extra)",
 "cr_lamia": "ilusiones, hechizar persona, disipar magia y dormir a voluntad; cada golpe quita 1 de SAB (con 3 de SAB la víctima es su esclava)",
 "cr_leon": "olfato fino, caza en manada",
 "cr_leon_montanes": "nada",
 "cr_lobo_gigante": "rastrear",
 "cr_mimeto": "imitar objetos, tentáculos pegajosos, inteligente",
 "cr_ojo_tirano": "campo antimagia frontal (20 metros), 10 ojos con rayos (máximo 4 por objetivo): hechizar persona, hechizar monstruo, dormir, telequinesis, de la carne a la piedra, desintegrar, causar miedo, maldición, causar heridas graves, conjuro de muerte; cada tentáculo tiene CA 12 y 12 PG",
 "cr_pantera": "trepar a los árboles",
 "cr_piton_de_las_rocas": "constricción (tras acertar, 2d4 adicionales por asalto)",
 "cr_pudin_negro": "solo le daña el fuego, se divide con los demás ataques (pudin nuevo de 2 DG que causa 1d8), disuelve metal y madera en un turno, pasa por grietas y techos",
 "cr_rata_comun": "ataca en grupos de 5-10, trepa e intenta derribar, enfermedad",
 "cr_serpiente_marina": "nadar, veneno (salvación contra veneno o muerte en 1d10 asaltos)",
 "cr_tarantula_gigante": "veneno mágico (espasmos 2d6 asaltos: -4 a sus ataques y +4 a quien le ataque), contagioso a quien lo vea (salvación contra conjuros)",
 "cr_tiburon_blanco": "puede destruir embarcaciones pequeñas",
 "cr_tiburon_mako": "cambia de presa de repente",
 "cr_tiburon_toro": "embestida (salvación contra parálisis o aturdido 3 asaltos)",
 "cr_vibora_con_orificios": "siempre gana la iniciativa, infravisión, sensores de calor a 30 metros, veneno (salvación contra veneno o muerte en 1d10 asaltos)",
 "cr_viuda_negra": "telaraña (como el conjuro), veneno (salvación contra veneno o muerte en un turno)"
}
for e in res:
    if e['id'] in ESPECIAL_CAJA: e['especial']=ESPECIAL_CAJA[e['id']]

# ---------- dibujos: (libro, página, número de imagen de pdfimages) ----------
D={}
def dib(libro,s):
    for par in s.strip().split(';'):
        n,i=par.strip().split('=');D[n.strip()]=(libro,i.strip())
dib('c',"""Aboleth=164-002;Ankheg=165-005;@Arañas=165-006;Arpía=166-009;Banshee=166-010;Basilisco=167-013;Bodak=167-014;Cocatriz=168-017;
Cubo gelatinoso=169-020;Doppelganger=169-021;@Dragón=171-026;Dríada=172-029;@Elemental de tierra=173-032;Espectro=174-035;Esqueleto=175-038;Estirge=175-039;
Ettin=175-040;Fantasma=176-043;Gárgola=176-044;@Gigantes=177-047;Gnoll=178-050;Goblin=179-053;@Gólem=179-054;Grifo=180-057;Hada=181-060;@Hidra=181-061;
Hombre-lagarto=182-064;Kobold=183-067;Kraken=183-068;Licántropo=184-071;Liche=184-072;Lobo=185-075;Mantícora=186-078;Medusa=186-079;Minotauro=187-082;
Monstruo corrosivo=188-085;Momia=188-086;Necrófago=189-089;Ogro=189-090;Orco=190-093;Osgo=190-094;@Oso=191-097;Oso lechuza=191-098;Otiugh=192-101;Quimera=193-104;
Rata gigante=193-105;Serpiente=194-108;Sombra=194-109;Sahuagin=194-110;Tiburón=195-113;Tigre=195-114;Treant=196-117;Tiranosaurio rex=196-118;Trol=197-121;
Unicornio=198-124;Vampiro=198-125;Zombi=199-128""")
dib('j',"""@Arañas gigantes=146-008;Berserker=147-016;Bocón barbotante=147-018;Cíclope=148-022;Chillón=148-024;Cieno gris=148-026;Draco=150-038;Dragón tortuga=152-046;
@Elementales=153-052;Escorpión gigante=154-056;León=157-072;Gusano carroñero=160-092;Hobgoblin=162-102;Hormiga gigante=162-106;Incorpóreo=163-110;Jalea ocre=163-112;
Lamia=165-124;Lobo gigante=167-132;Lodo verde=167-134;Mimeto=168-140;Moho amarillo=169-148;Necrario=170-160;Ojo tirano=171-164;Pudin negro=174-182;Rata común=175-188;
@Serpientes=175-192;@Tiburones=177-200;Thoul=178-206""")
def clave(e):
    n=e['nombre'];g=e.get('grupo','');caja='ba' in e
    if n in D: return n
    if caja: return {'Arañas':'@Arañas gigantes','Serpiente':'@Serpientes','Tiburón':'@Tiburones'}.get(g)
    if g=='Elemental': return '@Elemental de tierra' if 'tierra' in n else '@Elementales'
    return '@'+g if '@'+g in D else None
ALTO=480
usados={}
for e in res:
    k=clave(e);e['dibujo']=None
    if k:
        usados.setdefault(k,[]).append(e);e['dibujo']='monstruo_'+slug(k)
assert set(usados)==set(D), set(D)-set(usados)
for v in usados.values():
    for e in v: e['compartido']=len(v)>1
from PIL import Image, ImageOps

def tinta(im,fuerza):
    """Solo la tinta: negro con la opacidad del trazo, así pesa menos y el papel lo pone la app."""
    a=ImageOps.invert(im.convert('L')).point(lambda v:0 if v<14 else min(255,round(v*fuerza)))
    a=a.crop(a.getbbox())
    if a.height>ALTO: a=a.resize((round(a.width*ALTO/a.height),ALTO),Image.LANCZOS)
    o=Image.new('RGBA',a.size,(0,0,0,0));o.putalpha(a)
    return o

os.makedirs(ILUS,exist_ok=True)
with tempfile.TemporaryDirectory() as tmp:
    ps=[subprocess.Popen(['pdfimages','-f',str(a),'-l',str(z),'-png','-p',pdf,os.path.join(tmp,l)]) for l,pdf,a,z in (('c',PC,164,199),('j',PJ,145,178))]
    assert all(p.wait()==0 for p in ps)
    for k,(l,i) in D.items():
        # Los dibujos de la caja roja son de línea muy fina: se refuerzan un poco
        f=2.2 if k=='Incorpóreo' else 1.4 if l=='j' else 1
        tinta(Image.open(os.path.join(tmp,f'{l}-{i}.png')),f).save(os.path.join(ILUS,'monstruo_'+slug(k)+'.webp'),'WEBP',quality=60,alpha_quality=50,method=4)
res.sort(key=lambda e:slug(e['nombre']))
assert len({e['id'] for e in res})==len(res)
for e in res:
    assert e['nombre'] and re.fullmatch(r'\d+',e['ca']) and e['pg'] and e['ataques'] and e['texto'],e
json.dump(res,open(SALIDA,'w'),ensure_ascii=False,indent=1)
print(len(res),'criaturas,',sum(1 for e in res if e['dibujo']),'con dibujo,',sum(1 for e in res if e.get('compartido')),'compartido,',len(D),'dibujos')
print('sin dibujo:',', '.join(e['nombre'] for e in res if not e['dibujo']))
