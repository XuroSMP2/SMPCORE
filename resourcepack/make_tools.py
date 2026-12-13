#!/usr/bin/env python3
"""
Ueberarbeitet die Tool-Optik in SquizyySMP-Pack.zip und SquizyySMP-Weihnachten.zip:
  * SUPER TOOLS (Hammer, Mega-Hammer, Excavator, Holzfaeller-Axt) = komplett GOLD (eigene funkelnde Gold-Texturen, siehe make_goldtools.py)
  * CRYSTAL TOOLS/RUESTUNG = LILANES NETHERITE (Vanilla-Netherite-Texturen, lila eingefaerbt; Ruestung am Koerper ebenfalls)
    Der Silence-Trim in Amethyst wird vom Plugin (tools.yml: trim-pattern / trim-material) auf die Ruestung gesetzt.
Aufruf:  python3 make_tools.py   ->  schreibt beide ZIPs neu + SHA1.txt / SHA1-Weihnachten.txt
"""
import hashlib, json, os, zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
PURPLE = 0xC86EFF                      # Netherite-Lila (Tint)
TINT = PURPLE | 0xFF000000
TINT = TINT - (1 << 32)                # signed ARGB, wie in Vanilla (z.B. Leder -6265536)

# CustomModelData -> (Basis-Item, Modellname)
GOLD = {9: ('netherite_pickaxe', 'hammer', 'golden_pickaxe'), 11: ('netherite_pickaxe', 'mega_hammer', 'golden_pickaxe'),
        10: ('netherite_shovel', 'excavator', 'golden_shovel'), 8: ('netherite_axe', 'lumberaxe', 'golden_axe'),
        14: ('netherite_axe', 'sell_axe', 'golden_axe')}      # Sell-Axt (gruen-gold)
CRYSTAL = {1: ('netherite_pickaxe', 'crystal_pickaxe', 'handheld'), 2: ('netherite_axe', 'crystal_axe', 'handheld'), 3: ('netherite_sword', 'crystal_sword', 'handheld'),
           4: ('netherite_helmet', 'crystal_helmet', 'generated'), 5: ('netherite_chestplate', 'crystal_chestplate', 'generated'),
           6: ('netherite_leggings', 'crystal_leggings', 'generated'), 7: ('netherite_boots', 'crystal_boots', 'generated')}
OLD_TEXTURES = {f'assets/xurosmp/textures/item/{n}.png' for n in
                ['hammer', 'mega_hammer', 'excavator', 'lumberaxe', 'crystal_pickaxe', 'crystal_axe', 'crystal_sword',
                 'crystal_helmet', 'crystal_chestplate', 'crystal_leggings', 'crystal_boots']}
OLD_TEXTURES |= {'assets/xurosmp/textures/entity/equipment/humanoid/crystal.png', 'assets/xurosmp/textures/entity/equipment/humanoid_leggings/crystal.png'}


def model(parent, tex):
    return json.dumps({"parent": f"minecraft:item/{parent}", "textures": {"layer0": tex}}, indent=2).encode()


def patch(path, sha_name):
    src = zipfile.ZipFile(path)
    files = {n: src.read(n) for n in src.namelist() if n not in OLD_TEXTURES}
    src.close()
    # Modelle
    # Gold-Modelle + Texturen (animiert, funkelnd) kommen aus make_goldtools.py
    for cmd, (base, name, parent) in CRYSTAL.items():
        files[f'assets/xurosmp/models/item/{name}.json'] = model(parent, f'minecraft:item/{base}')
    # Item-Definitionen (Eintraege pro Basis-Item neu aufbauen, alles andere bleibt)
    per_base = {}
    for cmd, (base, name, _) in GOLD.items():
        per_base.setdefault(base, []).append((cmd, name, False))
    for cmd, (base, name, _) in CRYSTAL.items():
        per_base.setdefault(base, []).append((cmd, name, True))
    for base, lst in per_base.items():
        key = f'assets/minecraft/items/{base}.json'
        d = json.loads(files[key]) if key in files else {"model": {"type": "minecraft:range_dispatch", "property": "minecraft:custom_model_data", "index": 0,
                      "entries": [], "fallback": {"type": "minecraft:model", "model": f"minecraft:item/{base}"}}}
        entries = []
        for cmd, name, tinted in sorted(lst):
            m = {"type": "minecraft:model", "model": f"xurosmp:item/{name}"}
            if tinted: m["tints"] = [{"type": "minecraft:constant", "value": TINT}]
            entries.append({"threshold": cmd, "model": m})
        keep = [e for e in d["model"].get("entries", []) if e["threshold"] not in {c for c, _, _ in lst}]
        d["model"]["entries"] = sorted(keep + entries, key=lambda e: e["threshold"])
        files[key] = json.dumps(d, indent=2).encode()
    # Ruestung am Koerper: Vanilla-Netherite in Lila
    layer = [{"texture": "minecraft:netherite", "dyeable": {"color_when_undyed": TINT}}]
    files['assets/xurosmp/equipment/crystal.json'] = json.dumps({"layers": {"humanoid": layer, "humanoid_leggings": layer}}, indent=2).encode()
    with zipfile.ZipFile(path, 'w', zipfile.ZIP_DEFLATED) as z:
        for n in sorted(files):
            zi = zipfile.ZipInfo(n, date_time=(2024, 1, 1, 0, 0, 0)); zi.compress_type = zipfile.ZIP_DEFLATED
            z.writestr(zi, files[n])
    sha = hashlib.sha1(open(path, 'rb').read()).hexdigest()
    open(os.path.join(HERE, sha_name), 'w').write(sha + '\n')
    print(os.path.basename(path), len(files), 'Dateien, SHA-1', sha)


if __name__ == '__main__':
    patch(os.path.join(HERE, 'SquizyySMP-Pack.zip'), 'SHA1.txt')
    patch(os.path.join(HERE, 'SquizyySMP-Weihnachten.zip'), 'SHA1-Weihnachten.txt')
