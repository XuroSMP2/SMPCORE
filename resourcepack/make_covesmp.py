#!/usr/bin/env python3
"""
Baut aus SquizyySMP-Pack.zip das CoveSMP-Pack (Ozean-Look): Logo "CORALMC" fuer TAB und Scoreboard,
Crystal-Ausruestung in Tuerkis statt Lila, Pack-Icon und Beschreibung.
Aufruf:  python3 make_covesmp.py   ->  CoveSMP-Pack.zip + SHA1-Cove.txt
Braucht: Pillow, numpy.
"""
import colorsys, hashlib, io, json, os, zipfile
import numpy as np
from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
SRC = os.path.join(HERE, 'SquizyySMP-Pack.zip')
OUT = os.path.join(HERE, 'CoveSMP-Pack.zip')
TEX = 'assets/xurosmp/textures/item/'
FONT = 'assets/minecraft/font/default.json'
TINT_OLD = -3641601                      # 0xFFC86EFF (Lila)
TINT_NEW = 0xFF2FD3E6 - (1 << 32)        # Tuerkis
C0, C1 = (255, 150, 120), (255, 70, 90)  # Logo-Verlauf: helles Korall -> Rot-Rosa (CoralMC)

LETTERS = {
    'C': [".XXXX", "X....", "X....", "X....", "X....", "X....", ".XXXX"],
    'O': [".XXX.", "X...X", "X...X", "X...X", "X...X", "X...X", ".XXX."],
    'V': ["X...X", "X...X", "X...X", "X...X", ".X.X.", ".X.X.", "..X.."],
    'E': ["XXXXX", "X....", "X....", "XXXX.", "X....", "X....", "XXXXX"],
    'S': [".XXXX", "X....", "X....", ".XXX.", "....X", "....X", "XXXX."],
    'R': ["XXXX.", "X...X", "X...X", "XXXX.", "X.X..", "X..X.", "X...X"],
    'A': [".XXX.", "X...X", "X...X", "XXXXX", "X...X", "X...X", "X...X"],
    'L': ["X....", "X....", "X....", "X....", "X....", "X....", "XXXXX"],
    'M': ["X...X", "XX.XX", "X.X.X", "X.X.X", "X...X", "X...X", "X...X"],
    'P': ["XXXX.", "X...X", "X...X", "XXXX.", "X....", "X....", "X...."],
}

