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


def render(grid, pal, seed):
    """8x8-Gesicht aus ASCII-Raster + Palette (Buchstabe -> Farbe oder Liste von Varianten), 2x auf 16x16,
    mit Texel-Rauschen wie bei Vanilla und leichter Kantenabstufung (oben/links heller, unten/rechts dunkler)."""
    rnd = random.Random(seed)
    cols = [[None] * 8 for _ in range(8)]
    for y, row in enumerate(grid):
        for x, ch in enumerate(row):
            c = pal[ch]
            cols[y][x] = hexc(rnd.choice(c) if isinstance(c, list) else c)
    im = Image.new('RGBA', (16, 16))
    for by in range(8):
        for bx in range(8):
            r, g, b, _ = cols[by][bx]
            n = rnd.randint(-5, 5)
            for dy in range(2):
                for dx in range(2):
                    i, j = bx * 2 + dx, by * 2 + dy
                    k = n + rnd.randint(-2, 2)
                    if j == 0: k += 10
                    if i == 0: k += 6
                    if j == 15: k -= 16
                    if i == 15: k -= 12
                    im.putpixel((i, j), tuple(max(0, min(255, c + k)) for c in (r, g, b)) + (255,))
    return im


FACES = {
    'zombie': ([
        "HhHHHhHH",
        "HSSSSSSH",
        "SSSSSSSS",
        "SEeSSeES",
        "SSSnnSSS",
        "SSSSSSSS",
        "SSmmmmSS",
        "SSSSSSSS"],
        {'H': ['#2E5A2B', '#33622F'], 'h': '#254A24', 'S': ['#6C9E50', '#689A4C', '#72A456'], 'E': '#20284F', 'e': '#3B4C8C', 'n': '#4D7B3A', 'm': '#2B4A25'}),
    'skeleton': ([
        "BBbBBBbB",
        "BbBBBBBB",
        "BKKBBKKB",
        "BKKBBKKB",
        "BBBnnBBB",
        "BBBBBBBB",
        "BtKtKtKB",
        "BBBBBBBB"],
        {'B': ['#CFCFCF', '#C8C8C8', '#D6D6D6'], 'b': '#A9A9A9', 'K': '#161616', 'n': '#7A7A7A', 't': '#BDBDBD'}),
    'spider': ([
        "DDDDDDDD",
        "DdDDDDdD",
        "DRRDDRRD",
        "DRrDDrRD",
        "DDDkkDDD",
        "DkDDDDkD",
        "DDFDDFDD",
        "DDDDDDDD"],
        {'D': ['#4B3B33', '#43342D', '#51403A'], 'd': '#2A201C', 'R': '#C81E1E', 'r': '#FF5A4A', 'k': '#1D1511', 'F': '#CFC8B8'}),
    'creeper': ([
        "gGggGggg",
        "gggGgGgg",
        "gKKggKKg",
        "gKKggKKg",
        "gggKKggg",
        "ggKKKKgg",
        "ggKKKKgg",
        "ggKggKgg"],
        {'g': ['#5CAF47', '#55A641', '#64B94E', '#4C9A3A'], 'G': ['#3F8A32', '#47922F'], 'K': '#0F170F'}),
    'blaze': ([
        "OOOOOOOO",
        "OYYYYYYO",
        "YYYYYYYY",
        "YKKYYKKY",
        "YYYYYYYY",
        "YYYmmYYY",
        "YYYYYYYY",
        "OYYYYYYO"],
        {'O': ['#E58A00', '#DB8000'], 'Y': ['#F7B800', '#FFC21A', '#F2AE00'], 'K': '#4A2A00', 'm': '#B86A00'}),
    'zombified_piglin': ([
        "SSSSSSSS",
        "SgSSSSgS",
        "SKwSSwKS",
        "SSSSSSSS",
        "SPPPPPPS",
        "SPnPPnPS",
        "STPPPPTS",
        "SSSSSSSS"],
        {'S': ['#9B6B58', '#966654', '#A27260'], 'g': '#6E7F4A', 'K': '#201410', 'w': '#E4D6B8', 'P': ['#C99278', '#C28C72'], 'n': '#6B3F2E', 'T': '#F1EAD6'}),
    'iron_golem': ([
        "LLLLLLLL",
        "LDDLLDDL",
        "LLKLLKLL",
        "LLLNNLLL",
        "LLLNNLLL",
        "LLLNNLLL",
        "LLLLLLLL",
        "LGGLLLGL"],
        {'L': ['#D8D0C0', '#D1C9B8', '#DDD6C8'], 'D': '#6D6254', 'K': '#1A1A1A', 'N': ['#A78C74', '#9F846C'], 'G': '#6F9A4E'}),
    'cow': ([
        "BBBBBBBB",
        "BBBwwBBB",
        "BBBwwBBB",
        "BWKBBKWB",
        "BBBBBBBB",
        "BBPPPPBB",
        "BBPnnPBB",
        "BBPPPPBB"],
        {'B': ['#5A3C2B', '#52362A', '#614230'], 'w': '#E6DED0', 'W': '#F2EEE6', 'K': '#141414', 'P': ['#CDA99B', '#C6A294'], 'n': '#5A3A30'}),
    'pig': ([
        "PPPPPPPP",
        "PPPPPPPP",
        "PWKPPKWP",
        "PPPPPPPP",
        "PPSSSSPP",
        "PPSnnSPP",
        "PPSSSSPP",
        "PPPPPPPP"],
        {'P': ['#F1A7A4', '#EDA09D', '#F5B0AD'], 'W': '#F4F4F4', 'K': '#2A1A3A', 'S': ['#DD8B89', '#D58381'], 'n': '#8E4A4A'}),
    'chicken': ([
        "WWWrrWWW",
        "WWWrrWWW",
        "WWWWWWWW",
        "WKWWWWKW",
        "WWYYYYWW",
        "WWYyyYWW",
        "WWWrrWWW",
        "WWWrrWWW"],
        {'W': ['#F6F6F6', '#EFEFEF'], 'r': ['#C82828', '#B82222'], 'K': '#141414', 'Y': '#F2B01E', 'y': '#D8920F'}),
    'enderman': ([
        "NNNNNNNN",
        "NNNNNNNN",
        "NNNNNNNN",
        "DDDDDDDD",
        "PPwNNwPP",
        "NNNNNNNN",
        "NNNNNNNN",
        "NNNNNNNN"],
        {'N': ['#16111C', '#130F18', '#1A1420'], 'D': '#0A0710', 'P': ['#C95BFF', '#D26CFF'], 'w': '#F1C6FF'}),
    'wither_skeleton': ([
        "BBbBBBbB",
        "BbBBBBBB",
        "BKKBBKKB",
        "BKKBBKKB",
        "BBBnnBBB",
        "BBBBBBBB",
        "BtKtKtKB",
        "BBBBBBBB"],
        {'B': ['#34353A', '#303136', '#3A3B40'], 'b': '#4B4D54', 'K': '#070707', 'n': '#1C1D20', 't': '#45464B'}),
    'slime': ([
        "LLLLLLLL",
        "LlLLLLLL",
        "LLDDDDLL",
        "LDKDDKDL",
        "LDDDDDDL",
        "LDDDmDDL",
        "LLDDDDLL",
        "LLLLLLLL"],
        {'L': ['#85C873', '#7EBF6E', '#8DD07B'], 'l': '#B8EEA8', 'D': ['#5EA351', '#589B4B'], 'K': '#1F3A18', 'm': '#27481F'}),
}


def make_faces():
    return {name: render(g, pal, i + 1) for i, (name, (g, pal)) in enumerate(FACES.items())}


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
        buf = io.BytesIO(); faces[mob].save(buf, 'PNG')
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
