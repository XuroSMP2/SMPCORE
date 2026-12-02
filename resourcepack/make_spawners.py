#!/usr/bin/env python3
"""
Spawner-Optik wie im Vorbild: Kaefig-Block (Vanilla-Spawner-Textur) mit dem Mob-Kopf auf den Seiten.
Schreibt in XuroSMP-Pack.zip und XuroSMP-Weihnachten.zip:
  assets/xurosmp/items/spawner/<mob>.json           Item-Definition   (Plugin setzt item_model "xurosmp:spawner/<mob>")
  assets/xurosmp/items/spawner/<mob>_heads.json     nur die Koepfe    (Plugin zeigt das als Item-Display auf dem platzierten Block)
  assets/xurosmp/models/item/spawner/<mob>.json / <mob>_heads.json
  assets/xurosmp/textures/item/spawner_head/<mob>.png   (selbst gezeichnete Gesichter, 16x16)
Aufruf:  python3 make_spawners.py   ->  schreibt beide ZIPs neu + SHA1.txt / SHA1-Weihnachten.txt
"""
import hashlib, io, json, os, random, zipfile
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
MOBS = ['zombie', 'skeleton', 'spider', 'creeper', 'blaze', 'zombified_piglin', 'iron_golem',
        'cow', 'pig', 'chicken', 'enderman', 'wither_skeleton', 'slime']


def hexc(h):
    h = h.lstrip('#')
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4)) + (255,)


