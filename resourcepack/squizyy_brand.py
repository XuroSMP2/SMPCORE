#!/usr/bin/env python3
"""Setzt das SquizyySMP-Logo in die Packs, baut Scoreboard-Trenner/-Rahmen-Glyphen, benennt die Zips um und berechnet SHA1.
Quelle: art/logo_squizyysmp.png (Original-Logo, transparent)."""
import hashlib, io, json, os, zipfile
from PIL import Image, ImageDraw
HERE = os.path.dirname(os.path.abspath(__file__))
T = 'assets/xurosmp/textures/item/'
SRC = os.path.join(HERE, 'art', 'logo_squizyysmp.png')

def logo(width):
    im = Image.open(SRC).convert('RGBA')
    im = im.crop(im.getchannel('A').point(lambda a: 255 if a > 8 else 0).getbbox())
    k = width / im.width
    im = im.resize((width, max(1, round(im.height * k))), Image.LANCZOS)
    b = io.BytesIO(); im.save(b, 'PNG', optimize=True); return b.getvalue(), im.size

def divider():
    # 96x3 Trenner: Lila -> Gold -> Lila
    w, h = 96, 3
    im = Image.new('RGBA', (w, h), (0, 0, 0, 0))
    for x in range(w):
        t = x / (w - 1); m = 1 - abs(2 * t - 1)       # 0 aussen, 1 Mitte
        c = (int(150 + 105 * m), int(60 + 140 * m), int(230 - 160 * m))
        a = int(90 + 165 * m)
        im.putpixel((x, 1), c + (a,))
        im.putpixel((x, 0), c + (a // 4,)); im.putpixel((x, 2), c + (a // 4,))
    b = io.BytesIO(); im.save(b, 'PNG'); return b.getvalue()

PW, PH = 128, 139
def panel():
    import random
    rnd = random.Random(5)
    im = Image.new('RGBA', (PW, PH), (0, 0, 0, 255))
    px = im.load()
    for y in range(PH):
        for x in range(PW):
            t = y / (PH - 1)
            base = (int(18 + 14 * t), int(7 + 6 * t), int(31 + 26 * t))
            # weiche Galaxie-Wirbel
            dx, dy = (x - PW * .5) / PW, (y - PH * .35) / PH
            r2 = dx * dx * 1.6 + dy * dy
            g = max(0.0, 1 - r2 * 5)
            px[x, y] = (min(255, int(base[0] + 60 * g)), min(255, int(base[1] + 14 * g)), min(255, int(base[2] + 90 * g)), 255)
    for _ in range(70):
        x, y = rnd.randrange(3, PW - 3), rnd.randrange(3, PH - 3)
        c = rnd.choice([(255, 214, 90), (200, 150, 255), (255, 255, 255), (150, 90, 235)])
        px[x, y] = c + (255,)
    d = ImageDraw.Draw(im)
    # Rahmen: schwarz, Gold (2px), Lila innen
    d.rectangle((0, 0, PW - 1, PH - 1), outline=(8, 3, 14, 255))
    d.rectangle((1, 1, PW - 2, PH - 2), outline=(255, 214, 90, 255))
    d.rectangle((2, 2, PW - 3, PH - 3), outline=(201, 140, 28, 255))
    d.rectangle((3, 3, PW - 4, PH - 4), outline=(98, 38, 178, 255))
    def divider_at(y):
        x0, x1 = 9, PW - 10
        for x in range(x0, x1 + 1):
            t = (x - x0) / (x1 - x0); m = 1 - abs(2 * t - 1)
            gold = (int(190 + 65 * m), int(130 + 100 * m), int(20 + 70 * m))
            px[x, y - 1] = (6, 2, 12, 255); px[x, y] = gold + (255,); px[x, y + 1] = (120, 78, 8, 255); px[x, y + 2] = (6, 2, 12, 255)
        cx = PW // 2
        for ox, oy, c in ((0,-2,(6,2,12)),(-1,-1,(6,2,12)),(1,-1,(6,2,12)),(0,-1,(190,90,255)),(-2,0,(6,2,12)),(2,0,(6,2,12)),(-1,0,(230,150,255)),(0,0,(255,255,255)),(1,0,(150,60,230)),(-1,1,(6,2,12)),(1,1,(6,2,12)),(0,1,(110,40,190)),(0,2,(6,2,12))):
            px[cx + ox, y + oy] = c + (255,)
    divider_at(29); divider_at(114)
    # Funkel-Sterne in den Ecken
    star = [(0,0),(1,0),(-1,0),(0,1),(0,-1),(2,0),(-2,0),(0,2),(0,-2)]
    for cx, cy in ((6, 6), (PW - 7, 6)):
        for ox, oy in star:
            px[cx + ox, cy + oy] = (255, 236, 150, 255) if (ox, oy) != (0, 0) else (255, 255, 255, 255)
    lg = Image.open(SRC).convert('RGBA'); lg = lg.crop(lg.getchannel('A').point(lambda a: 255 if a > 8 else 0).getbbox())
    lw = 72; lg = lg.resize((lw, round(lg.height * lw / lg.width)), Image.LANCZOS)
    im.alpha_composite(lg, ((PW - lw) // 2, 3))
    b = io.BytesIO(); im.save(b, 'PNG', optimize=True); return b.getvalue()

def font(sb, lg):
    prov = []
    icons = ['icon_coin', 'icon_gem', 'icon_star', 'icon_swords', 'icon_skull', 'icon_shield', 'icon_wifi', 'icon_key', 'icon_clock']
    for i, n in enumerate(icons):
        prov.append({"type": "bitmap", "file": f"xurosmp:item/{n}.png", "ascent": 7, "height": 8, "chars": [chr(0xE000 + i)]})
    # Grossbild-Logo (Menues) 24 hoch; Scoreboard-Titel 20 hoch; Trenner 3 hoch
    prov.append({"type": "bitmap", "file": "xurosmp:item/logo.png", "ascent": 20, "height": 24, "chars": [""]})
    prov.append({"type": "bitmap", "file": "xurosmp:item/logo_sb.png", "ascent": 17, "height": 20, "chars": [""]})
    prov.append({"type": "bitmap", "file": "xurosmp:item/divider.png", "ascent": 3, "height": 3, "chars": [""]})
    return json.dumps({"providers": prov}).encode('ascii')

NEWTINT = 0xFF7A35E8 - (1 << 32)
def galaxy(files):
    import galaxy_items as gi
    for n in gi.SPRITES:
        files[T + f'squizyy_{n}.png'] = gi.png(n)
        mp = f'assets/xurosmp/models/item/crystal_{n}.json'
        if mp in files:
            m = json.loads(files[mp]); m['textures'] = {'layer0': f'xurosmp:item/squizyy_{n}'}
            files[mp] = json.dumps(m, indent=2).encode()
    def walk(o):
        if isinstance(o, dict):
            mod = o.get('model')
            if isinstance(mod, str) and mod.startswith('xurosmp:item/crystal_') and mod.rsplit('_', 1)[-1] in gi.SPRITES:
                o.pop('tints', None)
            for k, v in list(o.items()):
                if v == -3641601: o[k] = NEWTINT
                else: walk(v)
        elif isinstance(o, list):
            for i, v in enumerate(o):
                if v == -3641601: o[i] = NEWTINT
                else: walk(v)
    for n in list(files):
        if (n.startswith('assets/minecraft/items/') or n.startswith('assets/xurosmp/equipment/')) and n.endswith('.json'):
            d = json.loads(files[n]); walk(d); files[n] = json.dumps(d, indent=2).encode()

def patch(old, new, sha_name, desc):
    p_old = os.path.join(HERE, old); p_new = os.path.join(HERE, new)
    src = zipfile.ZipFile(p_old); files = {n: src.read(n) for n in src.namelist() if not n.endswith('/')}; src.close()
    big, _ = logo(192); sb, _ = logo(256)
    files[T + 'logo.png'] = big; files[T + 'logo_sb.png'] = sb; files[T + 'divider.png'] = divider(); files[T + 'panel.png'] = panel()
    files['assets/minecraft/font/default.json'] = font(sb, big)
    pass  # galaxy(files) deaktiviert: lila Netherite + Trim bleibt
    mc = json.loads(files['pack.mcmeta']); mc['pack']['description'] = desc; files['pack.mcmeta'] = json.dumps(mc, ensure_ascii=False, indent=2).encode()
    for n in list(files):
        if n.endswith('.txt') or n.endswith('.md'):
            files[n] = files[n].decode().replace('XuroSMP', 'SquizyySMP').encode()
    with zipfile.ZipFile(p_new + '.tmp', 'w', zipfile.ZIP_DEFLATED) as z:
        for n in sorted(files):
            zi = zipfile.ZipInfo(n, date_time=(2024, 1, 1, 0, 0, 0)); zi.compress_type = zipfile.ZIP_DEFLATED; zi.external_attr = 0o644 << 16
            z.writestr(zi, files[n])
    os.replace(p_new + '.tmp', p_new)
    if old != new and os.path.exists(p_old): os.remove(p_old)
    sha = hashlib.sha1(open(p_new, 'rb').read()).hexdigest()
    open(os.path.join(HERE, sha_name), 'w').write(sha + '\n'); print(new, sha)

if __name__ == '__main__':
    patch('SquizyySMP-Pack.zip', 'SquizyySMP-Pack.zip', 'SHA1.txt', "§dSquizyy§6SMP §7Resource-Pack\n§8xurosmp.daronlo.com")
    patch('SquizyySMP-Weihnachten.zip', 'SquizyySMP-Weihnachten.zip', 'SHA1-Weihnachten.txt', "§dSquizyy§6SMP §7Weihnachten\n§8xurosmp.daronlo.com")
