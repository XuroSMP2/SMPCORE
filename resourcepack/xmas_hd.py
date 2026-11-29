"""HD-Weihnachtsitems (64x64) per Supersampling gezeichnet: weiche Kanten, Licht/Schatten-Verläufe, dunkle Kontur."""
import math
from make_pack import Img

S = 64
SS = 4


def mix(a, b, t):
    t = max(0.0, min(1.0, t))
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3))


def hexc(h):
    return int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16)


def render(shader):
    """shader(x, y) in 0..1-Koordinaten -> (r,g,b,a) oder None. Supersampling mit 4x4."""
    im = Img(S, S)
    for py in range(S):
        for px in range(S):
            acc = [0, 0, 0]; n = 0
            for sy in range(SS):
                for sx in range(SS):
                    c = shader((px + (sx + .5) / SS) / S, (py + (sy + .5) / SS) / S)
                    if c:
                        acc[0] += c[0]; acc[1] += c[1]; acc[2] += c[2]; n += 1
            if n:
                im.set(px, py, (acc[0] // n, acc[1] // n, acc[2] // n, int(255 * n / (SS * SS))))
    return im


def seg_dist(x, y, ax, ay, bx, by):
    dx, dy = bx - ax, by - ay
    t = max(0, min(1, ((x - ax) * dx + (y - ay) * dy) / (dx * dx + dy * dy)))
    return math.hypot(x - ax - t * dx, y - ay - t * dy), t


def rbox(x, y, cx, cy, hw, hh, r):
    qx, qy = abs(x - cx) - hw + r, abs(y - cy) - hh + r
    return math.hypot(max(qx, 0), max(qy, 0)) + min(max(qx, qy), 0) - r


OUT = hexc('2a0a10')


def present():
    red, red2, red3 = hexc('f04545'), hexc('c42323'), hexc('8f1414')
    rib, rib2 = hexc('ffffff'), hexc('c9d3ea')
    gold, gold2 = hexc('ffe27a'), hexc('d8921c')

    def sh(x, y):
        # Bogenschleife
        for sgn in (-1, 1):
            lx, ly = .5 + sgn * .15, .2
            d = math.hypot((x - lx) / .15, (y - ly) / .11) - 1
            if d < 0 and d > -.45:
                return mix(gold, gold2, (y - .1) * 4)
            if d < .12 and d >= 0:
                return OUT if d > .05 else mix(gold2, OUT, .6)
        if rbox(x, y, .5, .26, .06, .06, .03) < 0:
            return gold2
        # Deckel
        d = rbox(x, y, .5, .42, .42, .11, .03)
        if d < 0:
            if d > -.025: return OUT if d > -.012 else mix(red, (255, 255, 255), .25)
            if abs(x - .5) < .07: return mix(rib, rib2, abs(x - .5) / .07)
            return mix(red, red2, (y - .31) * 5 + (x - .1) * .4)
        if d < .02: return OUT
        # Körper
        d = rbox(x, y, .5, .70, .36, .22, .03)
        if d < 0:
            if d > -.012: return OUT
            if abs(x - .5) < .07: return mix(rib, rib2, abs(x - .5) / .07)
            return mix(red2, red3, (x - .14) * 1.6 + (y - .48) * .8)
        if d < .02: return OUT
        return None
    return render(sh)


def candy_cane():
    red, red2, white, white2 = hexc('f0303f'), hexc('b01626'), hexc('ffffff'), hexc('cfd6ea')
    pts = [(.62, .92), (.62, .42)]
    cx, cy, R = .43, .34, .19

    def dist(x, y):
        if y > .34 and x > .5:
            d, t = seg_dist(x, y, .62, .92, .62, .34)
            return d, (1 - t) * .58 + .0
        ang = math.atan2(y - cy, x - cx)
        if y <= .34 or x <= .5:
            r = math.hypot(x - cx, y - cy)
            if y <= .34 and x >= .43 - .0:
                pass
        # Haken: Halbkreis um (cx,cy), Radius R, von rechts (angle 0) über oben bis links (angle pi)
        a = math.atan2(-(y - cy), x - cx)
        r = math.hypot(x - cx, y - cy)
        if 0 <= a <= math.pi:
            return abs(r - R), .58 + a * R * 1.0 / 1.0
        # Enden
        d1, t1 = seg_dist(x, y, cx + R, cy, cx + R, .34 + 0)
        d2, t2 = seg_dist(x, y, cx - R, cy, cx - R, cy + .12)
        return (d1, .58) if d1 < d2 else (d2, .58 + math.pi * R + t2 * .12)
    W = .075

    def sh(x, y):
        # Schaft + Haken: Schaft bei x=cx+R
        d_s, t_s = seg_dist(x, y, cx + R, .92, cx + R, cy)
        a = math.atan2(-(y - cy), x - cx)
        r = math.hypot(x - cx, y - cy)
        if 0 <= a <= math.pi and y <= cy + .0:
            d = abs(r - R); u = .6 + a * R
        else:
            d1, t1 = seg_dist(x, y, cx + R, .92, cx + R, cy)
            d2, t2 = seg_dist(x, y, cx - R, cy, cx - R, cy + .16)
            if d1 <= d2: d, u = d1, (1 - t1) * .6
            else: d, u = d2, .6 + math.pi * R + t2 * .16
        if d > W + .02: return None
        if d > W: return OUT
        stripe = int((u * 22) % 2) == 0
        side = (d / W)
        base = (red, red2) if stripe else (white, white2)
        c = mix(base[0], base[1], side * side)
        if d < W * .3 and stripe is False: c = mix(c, (255, 255, 255), .5)
        return c
    return render(sh)


def cookie():
    base, edge, hi = hexc('e9ae68'), hexc('b57732'), hexc('f8d49a')
    ice, ice2, chip = hexc('ffffff'), hexc('c9d3ea'), hexc('5a3318')
    star = [(.5 + .24 * math.sin(i * math.pi / 5) * (1 if i % 2 == 0 else .45), .5 - .24 * math.cos(i * math.pi / 5) * (1 if i % 2 == 0 else .45)) for i in range(10)]

    def inside(x, y):
        c = False
        for i in range(10):
            ax, ay = star[i]; bx, by = star[(i + 1) % 10]
            if (ay > y) != (by > y) and x < (bx - ax) * (y - ay) / (by - ay) + ax:
                c = not c
        return c

    def sh(x, y):
        r = math.hypot(x - .5, y - .5)
        if r > .44: return OUT if r < .47 else None
        wob = 1 + .03 * math.sin(math.atan2(y - .5, x - .5) * 9)
        if r > .43 * wob: return OUT
        c = mix(hi, edge, (r / .43) ** 2 * .8 + (y - .5) * .5 + .1)
        if inside(x, y):
            c = mix(ice, ice2, (y - .3) * 1.2)
            if math.hypot(x - .5, y - .5) < .035: c = hexc('e12d3a')
        for cx, cy in ((.27, .35), (.72, .3), (.7, .7), (.3, .68), (.5, .83), (.52, .16)):
            if math.hypot(x - cx, y - cy) < .04: c = chip
        return c
    return render(sh)


def star():
    g1, g2, g3 = hexc('fff3a0'), hexc('ffd23f'), hexc('d98f10')
    pts = [(.5 + .44 * math.sin(i * math.pi / 5) * (1 if i % 2 == 0 else .46), .52 - .44 * math.cos(i * math.pi / 5) * (1 if i % 2 == 0 else .46)) for i in range(10)]

    def tri_sign(px, py, ax, ay, bx, by):
        return (px - bx) * (ay - by) - (ax - bx) * (py - by)

    def in_tri(x, y, a, b, c):
        d1, d2, d3 = tri_sign(x, y, *a, *b), tri_sign(x, y, *b, *c), tri_sign(x, y, *c, *a)
        return not ((d1 < 0 or d2 < 0 or d3 < 0) and (d1 > 0 or d2 > 0 or d3 > 0))

    def sh(x, y):
        center = (.5, .52)
        for i in range(10):
            a, b = pts[i], pts[(i + 1) % 10]
            if in_tri(x, y, center, a, b):
                # Facetten: abwechselnd hell/dunkel
                c = mix(g1, g2, (y - .1) * 1.3) if i % 2 == 0 else mix(g2, g3, (y - .1) * 1.1)
                # Kontur: Abstand zum Außenrand
                d = min(seg_dist(x, y, *a, *b)[0], 1)
                return OUT if d < .018 else c
        # weicher Rand
        for i in range(10):
            a, b = pts[i], pts[(i + 1) % 10]
            if seg_dist(x, y, *a, *b)[0] < .02: return OUT
        return None
    return render(sh)
