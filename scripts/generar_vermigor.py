#!/usr/bin/env python3
"""Dibuja la cuadrícula de hexágonos sobre el mapa de Vermigor y lo trocea en las teselas de la app.

    python3 scripts/generar_vermigor.py Vermigor.jpg app/src/main/assets/mapa

El mapa original (4723 x 3431 px) no trae cuadrícula. La malla se eligió buscando el tamaño y la posición que dejan sus 49
ciudades, castillos y demás puntos lo más cerca posible del centro de un hexágono, cada uno en el suyo. Lo que falta para
centrarlos (22 px de media, 38 como mucho) se consigue estirando el mapa con suavidad alrededor de cada punto; el marco no
se mueve. Solo llevan cuadrícula los hexágonos que están en LeyendaVermigor.kt.

Las unidades son las de Hex.kt. Salen dos niveles: vn0, el mapa entero, y vn1, teselas de 512 px. Necesita Pillow y numpy.
"""
import re
import sys
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

LADO = 512
ANCHO, ALTO = 3376, 2428  # unidades: Mapa.VERMIGOR
PASO_X, PASO_Y, X0, Y0 = 41.919, 48.407, 8.85, 1.389  # Hex.kt
DETALLE = (0.5, 1.5)  # píxeles por unidad de cada nivel
COLUMNAS, FILAS = 81, 51

# De píxeles del original a unidades: ESCALA * p + ORIGEN
ESCALA = np.array([0.6989910468796477, 0.6933255373578179])
ORIGEN = np.array([73.25737775947451, 48.37184268524628])

# Cada punto con nombre: su píxel en el original y su hexágono (columna, fila)
PUNTOS = [
    (2168, 853, 38, 13), (2479, 810, 43, 12), (1985, 1141, 35, 17), (2188, 1101, 38, 17), (2280, 966, 40, 15),
    (3805, 1095, 65, 16), (3652, 1228, 63, 18), (2674, 1200, 46, 18), (2639, 1400, 46, 21), (2432, 1421, 42, 21),
    (3078, 1451, 53, 21), (3334, 1507, 57, 22), (3364, 1569, 57, 23), (3759, 1534, 64, 23), (3681, 1634, 63, 24),
    (2897, 1647, 50, 25), (3157, 1689, 54, 25), (2188, 1727, 38, 26), (1890, 1636, 33, 24), (1414, 1520, 25, 22),
    (1353, 1674, 24, 25), (1840, 1798, 32, 27), (1830, 1861, 32, 28), (858, 1842, 16, 27), (1201, 2062, 21, 30),
    (1413, 2174, 25, 32), (981, 2281, 18, 34), (1611, 2321, 28, 34), (1509, 2492, 27, 36), (1116, 2587, 20, 38),
    (815, 2604, 15, 38), (1216, 2747, 22, 40), (2803, 1889, 48, 28), (2839, 2016, 49, 29), (2703, 2139, 47, 31),
    (2201, 2176, 38, 32), (2877, 2288, 50, 34), (2443, 2323, 42, 34), (2178, 2359, 38, 35), (2309, 2459, 40, 36),
    (2064, 2569, 36, 38), (2473, 2584, 43, 37), (2952, 2403, 51, 35), (3509, 2370, 60, 35), (3651, 2466, 62, 36),
    (3377, 2642, 58, 39), (3809, 1989, 65, 29), (3452, 2079, 59, 30), (2543, 2172, 44, 32),
]

# Aquí el mapa no se mueve: el marco y la rosa de los vientos (medidos en una copia de 1900 px de ancho)
FIJOS = (
    [(x, 175) for x in range(150, 1760, 60)] + [(x, 1140) for x in range(250, 1760, 60)]
    + [(215, y) for y in range(200, 1140, 60)] + [(1725, y) for y in range(200, 1140, 60)]
    + [(390, y) for y in range(150, 560, 60)] + [(300, 340), (480, 340), (240, 350), (520, 350)]
)


def centro(k, r):
    return X0 + k * PASO_X, Y0 + r * PASO_Y + (k % 2) * PASO_Y / 2


def nucleo(a, b):
    d2 = ((a[:, None] - b[None]) ** 2).sum(-1)
    return 0.75 * np.exp(-d2 / 130**2 / 2) + 0.25 * np.exp(-d2 / 52**2 / 2)


