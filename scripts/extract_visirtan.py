#!/usr/bin/env python3
"""Saca el bestiario de Visirtán (suplemento G5) a monstruos_visirtan.json y sus dibujos a monstruo_vis_*.webp.

Uso:
    python3 scripts/extract_visirtan.py g5-visirtan.pdf monstruos_visirtan.json app/src/main/assets/ilustraciones

El PDF no está en el repositorio. Necesita pymupdf, pdfimages (poppler) y Pillow.

- El libro usa la CA descendente de la caja roja: se pasa a ascendente con 19 - CA, como hace la caja roja.
- PG: 4,5 por dado de golpe, redondeando hacia abajo, más el bono.
- «pagina» es la página impresa. La magnitud de los ataques y el resumen «especial» están escritos a mano a partir
  del texto, y se comprueba que todos los dados del libro salen en los ataques.
- Hatif, kujata y ma'as wan no tienen ficha: el libro los trata como elementos narrativos.
"""
import json, os, re, subprocess, sys, tempfile, unicodedata
import fitz
from PIL import Image, ImageOps

if len(sys.argv) != 4:
    sys.exit(__doc__)
PDF, SALIDA, ILUS = sys.argv[1:]

# encabezado del libro | nombre | ataques | especial
TABLA = """ABABIL|Ababil|picotazo (1d8), garras (1d4)|nada
AL-MI’RAJ|Al-mi’raj|cornada (1d6 + 1)|nada
Aleshertey|Aleshertey|golpe (1d8 + 1)|nada
ALZAMARAD|Alzamarad|2 golpes (1d6 + 1)|resistencia a la magia (con 1-3 en 1d6 anula el hechizo y recupera 1d6 PG), los proyectiles le hacen el daño mínimo
AMMUT|Ammut|2 zarpazos (1d6), mordisco (2d6 + 1)|se le puede calmar con comida y respeto
ANQA|Anqa|2 picotazos (1d4)|nada
AVISPA DEL DESIERTO|Avispa del desierto|picadura (2d6 + veneno)|veneno (1.ª picadura: +1d3 al daño y salvación contra veneno o -1 al ataque 1d4 turnos; siguientes: salvación o inconsciente; ya inconsciente: salvación o muere en un turno)
BUQ|Buq|2 cornadas (1d8)|nada
BURAQ|Buraq|2 golpes (1d6)|viaja por tierra, mar o aire, lleva hasta 5 jinetes, telepatía; su jinete suma 1d6 al daño con armas de filo y 1d8 con contundentes o lanza
DANDAN|Dandan|mordedura (1d8), coletazo (1d6)|más torpe en agua dulce
Dev|Dev|arma (daño del arma + 1)|no siente dolor, hambre ni sed
DUKHAM|Dukham|2 embestidas (1d6)|inmunidad a las armas no mágicas, los hechizos de viento le hacen el doble de daño, no puede salir de su habitación
ESCORPIÓN DE LAS ARENAS|Escorpión de las arenas|2 garras (1d6), aguijón (1d4 + veneno)|veneno (salvación contra veneno o muerte en 1d6 turnos sin antídoto), detecta vibraciones, acecha bajo la arena
FALAK|Falak|3 mordiscos (1d12), coletazo (1d6)|detecta vibraciones, acecha bajo la arena
GIGANTES DE LA ARENA|Gigante de la arena|arma (2d6)|se confunde con piedras y montículos
GHUL|Ghul|2 garras (1d4), mordedura (1d4 + veneno)|veneno (salvación contra veneno o 1d3 de daño adicional y -1 en combate 1d4 turnos), no es un muerto viviente
HAMA|Hama|picotazo (1d4), garra (1d6 + especial)|parálisis con las garras (salvación contra parálisis o pierde su siguiente asalto), ataca al más herido
HOMBRES CHACAL|Hombre chacal|arma, habitualmente arco o cimitarra (1d8)|+1 a la iniciativa
HOMBRES ESCORPIÓN|Hombre escorpión|2 pinzas (1d10), aguijón (1d8 + veneno)|presa (1d10 automático por turno hasta liberarse), veneno (salvación contra veneno o muerte en 1d6)
HOMBRE SERPIENTE|Hombre serpiente|2 mordiscos (1d8 + veneno)|veneno (salvación contra veneno o muerte en 1d6 turnos), curar heridas graves 2 veces al día, sanar 1 vez al día, habla todos los idiomas
ÍDOLO VIVIENTE|Ídolo viviente|2 garras (2d6), mordisco (2d10)|su magia no se puede disipar
KARKADANN|Karkadann|3 cornadas (2d6)|nada
KUJATA|||
MA´AS WAN|||
Nasnas|Nasnas|arma, generalmente cimitarra (1d8 + 1)|nada
PALIS|Palis|2 garras (1d4)|emboscada (detectarlos pide INT con -2; sin detectar, +4 al ataque y doble daño), duplica la posibilidad de sorprender, visión en la oscuridad
PERI|Peri|golpe (1d3)|2 hechizos al día a elegir: dormir, escudo, hechizar persona, invisibilidad, protección contra el mal, proyectil mágico o ventriloquía; habla todos los idiomas
POLIFEMO|Polifemo|puños o piedras arrojadizas (3d6 o 2d6)|nada
PSEUDODRAGONES|Pseudodragón|mordisco (2d3) o llamarada (1d4; alcance 5/10/15 metros)|1 hechizo al día a elegir: dormir, escudo, hechizar persona, proyectil mágico o ventriloquía
QAZAM|Qazam|arma, generalmente jineta (1d6)|inmunidad a los hechizos que afectan a la consciencia (dormir, hechizar persona), visión en la oscuridad
QUTRUB|Qutrub||
ROC|Roc|2 garras (2d6 + 1), pico (2d8)|nada
SAKINA|Sakina|2 ataques de viento (1d10 + 3; cuerpo a cuerpo o 10/20/25 metros)|controla el viento, tamaño cambiante (1-4 metros)
SERPIENTE ALADA|Serpiente alada|2 mordiscos (1d4 + veneno)|veneno (salvación contra veneno o muerte en 1d6 turnos)
SERT ADAM|Sert adam||
SHADHAVAR|Shadhavar|2 cornadas (1d6)|embestida (si se mueve y ataca en el mismo turno, dobla los dados de daño)
SHARAH|Sharah|garra (1d8) o arma|inmunidad a los hechizos que afectan a la consciencia (dormir, hechizar persona), siempre pierde la iniciativa, se le puede expulsar
SHERA|Shera|golpe (2d6)|se oculta como una duna
SIMURGH|Simurgh|picotazo (1d3), 2 garrazos (1d6)|nada
LOS SOLDADOS PERDIDOS DE ASHUR|Soldado perdido de Ashur|espada (1d6)|inmunidad a los hechizos que afectan a la consciencia (dormir, hechizar persona), se le puede expulsar
THUEBA|Thueba|golpe (1d6 + 1)|nada"""
FORMAS = {
    'Qutrub': [("Qutrub (forma mundana)", "garra (1d4) o arma", "cambio de forma (tarda un turno, en el que cura todo el daño sufrido e ignora el no mágico)"),
               ("Qutrub (forma salvaje)", "2 garras (1d4), mordisco (1d6 + especial)", "mordisco venenoso (salvación contra veneno o 1d6 de daño adicional), se para a devorar a quien mata")],
    'Sert adam': [("Sert adam (forma mundana)", "arma", "cambio de forma (a cambio de su movimiento; recupera 2d6 PG), reconoce a los seres camuflados"),
                  ("Sert adam (forma salvaje)", "2 garras (1d6), mordisco (1d8)", "olfato, sigue rastros como un explorador, reconoce a los seres camuflados")],
    'Thueba': [("Thueba", "golpe (1d6 + 1)", "nada"), ("Thueba de élite", "2 golpes (1d6 + 1)", "nada")],
}
DIBUJOS = {'Escorpión de las arenas': '004-142', 'Pseudodragón': '008-345', 'Sharah': '010-459', 'Soldado perdido de Ashur': '011-491'}

