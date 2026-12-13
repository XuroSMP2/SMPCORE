#!/usr/bin/env python3
"""Fuegt dem SquizyySMP-Pack.zip die Schrift fuer die Icons hinzu (\\uE000-\\uE008 + Logo \\uE100), falls sie fehlt.
Ohne diese font/default.json zeigt der Client nur Kaestchen statt der Scoreboard-/TAB-Icons.  Aufruf: python3 add_font.py"""
import hashlib, json, os, zipfile
HERE = os.path.dirname(os.path.abspath(__file__))
ICONS = ['icon_coin', 'icon_gem', 'icon_star', 'icon_swords', 'icon_skull', 'icon_shield', 'icon_wifi', 'icon_key', 'icon_clock']  # E000..E008


def font_json():
    prov = [{"type": "bitmap", "file": f"xurosmp:item/{n}.png", "ascent": 7, "height": 8, "chars": [chr(0xE000 + i)]} for i, n in enumerate(ICONS)]
    prov.append({"type": "bitmap", "file": "xurosmp:item/logo.png", "ascent": 12, "height": 16, "chars": [chr(0xE100)]})
    return json.dumps({"providers": prov}).encode('ascii')


def main():
    p = os.path.join(HERE, 'SquizyySMP-Pack.zip')
    with zipfile.ZipFile(p) as z:
        files = {n: z.read(n) for n in z.namelist() if not n.endswith('/')}
    files['assets/minecraft/font/default.json'] = font_json()
    with zipfile.ZipFile(p, 'w', zipfile.ZIP_DEFLATED) as z:
        for n in sorted(files):
            zi = zipfile.ZipInfo(n, date_time=(2024, 1, 1, 0, 0, 0)); zi.compress_type = zipfile.ZIP_DEFLATED; zi.external_attr = 0o644 << 16
            z.writestr(zi, files[n])
    sha = hashlib.sha1(open(p, 'rb').read()).hexdigest()
    open(os.path.join(HERE, 'SHA1.txt'), 'w').write(sha + '\n')
    print('SquizyySMP-Pack.zip + Icon-Schrift | SHA-1:', sha)


if __name__ == '__main__':
    main()
