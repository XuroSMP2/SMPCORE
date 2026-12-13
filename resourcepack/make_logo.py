"""Setzt das SquizyySMP-Logo (art/logo_xurosmp.png) als TAB-Logo (\\uE100) und Scoreboard-Logo (\\uE101) in beide Packs."""
import hashlib, io, json, os, zipfile
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
SRC = os.path.join(HERE, 'art', 'logo_xurosmp.png')
TEX = 'assets/xurosmp/textures/item/'
FONT = 'assets/minecraft/font/default.json'


def png(im):
    b = io.BytesIO(); im.save(b, 'PNG', optimize=True); return b.getvalue()


def logos():
    im = Image.open(SRC).convert('RGBA')
    im = im.crop(im.getchannel('A').point(lambda a: 255 if a > 8 else 0).getbbox())
    ratio = im.width / im.height
    tab = im.resize((int(round(256 * ratio)), 256), Image.LANCZOS)
    sb = im.resize((int(round(96 * ratio)), 96), Image.LANCZOS)
    return png(tab), png(sb), ratio


def patch(path, sha_name, tab, sb):
    src = zipfile.ZipFile(path)
    files = {n: src.read(n) for n in src.namelist()}
    src.close()
    font = json.loads(files[FONT])
    provs = [p for p in font['providers'] if not (p.get('file', '') in ('xurosmp:item/logo.png', 'xurosmp:item/logo_sb.png'))]
    provs.append({'type': 'bitmap', 'file': 'xurosmp:item/logo.png', 'ascent': 20, 'height': 24, 'chars': ['']})
    provs.append({'type': 'bitmap', 'file': 'xurosmp:item/logo_sb.png', 'ascent': 9, 'height': 11, 'chars': ['']})
    font['providers'] = provs
    files[FONT] = json.dumps(font, ensure_ascii=True).encode()
    files[TEX + 'logo.png'] = tab
    files[TEX + 'logo_sb.png'] = sb
    with zipfile.ZipFile(path, 'w', zipfile.ZIP_DEFLATED) as z:
        for n in sorted(files):
            zi = zipfile.ZipInfo(n, date_time=(2024, 1, 1, 0, 0, 0)); zi.compress_type = zipfile.ZIP_DEFLATED
            z.writestr(zi, files[n])
    sha = hashlib.sha1(open(path, 'rb').read()).hexdigest()
    open(os.path.join(HERE, sha_name), 'w').write(sha + '\n')
    print(os.path.basename(path), 'SHA-1', sha)


if __name__ == '__main__':
    tab, sb, ratio = logos()
    print('Seitenverhaeltnis', round(ratio, 2), '-> TAB-Breite ~', round(24 * ratio), 'px, Scoreboard ~', round(11 * ratio), 'px')
    patch(os.path.join(HERE, 'SquizyySMP-Pack.zip'), 'SHA1.txt', tab, sb)
    patch(os.path.join(HERE, 'SquizyySMP-Weihnachten.zip'), 'SHA1-Weihnachten.txt', tab, sb)
