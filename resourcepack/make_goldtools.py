#!/usr/bin/env python3
"""
Goldene Super Tools mit Glitzer: eigene 16x16-Texturen (animiert, funkelnd) fuer
Hammer, Mega-Hammer (Spitzhacke), Excavator (Schaufel) und Holzfaeller-Axt (Axt).
Aufruf: python3 make_goldtools.py  -> schreibt Texturen in beide ZIPs (nach make_tools.py ausfuehren) + SHA1-Dateien neu.
"""
import hashlib, io, json, math, os, zipfile
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
FRAMES = 8
OUT = (122, 70, 0)           # Kontur (dunkles Bernstein)
SH2 = (176, 108, 0)          # tiefer Schatten
SH1 = (226, 154, 0)          # Schatten
MID = (255, 200, 10)         # Gold
LT = (255, 228, 70)          # hell
HI = (255, 247, 170)         # Glanz
WH = (255, 255, 235)         # Weiss (Funkeln)


def line(pts, mask):
    for (x0, y0), (x1, y1) in zip(pts, pts[1:]):
        n = max(abs(x1 - x0), abs(y1 - y0), 1)
        for i in range(n + 1):
            mask.add((round(x0 + (x1 - x0) * i / n), round(y0 + (y1 - y0) * i / n)))


def rows(spec, mask):
    for y, (a, b) in spec.items():
        for x in range(a, b + 1): mask.add((x, y))


def ell(mask, cx, cy, rx, ry, rot=0.0, keep=None):
    c, sn = math.cos(rot), math.sin(rot)
    for y in range(16):
        for x in range(16):
            dx, dy = x - cx, y - cy
            u, v = dx * c + dy * sn, -dx * sn + dy * c
            if (u / rx) ** 2 + (v / ry) ** 2 <= 1 and (keep is None or keep(x, y)): mask.add((x, y))


def shapes(kind):
    """Umrisse nach dem Vorbild-Bild (Spitzhacke mit Bogen-Kopf, Axt mit breitem Blatt), 1 Pixel breiter Stiel."""
    handle, head = set(), set()
    if kind == 'pickaxe':
        rows({1: (4, 10), 2: (3, 12), 3: (1, 3), 4: (0, 0)}, head)
        rows({3: (8, 13), 4: (9, 13), 5: (11, 13), 6: (12, 13), 7: (12, 14), 8: (13, 14)}, head)
        rows({1: (4, 10), 2: (3, 12)}, head)
        line([(1, 14), (9, 6)], handle); line([(9, 6), (9, 4)], handle)
        head.discard((0, 4))
    elif kind == 'axe':
        rows({1: (8, 10), 2: (7, 11), 3: (6, 12), 4: (6, 14), 5: (7, 14), 6: (9, 14), 7: (11, 13), 8: (12, 13)}, head)
        line([(1, 14), (9, 7)], handle)
    elif kind == 'shovel':
        ell(head, 11.2, 4.8, 4.9, 3.2, -math.pi / 4)
        line([(1, 14), (9, 7)], handle)
    handle -= head
    return handle, head


def base_image(kind, extra_shine=False):
    handle, head = shapes(kind)
    solid = handle | head
    px = {}
    for (x, y) in solid:
        up = (x, y - 1) not in solid; left = (x - 1, y) not in solid
        down = (x, y + 1) not in solid; right = (x + 1, y) not in solid
        if (x, y) in head:
            c = MID
            if up or left: c = HI if (up and left) or extra_shine else LT
            if down or right: c = SH1
            if down and right: c = SH2
            if not (up or left or down or right) and (x + y) % 3 == 0: c = LT
        else:
            c = LT if (x + y) % 2 == 0 else MID
            if (x, y + 1) not in solid or (x + 1, y) not in solid: c = SH1 if (x + y) % 2 else MID
        px[(x, y)] = c
    # Kontur
    for (x, y) in list(solid):
        for dx in (-1, 0, 1):
            for dy in (-1, 0, 1):
                q = (x + dx, y + dy)
                if q not in solid and 0 <= q[0] < 16 and 0 <= q[1] < 16: px[q] = OUT
    return px, solid


def sparkle_spots(solid, n, seed):
    # freie Plaetze (mind. 2 Pixel Abstand zum Werkzeug), gleichmaessig verteilt
    cand = [(x, y) for x in range(1, 15) for y in range(1, 15)
            if all((x + dx, y + dy) not in solid for dx in range(-2, 3) for dy in range(-2, 3))]
    spots = []
    cand.sort(key=lambda p: (p[0] * 7 + p[1] * 13 + seed * 5) % 17)
    for p in cand:
        if all(abs(p[0] - q[0]) + abs(p[1] - q[1]) >= 5 for q in spots): spots.append(p)
        if len(spots) == n: break
    return spots