def desplazamiento():
    """Cuánto se mueve el mapa, en unidades, en un punto de cada 4."""
    p = np.array(PUNTOS, float)
    destino = np.array([centro(int(k), int(r)) for k, r in p[:, 2:]])
    fijos = np.array(FIJOS, float) * 4723 / 1900 * ESCALA + ORIGEN
    sitios = np.concatenate([destino, fijos])
    mueve = np.concatenate([destino - (p[:, :2] * ESCALA + ORIGEN), np.zeros_like(fijos)])
    pesos = np.linalg.solve(nucleo(sitios, sitios) + np.eye(len(sitios)) * 0.01, mueve)
    y, x = np.mgrid[0:ALTO + 8:4, 0:ANCHO + 8:4]
    return np.stack([nucleo(np.stack([a, b], 1).astype(float), sitios) @ pesos for a, b in zip(x, y)])


def leer(a, y, x):
    """Los valores de [a] en esos puntos, interpolando; fuera, los del borde."""
    y, x = np.clip(y, 0, a.shape[0] - 1.001), np.clip(x, 0, a.shape[1] - 1.001)
    i, j = y.astype(int), x.astype(int)
    fy, fx = (y - i)[..., None], (x - j)[..., None]
    return (a[i, j] * (1 - fx) + a[i, j + 1] * fx) * (1 - fy) + (a[i + 1, j] * (1 - fx) + a[i + 1, j + 1] * fx) * fy


def estirar(original, detalle):
    mueve = desplazamiento()
    ancho, alto = int(ANCHO * detalle), int(ALTO * detalle)
    salida = np.zeros((alto, ancho, 3), np.uint8)
    for desde in range(0, alto, 256):
        y, x = np.mgrid[desde:min(alto, desde + 256), 0:ancho]
        y, x = (y + 0.5) / detalle, (x + 0.5) / detalle
        m = leer(mueve, y / 4, x / 4)
        salida[desde:desde + 256] = leer(
            original, (y - m[..., 1] - ORIGEN[1]) / ESCALA[1] - 0.5, (x - m[..., 0] - ORIGEN[0]) / ESCALA[0] - 0.5
        ).round()
    return Image.fromarray(salida)


def hexagonos():
    """Los que tienen algo apuntado en LeyendaVermigor.kt."""
    kt = Path(__file__).parent.parent / "app/src/main/java/io/github/pauverblom/cronicas/data/cronica/LeyendaVermigor.kt"
    terreno = "".join(re.findall(r'"([^"]*)"', re.search(r"terreno = (.*?),\n", kt.read_text(), re.S)[1]))
    letras = "".join(c * int(n or 1) for c, n in re.findall(r"(\D)(\d*)", terreno))
    assert len(letras) == COLUMNAS * FILAS, len(letras)
    return [divmod(i, FILAS) for i, c in enumerate(letras) if c != "."]


def cuadricula(tam, detalle):
    """Las líneas, como máscara. Se dibujan al doble y se reducen, para que salgan suaves."""
    m = Image.new("L", (tam[0] * 2, tam[1] * 2))
    d = ImageDraw.Draw(m)
    # Las esquinas exactas de la malla, para que coincidan los lados de dos vecinos
    a, b = PASO_X / 3, PASO_Y / 2
    puntas = [(2 * a, 0), (a, b), (-a, b), (-2 * a, 0), (-a, -b), (a, -b)]
    for k, r in hexagonos():
        x, y = centro(k, r)
        p = [((x + dx) * detalle * 2, (y + dy) * detalle * 2) for dx, dy in puntas]
        d.line(p + p[:2], fill=255, width=4)
    return m.resize(tam, Image.BOX)


original, destino = np.asarray(Image.open(sys.argv[1], formats=["JPEG"]).convert("RGB")).astype(np.float32), Path(sys.argv[2])
assert original.shape == (3431, 4723, 3), original.shape
entero = estirar(original, DETALLE[1])
lineas = cuadricula(entero.size, DETALLE[1]).point([int(v * 0.6) for v in range(256)])
entero.paste((58, 40, 24), mask=lineas)

destino.mkdir(parents=True, exist_ok=True)
for viejo in destino.glob("vn*.webp"):
    viejo.unlink()
teselas = [(entero.resize((int(ANCHO * DETALLE[0]), int(ALTO * DETALLE[0])), Image.LANCZOS), "vn0")]
for y in range(0, entero.height, LADO):
    for x in range(0, entero.width, LADO):
        caja = (x, y, min(x + LADO, entero.width), min(y + LADO, entero.height))
        teselas.append((entero.crop(caja), f"vn1_{x // LADO}_{y // LADO}"))
with ThreadPoolExecutor(3) as hilos:
    list(hilos.map(lambda t: t[0].save(destino / f"{t[1]}.webp", quality=82, method=4), teselas))
