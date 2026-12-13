#!/usr/bin/env python3
"""
Spawner-Optik wie im Vorbild: Kaefig-Block (Vanilla-Spawner-Textur) mit dem Mob-Kopf auf den Seiten.
Schreibt in SquizyySMP-Pack.zip und SquizyySMP-Weihnachten.zip:
  assets/xurosmp/items/spawner/<mob>.json           Item-Definition   (Plugin setzt item_model "xurosmp:spawner/<mob>")
  assets/xurosmp/items/spawner/<mob>_heads.json     nur die Koepfe    (Plugin zeigt das als Item-Display auf dem platzierten Block)
  assets/xurosmp/models/item/spawner/<mob>.json / <mob>_heads.json
  assets/minecraft/atlases/blocks.json + items.json    (gibt die Entity-Texturen des Spiels fuer die Modelle frei)
Die Gesichter sind die Original-Mobs aus Minecraft: es werden KEINE Mojang-Texturen mitgeliefert, die Modelle
verweisen auf die Entity-Texturen des Clients (z. B. minecraft:entity/zombie/zombie).
Aufruf:  python3 make_spawners.py   ->  schreibt beide ZIPs neu + SHA1.txt / SHA1-Weihnachten.txt
"""
import hashlib, json, os, zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
MOBS = ['zombie', 'skeleton', 'spider', 'creeper', 'blaze', 'zombified_piglin', 'iron_golem',
        'cow', 'pig', 'chicken', 'enderman', 'wither_skeleton', 'slime']


# ----------------------------------------------------------------------------------------------
# Die Koepfe sind die ORIGINAL-Mobs: das Pack enthaelt keine Mojang-Texturen, sondern verweist per
# Atlas ("single") auf die Entity-Texturen des Spiels und schneidet im Modell nur das Gesicht aus.
# Teile: (Textur, (tex_w, tex_h), (u, v), (w, h, d), (x, y, z)) = Box im Entity-Modell (y nach unten, Front = -z),
# Texturfeld wie beim Vanilla-Box-Mapping.  FRONT = Eintauchtiefe (Vorderkante des Hauptkopfes).
# ----------------------------------------------------------------------------------------------
E = 'minecraft:entity/'
SPECS = {
    # mob: (Teile, Skalierung)
    'zombie':           ([(E + 'zombie/zombie', (64, 64), (0, 0), (8, 8, 8), (-4, -8, -4))], 1.125),
    'skeleton':         ([(E + 'skeleton/skeleton', (64, 32), (0, 0), (8, 8, 8), (-4, -8, -4))], 1.125),
    'wither_skeleton':  ([(E + 'skeleton/wither_skeleton', (64, 32), (0, 0), (8, 8, 8), (-4, -8, -4))], 1.125),
    'creeper':          ([(E + 'creeper/creeper', (64, 32), (0, 0), (8, 8, 8), (-4, -8, -4))], 1.125),
    'blaze':            ([(E + 'blaze/blaze', (64, 32), (0, 0), (8, 8, 8), (-4, -8, -4))], 1.125),
    'enderman':         ([(E + 'enderman/enderman', (64, 32), (0, 0), (8, 8, 8), (-4, -8, -4)),
                          (E + 'enderman/enderman_eyes', (64, 32), (0, 0), (8, 8, 8), (-4, -8, -4.02))], 1.125),
    'spider':           ([(E + 'spider/spider', (64, 32), (32, 4), (8, 8, 8), (-4, -4, -4)),
                          (E + 'spider/spider_eyes', (64, 32), (32, 4), (8, 8, 8), (-4, -4, -4.02))], 1.125),
    'zombified_piglin': ([(E + 'piglin/zombified_piglin', (64, 64), (0, 0), (10, 8, 8), (-5, -8, -4)),
                          (E + 'piglin/zombified_piglin', (64, 64), (31, 1), (4, 4, 1), (-2, -4, -5), 'front')], 1.0),
    'iron_golem':       ([(E + 'iron_golem/iron_golem', (128, 128), (0, 0), (8, 10, 8), (-4, -12, -5.5)),
                          (E + 'iron_golem/iron_golem', (128, 128), (24, 0), (2, 4, 2), (-1, -5, -7.5), 'front')], 0.9),
    'cow':              ([(E + 'cow/cow_temperate', (64, 64), (0, 0), (8, 8, 6), (-4, -4, -6)),
                          (E + 'cow/cow_temperate', (64, 64), (1, 33), (6, 3, 1), (-3, 1, -7), 'front')], 1.125),
    'pig':              ([(E + 'pig/pig_temperate', (64, 64), (0, 0), (8, 8, 8), (-4, -4, -8)),
                          (E + 'pig/pig_temperate', (64, 64), (16, 16), (4, 3, 1), (-2, 0, -9), 'front')], 1.125),
    'chicken':          ([(E + 'chicken/chicken_temperate', (64, 32), (0, 0), (4, 6, 3), (-2, -6, -2)),
                          (E + 'chicken/chicken_temperate', (64, 32), (14, 0), (4, 2, 2), (-2, -4, -4), 'front'),
                          (E + 'chicken/chicken_temperate', (64, 32), (14, 4), (2, 2, 2), (-1, -2, -3), 'front')], 1.5),
    'slime':            ([(E + 'slime/slime', (64, 32), (0, 16), (6, 6, 6), (-3, 17, -3)),
                          (E + 'slime/slime', (64, 32), (32, 0), (2, 2, 2), (-3.25, 18, -3.5), 'front'),
                          (E + 'slime/slime', (64, 32), (32, 4), (2, 2, 2), (1.25, 18, -3.5), 'front'),
                          (E + 'slime/slime', (64, 32), (32, 8), (1, 1, 1), (0, 21, -3.5), 'front'),
                          (E + 'slime/slime', (64, 32), (0, 0), (8, 8, 8), (-4, 16, -4))], 1.1),
}
HEAD_SIZE = 9.0       # alle Koepfe sind gleich gross: die laengere Kante des Gesichts misst genau so viele Pixel
MAX_FRONT = 15.6      # weiteste Stelle (Z), die ein Teil nach vorn ragen darf


