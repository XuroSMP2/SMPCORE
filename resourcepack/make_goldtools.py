#!/usr/bin/env python3
"""
Goldene Super Tools genau nach dem Vorbild-Bild (gold_tools/*.png, 64x64, aus dem Bild des Servers freigestellt):
  Hammer + Mega-Hammer = Spitzhacke, Excavator = Werkzeug mit rundem Blatt, Holzfaeller-Axt = Axt.
Das Modell ist eine flache Platte (kein Extrudieren), damit das Leuchten in der Hand nicht dick aussieht.
Aufruf: python3 make_goldtools.py  -> patcht beide ZIPs (nach make_tools.py / make_spawners.py) + SHA1-Dateien.
"""
import hashlib, json, os, zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
TOOLS = {'hammer': 'pickaxe', 'mega_hammer': 'pickaxe', 'excavator': 'shovel', 'lumberaxe': 'axe', 'sell_axe': 'sell_axe'}
OLD = {f'assets/xurosmp/textures/item/gold_{n}.png.mcmeta' for n in TOOLS}

HAND = {"rotation": [0, -90, 55], "translation": [0, 4, 0.5], "scale": [0.85, 0.85, 0.85]}
HAND_L = {"rotation": [0, 90, -55], "translation": [0, 4, 0.5], "scale": [0.85, 0.85, 0.85]}
FIRST = {"rotation": [0, -90, 25], "translation": [1.13, 3.2, 1.13], "scale": [0.68, 0.68, 0.68]}
FIRST_L = {"rotation": [0, 90, -25], "translation": [1.13, 3.2, 1.13], "scale": [0.68, 0.68, 0.68]}


def flat_model(tex):
    face = {"uv": [0, 0, 16, 16], "texture": "#layer0"}
    return json.dumps({
        "textures": {"layer0": tex, "particle": tex},
        "gui_light": "front",
        "elements": [{"from": [0, 0, 7.5], "to": [16, 16, 8.5], "faces": {"north": face, "south": face}}],
        "display": {
            "thirdperson_righthand": HAND, "thirdperson_lefthand": HAND_L,
            "firstperson_righthand": FIRST, "firstperson_lefthand": FIRST_L,
            "ground": {"translation": [0, 2, 0], "scale": [0.5, 0.5, 0.5]},
            "head": {"rotation": [0, 180, 0], "translation": [0, 13, 7]},
            "fixed": {"rotation": [0, 180, 0]},
        }}, indent=2).encode()


def collect():
    files = {}
    for name, src in TOOLS.items():
        files[f'assets/xurosmp/textures/item/gold_{name}.png'] = open(os.path.join(HERE, 'gold_tools', src + '.png'), 'rb').read()
        files[f'assets/xurosmp/models/item/{name}.json'] = flat_model(f'xurosmp:item/gold_{name}')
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
