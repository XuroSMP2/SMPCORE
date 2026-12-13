#!/usr/bin/env python3
"""
Minecraft packt Schrift-Zeichen in 256x256-Atlanten. Ist ein Bitmap-Zeichen groesser, wird es nicht geladen und
als Kaestchen angezeigt. Dieses Skript verkleinert logo.png und logo_sb.png auf hoechstens 256 Pixel Breite
(die Anzeigegroesse bleibt gleich, weil sie ueber 'height' in font/default.json bestimmt wird).
"""
import hashlib, io, os, sys, zipfile
from PIL import Image
HERE = os.path.dirname(os.path.abspath(__file__))
T = 'assets/xurosmp/textures/item/'

def shrink(data):
    im = Image.open(io.BytesIO(data)).convert('RGBA')
    if im.width <= 256 and im.height <= 256: return data
    k = 256 / max(im.width, im.height)
    im = im.resize((max(1, round(im.width * k)), max(1, round(im.height * k))), Image.LANCZOS)
    b = io.BytesIO(); im.save(b, 'PNG', optimize=True); return b.getvalue()

def patch(zip_name, sha_name):
    path = os.path.join(HERE, zip_name)
    src = zipfile.ZipFile(path); files = {n: src.read(n) for n in src.namelist()}; src.close()
    for n in (T + 'logo.png', T + 'logo_sb.png'):
        if n in files: files[n] = shrink(files[n])
    with zipfile.ZipFile(path + '.tmp', 'w', zipfile.ZIP_DEFLATED) as z:
        for n in sorted(files):
            zi = zipfile.ZipInfo(n, date_time=(2024, 1, 1, 0, 0, 0)); zi.compress_type = zipfile.ZIP_DEFLATED
            z.writestr(zi, files[n])
    os.replace(path + '.tmp', path)
    sha = hashlib.sha1(open(path, 'rb').read()).hexdigest()
    if sha_name: open(os.path.join(HERE, sha_name), 'w').write(sha)
    print(zip_name, sha)

if __name__ == '__main__':
    patch('SquizyySMP-Pack.zip', 'SHA1.txt')
    patch('SquizyySMP-Weihnachten.zip', 'SHA1-Weihnachten.txt')
