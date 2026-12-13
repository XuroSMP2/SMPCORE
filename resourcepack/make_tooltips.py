#!/usr/bin/env python3
"""
Fuegt dem Pack farbige Item-Tooltip-Raender hinzu (ein Stil pro Rang: xurosmp:<rang>).
Das Plugin setzt beim /sign den Tooltip-Stil des Items auf den Rang des Signierenden.
Aufruf:  python3 make_tooltips.py   ->  aktualisiert beide ZIPs + SHA1.txt / SHA1-Weihnachten.txt
"""
import hashlib, json, os, struct, zipfile, zlib

HERE = os.path.dirname(os.path.abspath(__file__))
COLORS = {
    'spieler': '9ca3af', 'premium': '7dff7d', 'vip': '55ccff', 'media': 'ff3fa4', 'famous': 'ff0080',
    'mod': '00e5ff', 'srmod': '00c2d6', 'admin': 'ff7a2a', 'sradmin': 'ff3b3b',
    'tester': 'a6ff00', 'dev': '00ffa2', 'owner': 'ff1a1a',
}

def png(w, h, px):
    raw = b''.join(b'\x00' + b''.join(bytes(px(x, y)) for x in range(w)) for y in range(h))
    def chunk(t, d):
        c = struct.pack('>I', len(d)) + t + d
        return c + struct.pack('>I', zlib.crc32(t + d) & 0xffffffff)
    return (b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', w, h, 8, 6, 0, 0, 0))
            + chunk(b'IDAT', zlib.compress(raw, 9)) + chunk(b'IEND', b''))

NINE = json.dumps({"gui": {"scaling": {"type": "nine_slice", "width": 16, "height": 16, "border": 4}}}).encode()

def files():
    out = {}
    for rid, hx in COLORS.items():
        r, g, b = int(hx[0:2], 16), int(hx[2:4], 16), int(hx[4:6], 16)
        def bg(x, y): return (16, 0, 16, 240)
        def frame(x, y):
            d = min(x, y, 15 - x, 15 - y)
            if d == 1: return (r, g, b, 255)
            if d == 2: return (r // 2, g // 2, b // 2, 255)
            return (0, 0, 0, 0)
        base = f'assets/xurosmp/textures/gui/sprites/tooltip/{rid}_'
        out[base + 'background.png'] = png(16, 16, bg)
        out[base + 'background.png.mcmeta'] = NINE
        out[base + 'frame.png'] = png(16, 16, frame)
        out[base + 'frame.png.mcmeta'] = NINE
    return out

def patch(path, sha_name, extra):
    src = zipfile.ZipFile(path)
    items = [(n, src.read(n)) for n in src.namelist() if n not in extra]
    src.close()
    items += sorted(extra.items())
    tmp = path + '.tmp'
    with zipfile.ZipFile(tmp, 'w', zipfile.ZIP_DEFLATED) as z:
        for n, data in items:
            zi = zipfile.ZipInfo(n, date_time=(2024, 1, 1, 0, 0, 0)); zi.compress_type = zipfile.ZIP_DEFLATED
            z.writestr(zi, data)
    os.replace(tmp, path)
    sha = hashlib.sha1(open(path, 'rb').read()).hexdigest()
    open(os.path.join(HERE, sha_name), 'w').write(sha)
    print(os.path.basename(path), sha)

if __name__ == '__main__':
    e = files()
    patch(os.path.join(HERE, 'SquizyySMP-Pack.zip'), 'SHA1.txt', e)
    patch(os.path.join(HERE, 'SquizyySMP-Weihnachten.zip'), 'SHA1-Weihnachten.txt', e)
