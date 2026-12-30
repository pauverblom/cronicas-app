#!/usr/bin/env python3
"""Trocea el mapa de la Marca en las teselas que pinta la app (ui/cronica/MapaMarca.kt).

    python3 scripts/generar_mapa.py CARPETA app/src/main/assets/mapa

CARPETA tiene los 12 trozos del diario web de Jorge, m{columna}{fila}.jpg (4 x 3). Salen tres niveles: n0 es el mapa
entero en una sola imagen; n1 y n2, teselas de 512 px a la mitad y a todo el detalle. Necesita Pillow.
"""
import sys
from pathlib import Path

from PIL import Image

LADO = 512
# El mapa mide 10394 x 7087 unidades (las de Hex); los trozos están a 0,7 píxeles por unidad
ANCHO, ALTO = 7276, 4961
PASO_X, PASO_Y = 2598.6 * 0.7, 2362.9 * 0.7

origen, destino = Path(sys.argv[1]), Path(sys.argv[2])
destino.mkdir(parents=True, exist_ok=True)
for viejo in destino.glob("n*.webp"):
    viejo.unlink()

entero = Image.new("RGB", (ANCHO, ALTO))
for col in range(4):
    for fila in range(3):
        trozo = Image.open(origen / f"m{col}{fila}.jpg", formats=["JPEG"])
        entero.paste(trozo, (round(col * PASO_X), round(fila * PASO_Y)))

for nivel, division in ((0, 4), (1, 2), (2, 1)):
    ancho, alto = ANCHO // division, ALTO // division
    imagen = entero if division == 1 else entero.resize((ancho, alto), Image.LANCZOS)
    if nivel == 0:
        imagen.save(destino / "n0.webp", quality=80, method=6)
        continue
    for y in range(0, alto, LADO):
        for x in range(0, ancho, LADO):
            tesela = imagen.crop((x, y, min(x + LADO, ancho), min(y + LADO, alto)))
            tesela.save(destino / f"n{nivel}_{x // LADO}_{y // LADO}.webp", quality=74, method=6)
