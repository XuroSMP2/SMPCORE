"""HD-Geschenk-Truhe (128x128 statt 64x64, gleiches Layout wie die Standard-Einzeltruhe)."""
import math, random
from make_pack import Img
from xmas_hd import mix, hexc

K = 2  # Aufloesung relativ zum 64er Layout
RED, RED2, RED3 = hexc('d63030'), hexc('b01e24'), hexc('7a1017')
STRIPE = hexc('e04848')
WHITE, WHITE2 = hexc('ffffff'), hexc('c4cde6')
GOLD, GOLD2, GOLD3 = hexc('ffe27a'), hexc('e0a21f'), hexc('9a6410')
FLAKE = hexc('ffc7c7')

FACES = {  # name: (x0, y0, w, h)  im 64er Layout
    'lid_top': (14, 0, 14, 14), 'lid_in': (28, 0, 14, 14),
    'lid_l': (0, 14, 14, 5), 'lid_f': (14, 14, 14, 5), 'lid_r': (28, 14, 14, 5), 'lid_b': (42, 14, 14, 5),
    'base_top': (14, 19, 14, 14), 'base_bot': (28, 19, 14, 14),
    'base_l': (0, 33, 14, 10), 'base_f': (14, 33, 14, 10), 'base_r': (28, 33, 14, 10), 'base_b': (42, 33, 14, 10),
}
SIDE_SHADE = {'lid_l': .22, 'lid_r': .22, 'base_l': .22, 'base_r': .22, 'lid_b': .12, 'base_b': .12}


def snow(X, Y, seed):
    """kleine Schneeflocken (Plus mit Mitte) auf einem versetzten Raster."""
    g = 9
    cx, cy = X // g, Y // g
    r = random.Random(cx * 7919 + cy * 104729 + seed)
    if r.random() > .45: return False
    ox, oy = cx * g + 2 + r.randint(0, g - 5), cy * g + 2 + r.randint(0, g - 5)
    dx, dy = abs(X - ox), abs(Y - oy)
    return (dx == 0 and dy <= 1) or (dy == 0 and dx <= 1)


def paper(X, Y, v, shade, seed):
    c = mix(RED, RED2, v * .6 + shade)
    if ((X + Y) // 5) % 4 == 0: c = mix(c, STRIPE, .35)   # feine Diagonalstreifen
    if snow(X, Y, seed): c = FLAKE
    return c


def ribbon(t):
    """t = Position quer zum Band 0..1 -> Farbe mit Wolbung + goldener Kante."""
    if t < .12 or t > .88: return GOLD2 if t < .06 or t > .94 else GOLD
    m = abs(t - .5) / .38
    return mix(WHITE, WHITE2, m ** 2)


def bow(X, Y, cx, cy, S):
    """Schleife von oben: zwei Schlaufen + Knoten (Koordinaten in Pixeln, S = Groesse)."""
    for sgn in (-1, 1):
        lx = cx + sgn * S * .42
        d = math.hypot((X - lx) / (S * .38), (Y - cy) / (S * .26)) - 1
        if d < 0:
            if d > -.22: return GOLD2
            return mix(GOLD3, GOLD, (-d - .22) / .78 + (Y - cy) / S * .3)
        if d < .09: return GOLD3
    d = rbox_(X, Y, cx, cy, S * .17, S * .2)
    if d < 0: return mix(GOLD, GOLD2, (Y - cy) / S + .5)
    if d < 2: return GOLD3
    return None


def rbox_(X, Y, cx, cy, hw, hh):
    return max(abs(X - cx) - hw, abs(Y - cy) - hh)


def paint_face(im, name):
    x0, y0, w, h = FACES[name]
    X0, Y0, W, H = x0 * K, y0 * K, w * K, h * K
    shade = SIDE_SHADE.get(name, 0)
    for Y in range(Y0, Y0 + H):
        for X in range(X0, X0 + W):
            u, v = (X - X0 + .5) / W, (Y - Y0 + .5) / H
            if name in ('lid_in', 'base_top', 'base_bot'):
                c = mix(RED3, hexc('5a0c12'), v * .5)
            else:
                c = paper(X, Y, v, shade, hash(name) % 997)
                vertical = name not in ('lid_top',)
                if name == 'lid_top':
                    if abs(u - .5) < .16 or abs(v - .5) < .16:
                        t = (u if abs(u - .5) < .16 else v)
                        c = ribbon((t - .34) / .32)
                    if abs(u - .5) < .16 and abs(v - .5) < .16:
                        c = ribbon((u - .34) / .32)
                elif abs(u - .5) < .16:
                    c = ribbon((u - .34) / .32)
                    if name.startswith('lid') or name.startswith('base'):
                        c = mix(c, (0, 0, 0), shade * .6)
                # Rand: Ambient Occlusion
                e = min(X - X0, X0 + W - 1 - X, Y - Y0, Y0 + H - 1 - Y)
                if e == 0: c = mix(c, (30, 0, 6), .55)
                elif e == 1 and name != 'lid_top': c = mix(c, (30, 0, 6), .2)
            im.set(X, Y, c + (255,))
    if name == 'lid_top':
        for Y in range(Y0, Y0 + H):
            for X in range(X0, X0 + W):
                b = bow(X + .5, Y + .5, X0 + W / 2, Y0 + H / 2, W * .62)
                if b: im.set(X, Y, b + (255,))


def chest_texture_hd():
    im = Img(64 * K, 64 * K)
    for n in FACES: paint_face(im, n)
    # Verschluss (6x4 bei 0,0): goldene Schlosspalette mit Loch
    for Y in range(0, 5 * K):
        for X in range(0, 7 * K):
            t = Y / (5 * K)
            c = mix(GOLD, GOLD2, t)
            if X < 1 or Y < 1 or X >= 7 * K - 1 or Y >= 5 * K - 1: c = GOLD3
            im.set(X, Y, c + (255,))
    for (X, Y) in [(3 * K + 1, 2 * K), (3 * K + 1, 2 * K + 1), (3 * K, 2 * K), (3 * K, 2 * K + 1)]:
        im.set(X, Y, GOLD3 + (255,))
    return im