slug = lambda s: re.sub(r'[^a-z0-9]+', '_', unicodedata.normalize('NFD', s.lower()).encode('ascii', 'ignore').decode()).strip('_')

def limpia(t):
    t = re.sub(r'([ﬁﬂ]) ?', lambda m: {'ﬁ': 'fi', 'ﬂ': 'fl'}[m[1]], t)
    return re.sub(r'\s+', ' ', t).strip()

def une(ls):
    o = ''
    for t in map(limpia, ls):
        o = o[:-1] + t if re.search(r'[a-záéíóúñü]-$', o) else (o + ' ' + t).strip()
    return o

doc = fitz.open(PDF)
L = []  # (página impresa, columna, y, texto)
for i, pg in enumerate(doc):
    q = []
    for b in pg.get_text('dict')['blocks']:
        for l in b.get('lines', []):
            t = ''.join(s['text'] for s in l['spans'])
            if t.strip() and l['spans'][0]['size'] > 9:
                q.append((0 if l['bbox'][0] < pg.rect.width / 2 - 10 else 1, round(l['bbox'][1]), t))
    L += [(73 + i, *x) for x in sorted(q)]

filas = [f.split('|') for f in TABLA.split('\n')]
cortes = []
desde = 0
# HATIF no está en la tabla, pero corta el texto de HAMA
for h in sorted([f[0] for f in filas] + ['HATIF'], key=lambda h: next(i for i, l in enumerate(L) if limpia(l[3]).startswith(h + ':'))):
    k = next(i for i, l in enumerate(L) if limpia(l[3]).startswith(h + ':'))
    cortes.append((h, k))
