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

def font(sb, lg):
    prov = []
    icons = ['icon_coin', 'icon_gem', 'icon_star', 'icon_swords', 'icon_skull', 'icon_shield', 'icon_wifi', 'icon_key', 'icon_clock']
    for i, n in enumerate(icons):
        prov.append({"type": "bitmap", "file": f"xurosmp:item/{n}.png", "ascent": 7, "height": 8, "chars": [chr(0xE000 + i)]})
    # Grossbild-Logo (Menues) 24 hoch; Scoreboard-Titel 20 hoch; Trenner 3 hoch
    prov.append({"type": "bitmap", "file": "xurosmp:item/logo.png", "ascent": 20, "height": 24, "chars": [""]})
    prov.append({"type": "bitmap", "file": "xurosmp:item/logo_sb.png", "ascent": 17, "height": 20, "chars": [""]})
    prov.append({"type": "bitmap", "file": "xurosmp:item/divider.png", "ascent": 5, "height": 3, "chars": [""]})
    return json.dumps({"providers": prov}).encode('ascii')

def patch(old, new, sha_name, desc):
    p_old = os.path.join(HERE, old); p_new = os.path.join(HERE, new)
    src = zipfile.ZipFile(p_old); files = {n: src.read(n) for n in src.namelist() if not n.endswith('/')}; src.close()
    big, _ = logo(192); sb, _ = logo(256)
    files[T + 'logo.png'] = big; files[T + 'logo_sb.png'] = sb; files[T + 'divider.png'] = divider()
    files['assets/minecraft/font/default.json'] = font(sb, big)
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
    patch('XuroSMP-Pack.zip', 'SquizyySMP-Pack.zip', 'SHA1.txt', "§dSquizyy§6SMP §7Crystal-Pack\n§8xurosmp.daronlo.com")
    patch('XuroSMP-Weihnachten.zip', 'SquizyySMP-Weihnachten.zip', 'SHA1-Weihnachten.txt', "§dSquizyy§6SMP §7Weihnachten\n§8xurosmp.daronlo.com")