def frame(kind, f, extra):
    px, solid = base_image(kind, extra)
    im = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    # sanftes Leuchten um das Werkzeug
    for (x, y) in solid:
        for dx in range(-2, 3):
            for dy in range(-2, 3):
                q = (x + dx, y + dy)
                if 0 <= q[0] < 16 and 0 <= q[1] < 16 and q not in px:
                    d = abs(dx) + abs(dy)
                    a = {1: 70, 2: 40, 3: 18}.get(d, 0)
                    if a and im.getpixel(q)[3] < a: im.putpixel(q, (255, 200, 40, a))
    for q, c in px.items(): im.putpixel(q, c + (255,))
    # wandernder Glanzstreifen ueber dem Gold
    band = (f * 2) % 22 - 4
    for (x, y), c in px.items():
        if c != OUT and abs((x + y) - band) == 0: im.putpixel((x, y), WH + (255,))
        elif c != OUT and abs((x + y) - band) == 1 and c in (MID, LT, HI): im.putpixel((x, y), HI + (255,))
    # Funkeln
    n = 4 if extra else 3
    for i, (x, y) in enumerate(sparkle_spots(solid, n, 1 if kind == 'pickaxe' else 2)):
        ph = (f + i * (FRAMES // n)) % FRAMES
        s = [0, 1, 2, 3, 2, 1, 0, 0][ph]
        if s == 0: continue
        im.putpixel((x, y), WH + (255,))
        if s >= 2:
            for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                if 0 <= x + dx < 16 and 0 <= y + dy < 16 and (x + dx, y + dy) not in px: im.putpixel((x + dx, y + dy), HI + (255 if s == 3 else 190,))
        if s == 3:
            for dx, dy in ((2, 0), (-2, 0), (0, 2), (0, -2)):
                if 0 <= x + dx < 16 and 0 <= y + dy < 16 and (x + dx, y + dy) not in px: im.putpixel((x + dx, y + dy), (255, 235, 120, 150))
    return im


def strip(kind, extra=False):
    sheet = Image.new('RGBA', (16, 16 * FRAMES), (0, 0, 0, 0))
    for f in range(FRAMES): sheet.paste(frame(kind, f, extra), (0, 16 * f))
    b = io.BytesIO(); sheet.save(b, 'PNG'); return b.getvalue()


# Modellname -> (Form, extra)
TOOLS = {'hammer': ('pickaxe', False), 'mega_hammer': ('pickaxe', True), 'excavator': ('shovel', False), 'lumberaxe': ('axe', False)}


def collect():
    files = {}
    for name, (kind, extra) in TOOLS.items():
        files[f'assets/xurosmp/textures/item/gold_{name}.png'] = strip(kind, extra)
        files[f'assets/xurosmp/textures/item/gold_{name}.png.mcmeta'] = json.dumps({"animation": {"frametime": 3, "interpolate": False}}).encode()
        files[f'assets/xurosmp/models/item/{name}.json'] = json.dumps(
            {"parent": "minecraft:item/handheld", "textures": {"layer0": f"xurosmp:item/gold_{name}"}}, indent=2).encode()
    return files


def patch(path, sha_name, extra):
    src = zipfile.ZipFile(path)
    files = {n: src.read(n) for n in src.namelist()}
    src.close()
    files.update(extra)
    with zipfile.ZipFile(path, 'w', zipfile.ZIP_DEFLATED) as z:
        for n in sorted(files):
            zi = zipfile.ZipInfo(n, date_time=(2024, 1, 1, 0, 0, 0)); zi.compress_type = zipfile.ZIP_DEFLATED
            z.writestr(zi, files[n])
    sha = hashlib.sha1(open(path, 'rb').read()).hexdigest()
    open(os.path.join(HERE, sha_name), 'w').write(sha + '\n')
    print(os.path.basename(path), len(files), 'Dateien, SHA-1', sha)


if __name__ == '__main__':
    if os.environ.get('PREVIEW'):
        sheet = Image.new('RGBA', (4 * 150 + 8, 2 * 150 + 8), (24, 24, 28, 255))
        for i, (name, (kind, extra)) in enumerate(TOOLS.items()):
            for j, f in enumerate((0, 3)):
                sheet.alpha_composite(frame(kind, f, extra).resize((144, 144), Image.NEAREST), (8 + i * 150, 8 + j * 150))
        sheet.save(os.environ['PREVIEW'])
    else:
        extra = collect()
        patch(os.path.join(HERE, 'XuroSMP-Pack.zip'), 'SHA1.txt', extra)
        patch(os.path.join(HERE, 'XuroSMP-Weihnachten.zip'), 'SHA1-Weihnachten.txt', extra)