bloques = {h: L[k:(cortes[j + 1][1] if j + 1 < len(cortes) else len(L))] for j, (h, k) in enumerate(cortes)}

CAMPOS = {'CA': 'ca', 'Dados de golpe': 'dg', 'Movimiento': 'movimiento', 'Ataques': 'atq', 'Daño': 'dano', 'Salvación': 'salvacion',
          'Moral': 'moral', 'Valor de tesoro': 'tesoro', 'Valor del tesoro': 'tesoro', 'Valor PX': 'px', 'Alineamiento': 'alineamiento'}

def analiza(ls):
    """(textos, fichas): separa los bloques de datos del texto corrido."""
    textos, fichas, cur, st, ult, ant = [], [], [], None, None, None
    for p, c, y, t in ls:
        m = re.match(r'(' + '|'.join(CAMPOS) + r'):\s*(.*)', limpia(t))
        if m:
            k = CAMPOS[m[1]]
            if k == 'ca':
                st = {}
                fichas.append(st)
                if cur: textos.append(une(cur)); cur = []
            assert k not in st, (st, t)
            st[k] = m[2]; ult = k
        elif st is not None and ult != 'alineamiento':
            st[ult] = une([st[ult], t])
        elif re.match(r'FORMA (MUNDANA|SALVAJE)|THUEBA DE ÉLITE', limpia(t)):
            if cur: textos.append(une(cur)); cur = []
        else:
            if cur and ant and ant[:2] == (p, c) and y - ant[2] > 16:
                textos.append(une(cur)); cur = []
            cur.append(t)
        ant = (p, c, y)
    if cur: textos.append(une(cur))
    o = []
    for t in textos:  # párrafos partidos por un salto de columna
        if o and not re.search(r'[.:?»]$', o[-1]): o[-1] = une([o[-1], t])
        else: o.append(t)
    return o, fichas

def pg(dg):
    m = re.fullmatch(r'(\d+)(?: \+ (\d+))?', dg)
    return int(m[1]) * 9 // 2 + int(m[2] or 0)