def uv_box(tex, uvd, whd):
    """UV-Felder eines Entity-Box-Mappings (in Pixeln). front=Gesicht; links/rechts aus Sicht des Betrachters."""
    (u, v), (w, h, d) = uvd, whd
    return {
        'south': (u + d, v + d, u + d + w, v + d + h),            # Vorderseite
        'west':  (u, v + d, u + d, v + d + h),                    # rechte Seite des Mobs
        'east':  (u + d + w, v + d, u + 2 * d + w, v + d + h),    # linke Seite des Mobs
        'north': (u + 2 * d + w, v + d, u + 2 * d + 2 * w, v + d + h),
        'up':    (u + d, v, u + d + w, v + d),
        'down':  (u + d + w, v, u + d + 2 * w, v + d),
    }


def part_element(part, k, ox, oy, oz, tex_key):
    tex, (tw, th), uvd, whd, (ex, ey, ez) = part[:5]
    front_only = len(part) > 5
    w, h, d = whd
    # Entity -> Block: x gleich, y gespiegelt (y nach unten), z gespiegelt (Front = +z)
    x0, x1 = ox + ex * k, ox + (ex + w) * k
    y0, y1 = oy - (ey + h) * k, oy - ey * k
    z0, z1 = oz - (ez + d) * k, oz - ez * k
    faces = {}
    for dire, (a, b, c, e) in uv_box(tex, uvd, whd).items():
        if front_only and dire != 'south': continue
        faces[dire] = {"uv": [round(a / tw * 16, 4), round(b / th * 16, 4), round(c / tw * 16, 4), round(e / th * 16, 4)], "texture": f"#{tex_key}"}
    if 'down' in faces:   # unten wird das Feld gespiegelt gelesen
        u = faces['down']['uv']; faces['down']['uv'] = [u[0], u[3], u[2], u[1]]
    return {"from": [round(x0, 4), round(y0, 4), round(z0, 4)], "to": [round(x1, 4), round(y1, 4), round(z1, 4)], "faces": faces}, z1


ROT = {'south': 'west', 'west': 'north', 'north': 'east', 'east': 'south', 'up': 'up', 'down': 'down'}


def rotate(el):
    """90 Grad um die Y-Achse (Block-Mitte 8,8): south->west->north->east."""
    (x0, y0, z0), (x1, y1, z1) = el['from'], el['to']
    nx0, nx1 = 16 - z1, 16 - z0
    nz0, nz1 = x0, x1
    faces = {ROT[d]: f for d, f in el['faces'].items()}
    return {"from": [nx0, y0, nz0], "to": [nx1, y1, nz1], "faces": faces}