def logo(text='CORALMC', cell=24):
    gw = len(text) * 6 - 1
    pad = cell
    im = Image.new('RGBA', (gw * cell + 2 * pad, 7 * cell + 2 * pad), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    for ci, ch in enumerate(text):
        for ry, row in enumerate(LETTERS[ch]):
            for rx, v in enumerate(row):
                if v != 'X': continue
                gx = ci * 6 + rx
                t = gx / max(1, gw - 1)
                col = tuple(int(C0[i] + (C1[i] - C0[i]) * t) for i in range(3)) + (255,)
                x, y = pad + gx * cell, pad + ry * cell
                d.rectangle([x + cell // 5, y + cell // 5 + cell // 6, x + cell + cell // 5, y + cell + cell // 5 + cell // 6], fill=(60, 10, 25, 255))
                d.rectangle([x, y, x + cell - 1, y + cell - 1], fill=col)
                d.rectangle([x, y, x + cell - 1, y + cell // 6], fill=tuple(min(255, c + 60) for c in col[:3]) + (255,))
    return im.crop(im.getchannel('A').point(lambda a: 255 if a > 8 else 0).getbbox())

def png(im):
    b = io.BytesIO(); im.save(b, 'PNG', optimize=True); return b.getvalue()

def sized(im, h):
    return im.resize((int(round(h * im.width / im.height)), h), Image.LANCZOS)

def recolor(data):
    """Lila -> Tuerkis (Farbton verschieben), Helligkeit und Transparenz bleiben."""
    im = Image.open(io.BytesIO(data)).convert('RGBA')
    a = np.asarray(im).astype(np.float32) / 255.0
    r, g, b, al = a[..., 0], a[..., 1], a[..., 2], a[..., 3]
    mx, mn = np.max(a[..., :3], axis=-1), np.min(a[..., :3], axis=-1)
    d = mx - mn
    h = np.zeros_like(mx)
    m = d > 1e-6
    rc = np.where(m, (mx - r) / np.where(m, d, 1), 0); gc = np.where(m, (mx - g) / np.where(m, d, 1), 0); bc = np.where(m, (mx - b) / np.where(m, d, 1), 0)
    h = np.where(mx == r, bc - gc, np.where(mx == g, 2.0 + rc - bc, 4.0 + gc - rc))
    h = (h / 6.0) % 1.0
    s = np.where(mx > 0, d / np.where(mx > 0, mx, 1), 0)
    v = mx
    purple = (h > 0.70) & (h < 0.92) & (s > 0.15)
    h = np.where(purple, 0.52 + (h - 0.70) * 0.25, h)
    i = np.floor(h * 6).astype(int) % 6; f = h * 6 - np.floor(h * 6)
    p, q, t = v * (1 - s), v * (1 - f * s), v * (1 - (1 - f) * s)
    rr = np.choose(i, [v, q, p, p, t, v]); gg = np.choose(i, [t, v, v, q, p, p]); bb = np.choose(i, [p, p, t, v, v, q])
    out = np.stack([rr, gg, bb, al], axis=-1)
    return png(Image.fromarray((out * 255 + 0.5).astype(np.uint8), 'RGBA'))

def pack_icon():
    im = Image.new('RGBA', (128, 128), (0, 0, 0, 255))
    px = im.load()
    for y in range(128):
        for x in range(128):
            t = y / 127
            wave = 6 * np.sin(x / 9.0 + y / 20.0)
            u = min(1, max(0, (y + wave) / 127))
            px[x, y] = (int(235 - 40 * u), int(90 - 50 * u), int(90 - 20 * u), 255)
    big = coral_logo()
    big = sized(big, 96)
    if big.width > 120: big = big.resize((120, round(120 * big.height / big.width)), Image.LANCZOS)
    im.alpha_composite(big, ((128 - big.width) // 2, (128 - big.height) // 2))
    return png(im)

def coral_logo():
    """Das echte CoralMC-Logo (art/logo_coralmc.png), auf den Inhalt zugeschnitten."""
    im = Image.open(os.path.join(HERE, 'art', 'logo_coralmc.png')).convert('RGBA')
    return im.crop(im.getchannel('A').point(lambda a: 255 if a > 8 else 0).getbbox())

def main():
    src = zipfile.ZipFile(SRC)
    files = {n: src.read(n) for n in src.namelist()}
    src.close()
    lg = coral_logo()
    files[TEX + 'logo.png'] = png(lg.resize((256, round(256 * lg.height / lg.width)), Image.LANCZOS))   # Atlas-Limit 256 Pixel
    files[TEX + 'logo_sb.png'] = png(lg.resize((256, round(256 * lg.height / lg.width)), Image.LANCZOS))
    font = json.loads(files[FONT])
    for p in font['providers']:
        if p.get('file') == 'xurosmp:item/logo.png': p['ascent'], p['height'] = 28, 32
        if p.get('file') == 'xurosmp:item/logo_sb.png': p['ascent'], p['height'] = 6, 24
    files[FONT] = json.dumps(font, ensure_ascii=True).encode()
    for n in list(files):
        if n.startswith(TEX + 'crystal_') and n.endswith('.png'):
            files[n] = recolor(files[n])
        if n.endswith('.json') and ('assets/minecraft/items/' in n or n.startswith('assets/xurosmp/equipment/')):
            s = files[n].decode()
            if str(TINT_OLD) in s: files[n] = s.replace(str(TINT_OLD), str(TINT_NEW)).encode()
    files['pack.png'] = pack_icon()
    files['pack.mcmeta'] = json.dumps({"pack": {"pack_format": 75, "min_format": 75, "max_format": 200,
        "description": "§cCoralMC §7Pack\n§8covesmp.enderman.cloud"}}, ensure_ascii=False, indent=2).encode('utf-8')
    files.pop('README.txt', None)
    with zipfile.ZipFile(OUT + '.tmp', 'w', zipfile.ZIP_DEFLATED) as z:
        for n in sorted(files):
            zi = zipfile.ZipInfo(n, date_time=(2024, 1, 1, 0, 0, 0)); zi.compress_type = zipfile.ZIP_DEFLATED
            z.writestr(zi, files[n])
    os.replace(OUT + '.tmp', OUT)
    sha = hashlib.sha1(open(OUT, 'rb').read()).hexdigest()
    open(os.path.join(HERE, 'SHA1-Cove.txt'), 'w').write(sha)
    print('CoveSMP-Pack.zip', sha)

if __name__ == '__main__':
    main()