res = []
def add(nombre, ataques, especial, st, pagina, texto, grupo=None):
    dados = lambda s: set(re.findall(r'\d+d\d+', s))
    assert dados(st['dano'] + ' ' + st['atq']) <= dados(ataques), (nombre, st, ataques)
    e = dict(id='vis_' + slug(nombre), nombre=nombre)
    if grupo: e['grupo'] = grupo
    e.update(origen='Visirtán', pagina=pagina, ca=str(19 - int(st['ca'])), dg=st['dg'], pg=pg(st['dg']), ataques=ataques,
             especial=especial, movimiento=st['movimiento'] + ('' if 'metros' in st['movimiento'] else ' metros'), salvacion=st['salvacion'],
             moral=st['moral'], tesoro='ninguno' if st['tesoro'] == '--' else re.sub(r'(\d)dinares', r'\1 dinares', st['tesoro']),
             alineamiento={'neutral': 'N', 'legal': 'L', 'caótico': 'C'}[st['alineamiento']], px=st['px'], texto=texto, dibujo=None, compartido=False)
    res.append(e)

for h, nombre, ataques, especial in filas:
    if not nombre: continue
    ls = bloques[h]
    textos, fichas = analiza(ls)
    textos[0] = re.sub('^' + re.escape(h) + r': ?', '', textos[0]); textos[0] = re.sub(r'\w', lambda m: m[0].upper(), textos[0], count=1)
    formas = FORMAS.get(nombre, [(nombre, ataques, especial)])
    assert len(fichas) == len(formas), (nombre, len(fichas))
    for (n, a, e), st in zip(formas, fichas):
        add(n, a, e, st, ls[0][0], textos, nombre if len(formas) > 1 else None)

# ‘Easef: el libro remite a los valores de la Sombra del manual básico (caja roja, página 176 de su PDF)
ini = next(i for i, l in enumerate(L) if limpia(l[3]).startswith('‘Easef:'))
fin = next(i for i, l in enumerate(L) if l[3].startswith('ABABIL'))
tx, _ = analiza(L[ini:fin]); tx[0] = tx[0].replace('‘Easef: es hecho', 'Es hecho')
add('‘Easef', 'toque (1d4 + especial)', 'drenar fuerza (cada golpe quita 1 de FUE durante 8 asaltos; con 0, la víctima se vuelve una sombra), suele actuar primero (1-5 en 1d6), solo le dañan la magia, el fuego o el metal consagrado, inmunidad a dormir y hechizar monstruo, no es un muerto viviente',
    dict(ca='7', dg='2 + 2', dano='1d4', atq='', movimiento='9 metros', salvacion='G2', moral='12', tesoro='500 mo', px='35', alineamiento='caótico'), 73, tx)
E_ = res[-1]
E_['pg'] = 14  # el que imprime la caja roja
E_['nota'] = 'El libro de Visirtán no da sus datos: remite a los de la Sombra de la caja roja, que son estos.'

por = {e['nombre']: e for e in res}
os.makedirs(ILUS, exist_ok=True)
with tempfile.TemporaryDirectory() as tmp:
    subprocess.run(['pdfimages', '-png', '-p', PDF, tmp + '/v'], check=True)
    for n, i in DIBUJOS.items():
        a = ImageOps.invert(Image.open(f'{tmp}/v-{i}.png').convert('L')).point(lambda v: 0 if v < 14 else min(255, round(v * 1.1)))
        a = a.crop(a.getbbox())
        if a.height > 480: a = a.resize((round(a.width * 480 / a.height), 480), Image.LANCZOS)
        o = Image.new('RGBA', a.size, (0, 0, 0, 0)); o.putalpha(a)
        por[n]['dibujo'] = 'monstruo_' + por[n]['id']
        o.save(f"{ILUS}/{por[n]['dibujo']}.webp", 'WEBP', quality=60, alpha_quality=50, method=4)
res.sort(key=lambda e: slug(e['nombre']))
assert len({e['id'] for e in res}) == len(res)
json.dump(res, open(SALIDA, 'w'), ensure_ascii=False, indent=1)
print(len(res), 'criaturas,', len(DIBUJOS), 'dibujos')