def head_model(mob):
    parts, k = SPECS[mob]
    keys, textures = {}, {}
    for p in parts:
        if p[0] not in keys:
            keys[p[0]] = f't{len(keys)}'
            textures[keys[p[0]]] = p[0]
    # einheitliche Groesse: das groesste Teil (der Kopf bzw. beim Schleim die Huelle) ist ueberall gleich gross:
    # laengere Kante = HEAD_SIZE, Mitte bei (8, 8). Nase, Schnabel usw. kommen dazu.
    main = max(parts, key=lambda p: p[3][0] * p[3][1])
    k = HEAD_SIZE / max(main[3][0], main[3][1])
    ez_front_min = min(p[4][2] for p in parts)            # kleinstes ez = weiteste Vorderkante
    prot = (main[4][2] - ez_front_min) * k                 # wie weit ragt es ueber den Hauptkopf
    z_front_main = MAX_FRONT - max(prot, 0)
    ox = 8 - (main[4][0] + main[3][0] / 2) * k
    oy = 8 + (main[4][1] + main[3][1] / 2) * k
    oz = z_front_main + main[4][2] * k                     # so liegt die Vorderkante des Hauptkopfes bei z_front_main
    els = []
    for p in parts:
        el, _ = part_element(p, k, ox, oy, oz, keys[p[0]])
        els.append(el)
    sides = []
    cur = els
    for _ in range(4):
        sides += cur
        cur = [rotate(e) for e in cur]
    return textures, sides


TEX_SRC = '/tmp/mcassets/repo/assets/minecraft/textures/'
def flat(r): return 'spawner_head/' + r.replace('minecraft:entity/', '').replace('/', '_')


def models(mob):
    textures, sides = head_model(mob)
    textures = {k: 'xurosmp:item/' + flat(v) for k, v in textures.items()}
    tex = dict(textures); tex.update({"cage": "minecraft:block/spawner", "particle": "minecraft:block/spawner"})
    cage = {"from": [0, 0, 0], "to": [16, 16, 16], "faces": {d: {"texture": "#cage"} for d in ('north', 'south', 'east', 'west', 'up', 'down')}}
    full = {"parent": "minecraft:block/block", "textures": tex, "elements": [cage] + sides}
    heads = {"parent": "minecraft:block/block", "textures": tex, "elements": sides}
    return full, heads


def atlas_sources():
    return [{"type": "minecraft:single", "resource": "minecraft:block/spawner", "sprite": "minecraft:block/spawner"}]
    res = ['minecraft:block/spawner']   # Kaefig-Textur auch im Items-Atlas, sonst zeigt das Item "Missing Texture" (lila/schwarz)
    for mob in MOBS:
        for p in SPECS[mob][0]:
            if p[0] not in res: res.append(p[0])
    return [{"type": "minecraft:single", "resource": r, "sprite": r} for r in res]


OLD = {f'assets/xurosmp/textures/item/spawner_head/{m}.png' for m in MOBS}


def collect():
    files = {}
    for mob in MOBS:
        full, heads = models(mob)
        files[f'assets/xurosmp/models/item/spawner/{mob}.json'] = json.dumps(full, indent=2).encode()
        files[f'assets/xurosmp/models/item/spawner/{mob}_heads.json'] = json.dumps(heads, indent=2).encode()
        for suf in ('', '_heads'):
            files[f'assets/xurosmp/items/spawner/{mob}{suf}.json'] = json.dumps(
                {"model": {"type": "minecraft:model", "model": f"xurosmp:item/spawner/{mob}{suf}"}}, indent=2).encode()
    # Atlas: Entity-Texturen des Spiels fuer Item-/Block-Modelle freigeben (wird mit Vanilla zusammengefuehrt)
    done = set()
    for mob in MOBS:
        for p in SPECS[mob][0]:
            r = p[0]
            if r in done: continue
            done.add(r)
            data = open(TEX_SRC + r.replace('minecraft:', '') + '.png', 'rb').read()
            for d in ('item', 'block'):   # in beiden Atlanten, egal welchen der Client fuer Item-Displays nutzt
                files[f'assets/xurosmp/textures/{d}/{flat(r)}.png'] = data
    for name in ('blocks', 'items'):
        files[f'assets/minecraft/atlases/{name}.json'] = json.dumps({"sources": atlas_sources()}, indent=2).encode()
    return files


def patch(path, sha_name, extra):
    src = zipfile.ZipFile(path)
    files = {n: src.read(n) for n in src.namelist() if n not in OLD}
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
    patch(os.path.join(HERE, 'SquizyySMP-Pack.zip'), 'SHA1.txt', extra)
    patch(os.path.join(HERE, 'SquizyySMP-Weihnachten.zip'), 'SHA1-Weihnachten.txt', extra)
