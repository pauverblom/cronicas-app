#!/usr/bin/env python3
"""Trocea el mapa de la Marca en las teselas que pinta la app (ui/cronica/MapaMarca.kt).

    python3 scripts/generar_mapa.py PlanoHexagonos.tif app/src/main/assets/mapa

Parte del mapamundi original, de 10394 x 7087 píxeles: uno por unidad de Hex. Salen tres niveles: n0 es el mapa entero en
una sola imagen; n1 y n2, teselas de 512 px a la mitad y a todo el detalle. Necesita Pillow.
"""
import io
import sys
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

from PIL import Image, ImageCms

LADO = 512
ANCHO, ALTO = 10394, 7087

Image.MAX_IMAGE_PIXELS = None
origen, destino = Path(sys.argv[1]), Path(sys.argv[2])
entero = Image.open(origen, formats=["TIFF"])
assert entero.size == (ANCHO, ALTO), entero.size
# El original está en Adobe RGB, y la app pinta en sRGB
if perfil := entero.info.get("icc_profile"):
    entero = ImageCms.profileToProfile(entero, io.BytesIO(perfil), ImageCms.createProfile("sRGB"), outputMode="RGB")

destino.mkdir(parents=True, exist_ok=True)
for viejo in destino.glob("n*.webp"):
    viejo.unlink()

teselas = []
for nivel, division in ((0, 4), (1, 2), (2, 1)):
    ancho, alto = ANCHO // division, ALTO // division
    imagen = entero if division == 1 else entero.resize((ancho, alto), Image.LANCZOS)
    if nivel == 0:
        teselas.append((imagen, "n0"))
        continue
    for y in range(0, alto, LADO):
        for x in range(0, ancho, LADO):
            tesela = imagen.crop((x, y, min(x + LADO, ancho), min(y + LADO, alto)))
            teselas.append((tesela, f"n{nivel}_{x // LADO}_{y // LADO}"))

with ThreadPoolExecutor(3) as hilos:
    list(hilos.map(lambda t: t[0].save(destino / f"{t[1]}.webp", quality=82, method=4), teselas))