class Face:
    """8x8-Gesicht, spaeter 2x vergroessert auf 16x16 mit leichtem Rauschen und dunklem Rand."""
    def __init__(self, base, seed):
        self.px = [[hexc(base)] * 8 for _ in range(8)]
        self.rnd = random.Random(seed)

    def rect(self, x, y, w, h, col):
        for j in range(y, y + h):
            for i in range(x, x + w):
                if 0 <= i < 8 and 0 <= j < 8: self.px[j][i] = hexc(col)

    def image(self, noise=10, edge=0.78):
        im = Image.new('RGBA', (16, 16))
        for j in range(16):
            for i in range(16):
                r, g, b, a = self.px[j // 2][i // 2]
                n = self.rnd.randint(-noise, noise)
                f = edge if i in (0, 15) or j in (0, 15) else 1.0
                im.putpixel((i, j), tuple(max(0, min(255, int((c + n) * f))) for c in (r, g, b)) + (255,))
        return im


def make_faces():
    out = {}
    # ZOMBIE
    f = Face('#6A9B4F', 1); f.rect(0, 0, 8, 2, '#3F6B35'); f.rect(1, 3, 2, 1, '#1F2A5A'); f.rect(5, 3, 2, 1, '#1F2A5A')
    f.rect(3, 4, 2, 1, '#4A7A3A'); f.rect(2, 6, 4, 1, '#2F4F28'); out['zombie'] = f
    # SKELETON
    f = Face('#CDCDCD', 2); f.rect(1, 3, 2, 2, '#1A1A1A'); f.rect(5, 3, 2, 2, '#1A1A1A'); f.rect(3, 5, 2, 1, '#8A8A8A')
    f.rect(2, 6, 4, 1, '#2A2A2A'); f.rect(3, 6, 1, 1, '#CDCDCD'); f.rect(5, 6, 1, 1, '#CDCDCD'); out['skeleton'] = f
    # SPIDER
    f = Face('#3D312B', 3); f.rect(1, 2, 2, 2, '#C21A1A'); f.rect(5, 2, 2, 2, '#C21A1A'); f.rect(3, 3, 2, 1, '#8E1212')
    f.rect(2, 5, 4, 2, '#241B17'); f.rect(3, 6, 1, 2, '#E8E8E8'); f.rect(5, 6, 1, 2, '#E8E8E8'); out['spider'] = f
    # CREEPER
    f = Face('#5BAE48', 4)
    for x, y, w, h in [(1, 2, 2, 2), (5, 2, 2, 2), (3, 4, 2, 2), (2, 5, 1, 2), (5, 5, 1, 2)]: f.rect(x, y, w, h, '#101810')
    f.rect(0, 0, 2, 1, '#3E8A33'); f.rect(6, 5, 2, 1, '#3E8A33'); out['creeper'] = f
    # BLAZE
    f = Face('#F2B500', 5); f.rect(0, 0, 8, 1, '#E08A00'); f.rect(1, 3, 2, 1, '#3A2A00'); f.rect(5, 3, 2, 1, '#3A2A00')
    f.rect(3, 5, 2, 1, '#C77700'); f.rect(0, 7, 8, 1, '#E08A00'); out['blaze'] = f
    # ZOMBIFIED PIGLIN
    f = Face('#B9795A', 6); f.rect(0, 0, 8, 2, '#4F6F3A'); f.rect(1, 3, 2, 1, '#2A1A12'); f.rect(5, 3, 2, 1, '#2A1A12')
    f.rect(2, 4, 4, 3, '#D29A7A'); f.rect(3, 5, 1, 1, '#6B3F2A'); f.rect(4, 5, 1, 1, '#6B3F2A')
    f.rect(1, 6, 1, 2, '#F0E8D8'); f.rect(6, 6, 1, 2, '#F0E8D8'); out['zombified_piglin'] = f
    # IRON GOLEM
    f = Face('#D5CCBC', 7); f.rect(1, 2, 2, 1, '#1A1A1A'); f.rect(5, 2, 2, 1, '#1A1A1A'); f.rect(0, 1, 8, 1, '#B8AE9C')
    f.rect(3, 3, 2, 4, '#9A7B67'); f.rect(2, 7, 4, 1, '#6E8E54'); out['iron_golem'] = f
    # COW
    f = Face('#5A3C2B', 8); f.rect(0, 0, 1, 2, '#E8E0D0'); f.rect(7, 0, 1, 2, '#E8E0D0'); f.rect(1, 3, 1, 1, '#101010'); f.rect(6, 3, 1, 1, '#101010')
    f.rect(2, 5, 4, 3, '#C9A79A'); f.rect(2, 6, 1, 1, '#4A3025'); f.rect(5, 6, 1, 1, '#4A3025'); f.rect(3, 2, 2, 2, '#EDE6D8'); out['cow'] = f
    # PIG
    f = Face('#F0A5A2', 9); f.rect(1, 2, 1, 1, '#1A1A1A'); f.rect(6, 2, 1, 1, '#1A1A1A'); f.rect(2, 4, 4, 3, '#DC8A88')
    f.rect(3, 5, 1, 1, '#8E4A4A'); f.rect(4, 5, 1, 1, '#8E4A4A'); out['pig'] = f
    # CHICKEN
    f = Face('#F4F4F4', 10); f.rect(1, 2, 1, 2, '#1A1A1A'); f.rect(6, 2, 1, 2, '#1A1A1A'); f.rect(2, 4, 4, 2, '#F2B01E')
    f.rect(3, 6, 2, 2, '#C42A2A'); f.rect(3, 0, 2, 1, '#C42A2A'); out['chicken'] = f
    # ENDERMAN
    f = Face('#14101A', 11, ); f.rect(0, 4, 8, 1, '#0A0810'); f.rect(0, 3, 3, 1, '#C45BFF'); f.rect(5, 3, 3, 1, '#C45BFF')
    f.rect(1, 3, 1, 1, '#F0C8FF'); f.rect(6, 3, 1, 1, '#F0C8FF'); out['enderman'] = f
    # WITHER SKELETON
    f = Face('#34353A', 12); f.rect(1, 3, 2, 2, '#0A0A0A'); f.rect(5, 3, 2, 2, '#0A0A0A'); f.rect(3, 5, 2, 1, '#202124')
    f.rect(2, 6, 4, 1, '#121212'); f.rect(0, 0, 8, 1, '#4A4B50'); out['wither_skeleton'] = f
    # SLIME
    f = Face('#7DC26B', 13); f.rect(1, 2, 2, 2, '#244A1C'); f.rect(5, 2, 2, 2, '#244A1C'); f.rect(4, 5, 1, 1, '#244A1C')
    f.rect(1, 1, 1, 1, '#B6EBA6'); out['slime'] = f
    return out


def head_elements(tex='#head'):
    def box(frm, to, facing):
        faces = {d: {"uv": [0, 0, 16, 16], "texture": tex} for d in ('north', 'south', 'east', 'west', 'up', 'down')}
        return {"from": frm, "to": to, "faces": faces}
    return [box([3.5, 3.5, 7], [12.5, 12.5, 15.5], 'south'), box([3.5, 3.5, 0.5], [12.5, 12.5, 9], 'north'),
            box([7, 3.5, 3.5], [15.5, 12.5, 12.5], 'east'), box([0.5, 3.5, 3.5], [9, 12.5, 12.5], 'west')]


def models(mob):
    tex = {"head": f"xurosmp:item/spawner_head/{mob}", "cage": "minecraft:block/spawner", "particle": "minecraft:block/spawner"}
    cage = {"from": [0, 0, 0], "to": [16, 16, 16],
            "faces": {d: {"texture": "#cage"} for d in ('north', 'south', 'east', 'west', 'up', 'down')}}
    full = {"parent": "minecraft:block/block", "textures": tex, "elements": [cage] + head_elements()}
    heads = {"parent": "minecraft:block/block", "textures": tex, "elements": head_elements()}
    return full, heads


def collect():
    files = {}
    faces = make_faces()
    for mob in MOBS:
        full, heads = models(mob)
        files[f'assets/xurosmp/models/item/spawner/{mob}.json'] = json.dumps(full, indent=2).encode()
        files[f'assets/xurosmp/models/item/spawner/{mob}_heads.json'] = json.dumps(heads, indent=2).encode()
        for suf in ('', '_heads'):
            files[f'assets/xurosmp/items/spawner/{mob}{suf}.json'] = json.dumps(
                {"model": {"type": "minecraft:model", "model": f"xurosmp:item/spawner/{mob}{suf}"}}, indent=2).encode()
        buf = io.BytesIO(); faces[mob].image().save(buf, 'PNG')
        files[f'assets/xurosmp/textures/item/spawner_head/{mob}.png'] = buf.getvalue()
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
    extra = collect()
    patch(os.path.join(HERE, 'XuroSMP-Pack.zip'), 'SHA1.txt', extra)
    patch(os.path.join(HERE, 'XuroSMP-Weihnachten.zip'), 'SHA1-Weihnachten.txt', extra)
