"""Maakt modellen, texturen, iconen, geluiden en taalbestanden van Ten Rings: Ascension.
Gebruik: python3 tools/make_assets.py   (vereist pillow, numpy en ffmpeg)"""
import json, math, os, random, subprocess, tempfile, wave
import numpy as np
from PIL import Image

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources')
A = os.path.join(ROOT, 'assets', 'tenrings_ascension')
RINGS = ['storm', 'flame', 'tide', 'frost', 'stone', 'wind', 'sun', 'shadow', 'void', 'eternity']
COL = {'storm': (0x59D9FF, 0xE8FBFF), 'flame': (0xFF5A14, 0xFFD36B), 'tide': (0x1FA8E0, 0xB8FFF4), 'frost': (0x8FD8FF, 0xFFFFFF),
       'stone': (0xC98A3C, 0xFFE0A0), 'wind': (0x6CF2A8, 0xF0FFF4), 'sun': (0xFFB321, 0xFFF6D0), 'shadow': (0x8A3DFF, 0xFF4D88),
       'void': (0xC22BFF, 0xFF9A4D), 'eternity': (0xFFC94A, 0xFFFFFF)}
TEN = [COL[r] for r in RINGS]
COL['first'] = (0xFFE2A0, 0xFFFFFF)
# harnas, sierrand, stof, donker
PAL = {'storm': ((48, 62, 96), (206, 176, 96), (30, 52, 120), (26, 28, 40)), 'flame': ((120, 26, 20), (214, 150, 60), (46, 12, 12), (30, 20, 20)),
       'tide': ((24, 92, 104), (196, 140, 84), (14, 58, 92), (18, 34, 44)), 'frost': ((168, 196, 222), (110, 136, 190), (222, 236, 250), (62, 78, 112)),
       'stone': ((112, 100, 88), (170, 120, 62), (72, 52, 38), (62, 56, 52)), 'wind': ((206, 220, 208), (72, 148, 104), (38, 104, 78), (52, 62, 58)),
       'sun': ((236, 226, 204), (232, 176, 52), (196, 62, 36), (92, 74, 52)), 'shadow': ((36, 32, 48), (112, 70, 160), (22, 16, 32), (16, 14, 22)),
       'void': ((48, 26, 72), (186, 96, 190), (26, 12, 44), (18, 10, 28)), 'eternity': ((150, 26, 30), (244, 196, 82), (96, 12, 24), (40, 22, 22)),
       'first': ((34, 32, 42), (236, 214, 158), (226, 220, 206), (20, 18, 26))}


def rgb(c): return (c >> 16 & 255, c >> 8 & 255, c & 255)


class Model:
    SIZE = 256

    def __init__(self, ring):
        self.ring, self.bones, self.cubes = ring, [], []

    def bone(self, name, parent, x, y, z, rx=0, ry=0, rz=0):
        self.bones.append(dict(name=name, parent=parent, pivot=[x, y, z], rot=[round(math.radians(a), 4) for a in (rx, ry, rz)], cubes=[]))

    def box(self, bone, x, y, z, w, h, d, mat, grow=0.0):
        c = dict(box=[x, y, z, w, h, d], grow=grow, mat=mat)
        next(b for b in self.bones if b['name'] == bone)['cubes'].append(c)
        self.cubes.append(c)

    def pair(self, bone, x, y, z, w, h, d, mat, grow=0.0):
        """Zelfde blok links en rechts; bone begint met r_."""
        self.box(bone, x, y, z, w, h, d, mat, grow)
        self.box('l' + bone[1:], -x - w, y, z, w, h, d, mat, grow)

    def pairbone(self, name, parent, x, y, z, rx=0, ry=0, rz=0):
        self.bone('r_' + name, parent, x, y, z, rx, ry, rz)
        self.bone('l_' + name, 'l' + parent[1:] if parent and parent.startswith('r_') else parent, -x, y, z, rx, -ry, -rz)

    def save(self):
        size = self.SIZE
        base, glow = Image.new('RGBA', (size, size)), Image.new('RGBA', (size, size))
        order = sorted(self.cubes, key=lambda c: -(c['box'][4] + c['box'][5]))
        x = y = row = 0
        for c in order:
            w, h, d = (int(math.ceil(v)) for v in c['box'][3:])
            tw, th = 2 * (w + d), h + d
            if x + tw > size: x, y, row = 0, y + row, 0
            assert y + th <= size, f'{self.ring}: textuur vol'
            c['uv'] = [x, y]
            paint(base, glow, x, y, w, h, d, c['mat'], self.ring)
            x += tw
            row = max(row, th)
        os.makedirs(f'{A}/textures/entity', exist_ok=True)
        os.makedirs(f'{A}/guardians', exist_ok=True)
        base.save(f'{A}/textures/entity/{self.ring}.png')
        glow.save(f'{A}/textures/entity/{self.ring}_glow.png')
        out = [dict(b, cubes=[dict(box=c['box'], uv=c['uv'], grow=c['grow']) for c in b['cubes']]) for b in self.bones]
        json.dump(out, open(f'{A}/guardians/{self.ring}.json', 'w'), separators=(',', ':'))


def paint(base, glow, u, v, w, h, d, mat, ring):
    armor, trim, cloth, dark = PAL[ring]
    ga, gb = map(rgb, TEN[int(mat[4:])] if mat[4:].isdigit() else COL[ring])
    if mat[4:].isdigit(): mat = 'glow'
    tone = dict(armor=armor, trim=trim, cloth=cloth, dark=dark, helm=armor, metal=(168, 174, 190), glow=ga, seam=armor, robe=cloth, blade=(190, 198, 214),
                stone=(104, 98, 92), crystal=tuple((a + 255) // 2 for a in ga), face=dark).get(mat, armor)
    rnd = random.Random(f'{ring}{u}{v}')
    faces = dict(top=(u + d, v, w, d), bottom=(u + d + w, v, w, d), right=(u, v + d, d, h), front=(u + d, v + d, w, h), left=(u + d + w, v + d, d, h), back=(u + 2 * d + w, v + d, w, h))
    lum = dict(top=1.18, front=1.0, right=.86, left=.86, back=.8, bottom=.6)
    for name, (fx, fy, fw, fh) in faces.items():
        for j in range(fh):
            for i in range(fw):
                k = lum[name] * (1.08 - .30 * j / max(1, fh - 1)) + rnd.uniform(-.05, .05)
                c, a, g = tone, 255, None
                edge = i == 0 or j == 0 or i == fw - 1 or j == fh - 1
                if mat in ('armor', 'helm', 'seam'):
                    if edge and fw > 3 and fh > 3: k *= 1.22 if (j == 0 or i == 0) else .72
                    elif fw > 5 and fh > 5 and (i == 2 or i == fw - 3) and j % 4 == 2: c, k = trim, 1
                    if fw > 4 and fh > 4 and j == fh - 2: c, k = trim, k * 1.02
                elif mat == 'trim':
                    k *= 1.2 if (i + j) % 5 == 0 else 1
                    if edge: k *= .8
                elif mat in ('cloth', 'robe'):
                    k *= .86 + .22 * (.5 + .5 * math.sin(i * 1.7 + .4 * math.sin(j * .6)))
                    if fh > 6 and j >= fh - 2 and name in ('front', 'back', 'left', 'right'): c = trim
                    if mat == 'cloth' and fh > 12 and j > fh - 7 and rnd.random() < (j - fh + 7) * .07: a = 0
                    if fw > 6 and fh > 10 and name in ('front', 'back') and abs(math.hypot(i - fw / 2 + .5, j - fh * .42) - 2.6) < .55: c, g = trim, ga
                elif mat == 'dark':
                    if (i + 2 * j) % 4 == 0: k *= 1.3
                elif mat in ('metal', 'blade'):
                    k *= 1.15 if i == 0 or j == 0 else .95
                    if mat == 'blade' and name in ('left', 'right') and j >= fh - 1: g = ga
                elif mat == 'stone':
                    k *= .8 + .4 * rnd.random()
                    if (i * 3 + j * 5 + int(3 * math.sin(i * .9))) % 11 == 0: c, g, k = ga, ga, 1
                elif mat == 'crystal':
                    k *= .85 + .3 * ((i + j) % 3 == 0); g = tuple(int(x * .45) for x in ga)
                elif mat == 'glow':
                    c = gb if not edge else ga; g, k = c, 1
                if mat == 'seam' and fh > 4 and (i == fw // 2 or (j == fh // 2 and abs(i - fw // 2) < 3)): c, g, k = ga, ga, 1
                if mat in ('helm', 'face') and name == 'front':
                    if mat == 'face' or 2 <= j <= 6 and 1 <= i <= fw - 2: c, k = (12, 10, 14), 1
                    if j == (4 if mat == 'helm' else 3) and i not in (0, fw - 1, fw // 2): c, g, k = gb, gb, 1
                    if j == (3 if mat == 'helm' else 2) and i in (1, fw - 2): c, g, k = ga, ga, 1
                base.putpixel((fx + i, fy + j), tuple(max(0, min(255, int(x * k))) for x in c) + (a,))
                if g and a: glow.putpixel((fx + i, fy + j), tuple(g) + (255,))


def humanoid(ring, legs=True, cape=True, bulk=0, helm='helm', robe=False):
    m = Model(ring)
    hip = 11
    m.bone('body', None, 0, hip, 0)
    m.bone('head', 'body', 0, -12, 0)
    m.pairbone('arm', 'body', -6.8 - bulk, -10.5, 0)
    m.pairbone('fore', 'r_arm', 0, 6, 0)
    m.pairbone('leg', None, -2.7 - bulk * .4, hip, 0)
    m.pairbone('shin', 'r_leg', 0, 6, 0)
    m.bone('r_wpn', 'r_fore', 0, 8, 0)
    m.bone('l_wpn', 'l_fore', 0, 8, 0)
    b = bulk
    m.box('body', -5 - b, -12, -3, 10 + 2 * b, 7, 6, 'seam')
    m.box('body', -4, -5, -2, 8, 5, 4, 'dark')
    m.box('body', -4, -1.5, -2.5, 8, 2, 5, 'trim', .2)
    m.box('body', -1.5, -10.5, -3.8, 3, 3, 1, 'glow')
    m.box('body', -3, -13, -2.5, 6, 2, 5, 'trim')
    m.box('head', -3.5, -8, -3.5, 7, 8, 7, helm)
    m.pair('r_arm', -2, -1.5, -2, 4, 8, 4, 'dark')
    m.pair('r_arm', -3.5 - b * .5, -3, -3.5, 6 + b, 5, 7, 'armor')
    m.pair('r_arm', -4 - b * .5, 1, -3, 1, 3, 6, 'trim')
    m.pair('r_fore', -2, 0, -2, 4, 7, 4, 'armor', .25)
    if ring != 'eternity': m.pair('r_fore', -2, 1.5, -2, 4, 1, 4, 'glow', .5)
    m.pair('r_fore', -1.5, 6.5, -1.5, 3, 3, 3, 'dark')
    if legs:
        m.pair('r_leg', -2, 0, -2, 4, 6, 4, 'dark')
        m.pair('r_shin', -2.5, -1, -2.5, 5, 7, 5, 'armor')
        m.pair('r_shin', -2.5, 5, -4, 5, 2, 6, 'trim')
        m.pair('r_leg', -3, -.5, -3, 3, 6, 6, 'armor')
    if robe:
        m.bone('sway_robe', 'body', 0, 0, 0)
        m.box('sway_robe', -5, 0, -3.5, 10, 6, 7, 'robe')
        m.box('sway_robe', -6, 5, -4.5, 12, 7, 9, 'robe')
    else:
        m.bone('sway_front', 'body', 0, .3, -2.7)
        m.box('sway_front', -2.5, 0, -.5, 5, 9, 1, 'robe')
    if cape:
        m.bone('cape', 'body', 0, -12, 3.3)
        m.box('cape', -5 - b, 0, 0, 10 + 2 * b, 20, 1, 'cloth')
    return m


def sword(m, bone, length=19, width=3):
    m.box(bone, -.5, -.5, -2, 1, 1, 7, 'dark')
    m.box(bone, -1, -2, -3, 2, 4, 1, 'trim')
    m.box(bone, -.5, -width / 2, -3 - length, 1, width, length, 'blade')


def spear(m, bone, head='blade'):
    m.box(bone, -.5, -.5, -16, 1, 1, 32, 'trim')
    m.box(bone, -.5, -1.5, -24, 1, 3, 8, head)


def build():
    out = []
    # 1 Storm: bliksemspeer, gepunte kroon en stralende rugpennen
    m = humanoid('storm'); spear(m, 'r_wpn', 'glow'); m.box('r_wpn', -2.5, -.5, -17, 5, 1, 2, 'trim'); m.box('r_wpn', -.5, -3.5, -17, 1, 7, 2, 'trim')
    for i, a in enumerate((-50, -25, 0, 25, 50)):
        m.bone(f'spike{i}', 'head', 0, -6, 1, 12, 0, a); m.box(f'spike{i}', -.5, -8 - (a == 0) * 3, -.5, 1, 6 + (a == 0) * 3, 1, 'glow' if i % 2 == 0 else 'trim')
    for i, a in enumerate((-60, -30, 30, 60)):
        m.bone(f'float{i}', 'body', 0, -8, 5, -18, 0, a); m.box(f'float{i}', -1, -17, 0, 2, 9, 1, 'armor'); m.box(f'float{i}', -.5, -18, 0, 1, 11, 1, 'glow', .1)
    out.append(m)
    # 2 Vlam: samoerai met hoorns en een reuzenzwaard
    m = humanoid('flame', bulk=1); sword(m, 'r_wpn', 27, 4); m.box('head', -4.5, -4, -1, 9, 5, 6, 'armor', .1); m.box('head', -3, -1, -4.5, 6, 2, 1, 'trim')
    for s, n in ((-1, 'hr'), (1, 'hl')):
        m.bone(n, 'head', s * 2.5, -7.5, -3, 20, 0, s * 38); m.box(n, -.5, -8, -.5, 1, 8, 2, 'trim'); m.bone(n + '2', n, 0, -8, 0, 0, 0, -s * 42); m.box(n + '2', -.5, -6, -.5, 1, 6, 1, 'glow')
    for s in (-1, 1): m.box('body', -8 if s < 0 else 5, 0, -3, 3, 8, 6, 'armor')
    out.append(m)
    # 3 Getij: drietand, vinnen en een rugkam
    m = humanoid('tide'); m.box('r_wpn', -.5, -.5, -14, 1, 1, 30, 'trim'); m.box('r_wpn', -.5, -4.5, -15, 1, 9, 1, 'trim')
    for y in (-4.5, -.5, 3.5): m.box('r_wpn', -.5, y, -23 + abs(y + .5) * .5, 1, 1, 8, 'glow')
    m.bone('crest', 'head', 0, -8, 0, -14); m.box('crest', -.5, -7, -2, 1, 8, 9, 'cloth')
    for s, n in ((-1, 'r'), (1, 'l')):
        m.bone('fin_' + n, 'head', s * 3.5, -4, 0, 0, s * -28, 0); m.box('fin_' + n, -.5, -4, 0, 1, 7, 7, 'cloth')
        m.bone('afin_' + n, n + '_fore', s * 2.3, 1, 1, 0, 0, 0); m.box('afin_' + n, -.5, 0, 0, 1, 5, 6, 'cloth')
    out.append(m)
    # 4 Vorst: ijskroon, kristallen schouders en staf
    m = humanoid('frost', legs=False, robe=True); m.box('r_wpn', -.5, -.5, -14, 1, 1, 30, 'trim')
    for i in range(4):
        m.bone(f'gem{i}', 'r_wpn', 0, 0, -16, 0, 0, i * 90 + 45); m.box(f'gem{i}', -.5, 1, -5, 1, 3, 8, 'crystal')
    m.box('r_wpn', -1.5, -1.5, -18, 3, 3, 3, 'glow')
    for i in range(7):
        a = (i - 3) * 30; m.bone(f'ice{i}', 'head', 3.2 * math.sin(math.radians(a)), -7, -3.2 * math.cos(math.radians(a)), 10 * math.cos(math.radians(a)), 0, a * .28); m.box(f'ice{i}', -.5, -6 - 3 * (i % 2 == 1) - 2 * (i == 3), -.5, 1, 7 + 3 * (i % 2 == 1) + 2 * (i == 3), 1, 'crystal')
    for s, n in ((-1, 'r'), (1, 'l')):
        for i in range(4):
            m.bone(f'sh_{n}{i}', n + '_arm', s * (1 + i * .9), -2.5, (i % 2) * 3 - 1.5, 0, 0, s * (12 + i * 17)); m.box(f'sh_{n}{i}', -1, -8 + i, -1, 2, 8 - i, 2, 'crystal')
    out.append(m)
    # 5 Berg: kolos met reusachtige vuisten
    m = humanoid('stone', cape=False, bulk=3, helm='face')
    m.box('body', -8.5, -14, -4, 17, 9, 9, 'stone'); m.box('body', -5, -5, -3, 10, 5, 7, 'stone'); m.box('head', -4, -9, -3, 8, 4, 8, 'stone', .2); m.box('head', -4, -2, -4, 8, 3, 7, 'stone')
    m.pair('r_arm', -4.5, -4, -4.5, 8, 8, 9, 'stone'); m.pair('r_fore', -4, 0, -4, 8, 9, 8, 'stone'); m.pair('r_fore', -4.5, 7, -4.5, 9, 5, 9, 'stone'); m.pair('r_shin', -3.5, 0, -3.5, 7, 7, 7, 'stone')
    for i in range(5):
        m.bone(f'peak{i}', 'body', (i - 2) * 3.4, -12, 4, -28, 0, (i - 2) * 14); m.box(f'peak{i}', -1.5, -9 + abs(i - 2) * 1.5, -1.5, 3, 9, 3, 'stone')
    out.append(m)
    # 6 Wind: gesluierde danser met twee vleugelbladen
    m = humanoid('wind', helm='face')
    m.box('head', -4, -9, -3.5, 8, 9, 8, 'cloth', .2) if False else m.box('head', -4, -9, -2.5, 8, 9, 7, 'robe')
    m.box('head', -7, -9.5, -7, 14, 1, 14, 'trim'); m.box('head', -4.5, -11.5, -4.5, 9, 2, 9, 'armor'); m.box('head', -2, -13.5, -2, 4, 2, 4, 'trim')
    for w in ('r_wpn', 'l_wpn'):
        m.box(w, -.5, -.5, -3, 1, 1, 6, 'dark'); m.bone('fan_' + w[0], w, 0, 0, -3)
        for i in range(5):
            m.bone(f'fan_{w[0]}{i}', 'fan_' + w[0], 0, 0, 0, (i - 2) * 17, 0, 0); m.box(f'fan_{w[0]}{i}', -.5, -1, -13, 1, 2, 13, 'blade' if i % 2 else 'glow')
    for s, n in ((-1, 'r'), (1, 'l')):
        m.bone('sway_' + n, n + '_fore', 0, 5, 1); m.box('sway_' + n, -2.5, 0, -1, 5, 11, 1, 'cloth')
        m.bone('sway_b' + n, 'body', s * 4, -11, 3.6, 8, 0, s * -14); m.box('sway_b' + n, -1.5, 0, 0, 3, 22, 1, 'cloth')
    out.append(m)
    # 7 Zon: farao-achtige ridder met zonnerad en hellebaard
    m = humanoid('sun'); m.box('r_wpn', -.5, -.5, -18, 1, 1, 34, 'trim'); m.box('r_wpn', -.5, -5, -24, 1, 10, 6, 'blade'); m.box('r_wpn', -.5, -3, -28, 1, 6, 4, 'glow'); m.box('r_wpn', -1.5, -1.5, -18, 3, 3, 2, 'trim')
    m.box('head', -4.5, -8.5, -2, 9, 10, 6, 'trim'); m.box('head', -1, -11, -4, 2, 4, 2, 'glow')
    m.bone('spin', 'body', 0, -13, 6)
    for i in range(16):
        m.bone(f'ray{i}', 'spin', 0, 0, 0, 0, 0, i * 22.5); m.box(f'ray{i}', -2.2, -11, -.5, 4, 2, 1, 'trim'); m.box(f'ray{i}', -.5, -17 if i % 2 == 0 else -14, -.4, 1, 6 if i % 2 == 0 else 3, 1, 'glow')
    out.append(m)
    # 8 Schaduw: kap, rafelmantel en twee katana's
    m = humanoid('shadow', helm='face'); sword(m, 'r_wpn', 23, 2); sword(m, 'l_wpn', 23, 2)
    m.box('head', -4, -9, -3.5, 8, 2, 8, 'robe', .3); m.box('head', -4, -7.5, -3, 1, 8, 7, 'robe', .3); m.box('head', 3, -7.5, -3, 1, 8, 7, 'robe', .3); m.box('head', -3, -7.5, 3.2, 6, 8, 1, 'robe', .3)
    m.bone('hood', 'head', 0, -8.5, 3.5, -38); m.box('hood', -2, -1, 0, 4, 3, 6, 'robe')
    for i, x in enumerate((-7, -3.5, 3.5, 7)):
        m.bone(f'sway_{i}', 'body', x * .7, -9, 3.8, 10, 0, -x * 3); m.box(f'sway_{i}', -1.5, 0, 0, 3, 24, 1, 'cloth')
    m.box('body', -6, -13.5, -3.5, 12, 3, 7, 'robe', .1)
    out.append(m)
    # 9 Leegte: zwevend wezen met vier armen en een kapot aureool
    m = humanoid('void', legs=False, robe=True, helm='face')
    m.box('head', -4, -9, -3.5, 8, 3, 8, 'armor'); m.box('head', -1, -14, -2, 2, 6, 3, 'glow')
    for s, n in ((-1, 'r'), (1, 'l')):
        m.bone(n + '_arm2', 'body', s * 6, -6, 1, 0, 0, s * 20); m.box(n + '_arm2', -1.5, 0, -1.5, 3, 7, 3, 'dark')
        m.bone(n + '_fore2', n + '_arm2', 0, 7, 0, -50); m.box(n + '_fore2', -1.5, 0, -1.5, 3, 7, 3, 'armor', .2); m.box(n + '_fore2', -1, 7, -1, 2, 4, 1, 'glow')
        m.bone('horn_' + n, 'head', s * 3.5, -7, 0, 0, 0, s * 55); m.box('horn_' + n, -1, -7, -1, 2, 7, 2, 'armor'); m.bone('horn2_' + n, 'horn_' + n, 0, -7, 0, 0, 0, -s * 60); m.box('horn2_' + n, -.5, -7, -.5, 1, 7, 1, 'glow')
    m.bone('spin', 'body', 0, -15, 6)
    for i in (0, 1, 2, 4, 5, 7, 8, 9, 11):
        m.bone(f'ray{i}', 'spin', 0, 0, 0, 0, 0, i * 30); m.box(f'ray{i}', -2.5, -12, -.5, 5, 2, 1, 'armor'); m.box(f'ray{i}', -.5, -15, -.4, 1, 4, 1, 'glow')
    m.bone('sway_t', 'sway_robe', 0, 12, 0); m.box('sway_t', -4, 0, -3, 8, 5, 6, 'cloth')
    out.append(m)
    # 10 Eeuwigheid: de keizer, met kroon, baard, dubbel aureool en mantel
    m = humanoid('eternity', robe=True, bulk=1, legs=False)
    m.box('head', -4.5, -10, -4.5, 9, 3, 9, 'trim'); m.box('head', -7, -14, -3, 14, 1, 7, 'trim'); m.box('head', -3, -13, -3, 6, 4, 6, 'armor')
    for x in (-6, -3, 2, 5): m.box('head', x, -13, -3, 1, 4, 1, 'glow')
    m.box('head', -1.5, -1, -4, 3, 7, 1, 'metal'); m.box('body', -8, -14, -4, 16, 3, 9, 'trim'); m.box('body', -3, -8, -4.2, 6, 1, 1, 'glow')
    for w in ('r_fore', 'l_fore'):
        for i in range(5): m.box(w, -2.8, .2 + i * 1.35, -2.8, 5.6, .9, 5.6, 'glow' if i % 2 == 0 else 'trim')
    m.bone('spin', 'body', 0, -15, 7)
    for i in range(20):
        m.bone(f'ray{i}', 'spin', 0, 0, 0, 0, 0, i * 18); m.box(f'ray{i}', -2.3, -14, -.5, 5, 2, 1, 'trim')
        if i % 2 == 0: m.box(f'ray{i}', -1, -20, -.5, 2, 6, 1, 'glow')
    m.bone('spin2', 'body', 0, -15, 8.5)
    for i in range(10): m.bone(f'orb{i}', 'spin2', 0, 0, 0, 0, 0, i * 36); m.box(f'orb{i}', -1.5, -24.5, -.5, 3, 3, 1, 'trim'); m.box(f'orb{i}', -.5, -23.5, -.8, 1, 1, 1, 'glow', .3)
    out.append(m)
    # 11 De Eerste Drager: obsidiaan en witgoud, een kroon van tien kleuren, twee geestarmen en zwevende klingen
    m = humanoid('first', legs=False, robe=True)
    m.box('head', -4.2, -8.6, -4.2, 8.4, 2, 8.4, 'trim'); m.box('head', -1, -12, -4.4, 2, 5, 1, 'glow'); m.box('head', -4, -2.5, -4, 8, 3, 7, 'armor', .1)
    for i in range(10):
        a = (i - 4.5) * 27; x, z = 3.9 * math.sin(math.radians(a)), -3.9 * math.cos(math.radians(a)); h = 4 + (3 if i in (4, 5) else 1.5 if i % 2 else 0)
        m.bone(f'crown{i}', 'head', x, -8, z, 12 * math.cos(math.radians(a)), 0, a * .2); m.box(f'crown{i}', -.5, -h, -.5, 1, h, 1, 'trim'); m.box(f'crown{i}', -.5, -h - 1.5, -.5, 1, 2, 1, f'glow{i}', .15)
    for s, n in ((-1, 'r'), (1, 'l')):
        m.box(n + '_arm', -3.9 if s < 0 else -3.1, -4, -4, 7, 3, 8, 'trim')
        for i in range(3): m.bone(f'pl_{n}{i}', n + '_arm', s * (2.2 + i * 1.1), -2.6 + i * 1.4, 0, 0, 0, s * (38 + i * 20)); m.box(f'pl_{n}{i}', -1, -7 + i, -2.5, 1, 7 - i, 5, 'armor'); m.box(f'pl_{n}{i}', -1.2, -7.6 + i, -1, 1, 2, 2, 'glow')
        for i in range(5): m.box(n + '_fore', -2.7, .1 + i * 1.35, -2.7, 5.4, .9, 5.4, f'glow{i * 2 + (s > 0)}')
        m.bone(n + '_arm2', 'body', s * 6, -7, 2, 0, 0, s * 34); m.box(n + '_arm2', -1.5, 0, -1.5, 3, 7, 3, 'armor'); m.box(n + '_arm2', -2, 5.5, -2, 4, 1, 4, 'trim')
        m.bone(n + '_fore2', n + '_arm2', 0, 7, 0, -58); m.box(n + '_fore2', -1.5, 0, -1.5, 3, 7, 3, 'dark'); m.box(n + '_fore2', -2, 2, -2, 4, 1, 4, 'glow', .1); m.box(n + '_fore2', -1, 7, -1, 2, 3, 1, 'trim')
        m.bone('sway_' + n, 'body', s * 4.6, -11, 3.6, 10, 0, -s * 16); m.box('sway_' + n, -2, 0, 0, 4, 25, 1, 'cloth')
    sword(m, 'r_wpn', 25, 3); m.box('r_wpn', -.5, -.5, -27, 1, 1, 24, 'glow', .12)
    m.box('r_wpn', -1, -4, -3.5, 2, 8, 1, 'trim')
    for i in range(3): m.box('body', -3.2 + i * .6, -8.2 + i * 2, -3.6, 6.4 - i * 1.2, 1, 1, 'trim')
    for i, a in enumerate((-68, -42, 42, 68)):
        m.bone(f'float{i}', 'body', 0, -9, 7, -12, 0, a); m.box(f'float{i}', -1, -23, 0, 2, 11, 1, 'blade'); m.box(f'float{i}', -1.5, -13, -.3, 3, 1, 1.6, 'trim'); m.box(f'float{i}', -.5, -24, 0, 1, 12, 1, f'glow{i * 3}', .12)
    m.bone('sway_t', 'sway_robe', 0, 12, 0); m.box('sway_t', -5, 0, -3.5, 10, 6, 7, 'cloth')
    out.append(m)
    for m in out: m.save()


def icons():
    d = f'{A}/textures/item'; os.makedirs(d, exist_ok=True); os.makedirs(f'{A}/models/item', exist_ok=True)
    N = 128
    for ring in RINGS:
        a, b = (np.array(rgb(c)) / 255 for c in COL[ring])
        im = np.zeros((N, N, 4)); z = np.full((N, N), -9.0)
        tilt = math.radians(58)
        for u in np.linspace(0, 2 * math.pi, 900):
            for v in np.linspace(0, 2 * math.pi, 60):
                R, r = 1, .21
                p = np.array([math.cos(u) * (R + r * math.cos(v)), r * math.sin(v), math.sin(u) * (R + r * math.cos(v))]); n = np.array([math.cos(u) * math.cos(v), math.sin(v), math.sin(u) * math.cos(v)])
                c, s = math.cos(tilt), math.sin(tilt); rx = lambda q: np.array([q[0], q[1] * c - q[2] * s, q[1] * s + q[2] * c]); rz = lambda q: np.array([q[0] * .92 - q[1] * .39, q[0] * .39 + q[1] * .92, q[2]])
                p, n = rz(rx(p)), rz(rx(n)); i, j = int(N / 2 + p[0] * N * .385), int(N / 2 - p[1] * N * .385)
                if z[j, i] < p[2]:
                    z[j, i] = p[2]; l = max(0, n @ np.array([.4, .75, .53])); sp = max(0, n @ np.array([.2, .5, .84])) ** 18
                    groove = abs(math.sin(u * 14)) < .5 and abs(math.cos(v) - .9) < .35
                    col = np.array([.56, .40, .18]) * .45 + a * .35; col = col * (.35 + .95 * l) + sp * .7
                    if groove: col = b * .55 + a * .6
                    im[j, i] = [*np.clip(col, 0, 1), 1]
        small = np.zeros((32, 32, 4)); k = N // 32
        for j in range(32):
            for i in range(32):
                t = im[j * k:(j + 1) * k, i * k:(i + 1) * k].reshape(-1, 4); w = t[:, 3].sum()
                if w > k * k * .4: small[j, i] = [*(t[:, :3].sum(0) / w), 1]
        o = small.copy()
        for j in range(32):
            for i in range(32):
                if small[j, i, 3] == 0 and any(0 <= j + y < 32 and 0 <= i + x < 32 and small[j + y, i + x, 3] for x, y in ((1, 0), (-1, 0), (0, 1), (0, -1))): o[j, i] = [*(a * .22), 1]
        Image.fromarray((o * 255).astype('uint8'), 'RGBA').save(f'{d}/ring_{ring}.png')
        json.dump({'parent': 'item/generated', 'textures': {'layer0': f'tenrings_ascension:item/ring_{ring}'}}, open(f'{A}/models/item/ring_{ring}.json', 'w'))
        json.dump({'parent': 'item/template_spawn_egg'}, open(f'{A}/models/item/guardian_{ring}_spawn_egg.json', 'w'))
    # Hart van de Eerste: een lichtende kern in gekruiste ringen met tien kleuren
    N = 128; im = np.zeros((N, N, 4)); z = np.full((N, N), -9.0)
    for turn, tip in ((.5, 1.15), (-.5, 1.15), (0, .25)):
        for u in np.linspace(0, 2 * math.pi, 1500):
            for v in np.linspace(0, 2 * math.pi, 26):
                R, r = 1, .085; cv, sv = math.cos(v), math.sin(v); p = np.array([math.cos(u) * (R + r * cv), r * sv, math.sin(u) * (R + r * cv)]); q = np.array([math.cos(u) * cv, sv, math.sin(u) * cv])
                def turnit(w):
                    c, s_ = math.cos(tip), math.sin(tip); w = np.array([w[0], w[1] * c - w[2] * s_, w[1] * s_ + w[2] * c]); c, s_ = math.cos(turn * 1.6), math.sin(turn * 1.6)
                    return np.array([w[0] * c - w[1] * s_, w[0] * s_ + w[1] * c, w[2]])
                p, q = turnit(p), turnit(q); i, j = int(N / 2 + p[0] * N * .43), int(N / 2 - p[1] * N * .43)
                if z[j, i] < p[2]:
                    z[j, i] = p[2]; col = np.array(rgb(TEN[int(u / 2 / math.pi * 10) % 10][0])) / 255; l = max(0, q @ np.array([.4, .75, .53])); im[j, i] = [*np.clip(col * (.45 + .8 * l) + l ** 12 * .6, 0, 1), 1]
    for j in range(N):
        for i in range(N):
            r = math.hypot(i - 63.5, j - 63.5) / 27
            if r < 1 and z[j, i] < math.sqrt(1 - r * r) * .5: k = 1 - r * r; im[j, i] = [1, .80 + .20 * k, .48 + .52 * k ** .7, 1]
    small = np.zeros((32, 32, 4)); k = N // 32
    for j in range(32):
        for i in range(32):
            q = im[j * k:(j + 1) * k, i * k:(i + 1) * k].reshape(-1, 4); w = q[:, 3].sum()
            if w > k * k * .35: small[j, i] = [*(q[:, :3].sum(0) / w), 1]
    o = small.copy()
    for j in range(32):
        for i in range(32):
            if small[j, i, 3] == 0 and any(0 <= j + y < 32 and 0 <= i + x < 32 and small[j + y, i + x, 3] for x, y in ((1, 0), (-1, 0), (0, 1), (0, -1))): o[j, i] = [.16, .12, .08, 1]
    Image.fromarray((o * 255).astype('uint8'), 'RGBA').save(f'{d}/first_heart.png')
    json.dump({'parent': 'item/generated', 'textures': {'layer0': 'tenrings_ascension:item/first_heart'}}, open(f'{A}/models/item/first_heart.json', 'w'))
    g = Image.new('RGBA', (32, 32))
    for j in range(32):
        for i in range(32):
            x, y = i - 15.5, j - 17.5; r = math.hypot(x, y)
            if r < 11.5:
                l = 1.05 - .035 * (x + y) * .5 + (.22 if 9 < r < 10.4 else 0) - (.28 if r > 10.4 else 0) - (.14 if 5.4 < r < 6.3 else 0) + (.25 if r < 2.5 else 0)
                g.putpixel((i, j), tuple(int(max(0, min(255, c * l))) for c in (214, 158, 62)) + (255,))
            elif j in (2, 3) and 3 <= i <= 28: g.putpixel((i, j), (122, 30, 30, 255) if j == 2 else (80, 18, 22, 255))
            elif 4 <= j <= 8 and i in (9, 22): g.putpixel((i, j), (196, 60, 50, 255))
    g.save(f'{d}/celestial_gong.png')
    json.dump({'parent': 'item/handheld', 'textures': {'layer0': 'tenrings_ascension:item/celestial_gong'}}, open(f'{A}/models/item/celestial_gong.json', 'w'))


def sounds():
    d = f'{A}/sounds'; os.makedirs(d, exist_ok=True); sr = 44100; rng = np.random.default_rng(3)
    def t(s): return np.arange(int(sr * s)) / sr
    def low(x, f):  # eenvoudig laagdoorlaatfilter in het frequentiedomein
        X = np.fft.rfft(x); q = np.fft.rfftfreq(len(x), 1 / sr); return np.fft.irfft(X / (1 + (q / f) ** 4), len(x))
    def band(x, a, b): return low(x, b) - low(x, a)
    def phase(f): return 2 * np.pi * np.cumsum(f) / sr
    def hall(x, s=1.4, mix=.35):
        n = rng.standard_normal(int(sr * s)) * np.exp(-np.arange(int(sr * s)) / sr * 3.6); n = low(n, 5000); L = len(x) + len(n)
        y = np.fft.irfft(np.fft.rfft(x, L) * np.fft.rfft(n, L), L); y /= np.abs(y).max() + 1e-9; z = np.zeros(L); z[:len(x)] = x; return z * (1 - mix) + y * mix * np.abs(x).max()
    snd = {}
    x = t(2.5); k = x / 2.5; snd['charge'] = (np.sin(phase(70 + 420 * k ** 2.4)) * .5 + np.sin(phase(141 + 850 * k ** 2.4)) * .25 + band(rng.standard_normal(len(x)), 400, 6000) * 1.2 * k ** 2) * k ** 1.4 * (.75 + .25 * np.sin(phase(5 + 22 * k))) * np.clip((2.5 - x) * 30, 0, 1)
    x = t(2.2); boom = np.sin(phase(30 + 90 * np.exp(-x * 9))) * np.exp(-x * 2.3) * 1.4 + low(rng.standard_normal(len(x)), 900) * np.exp(-x * 5) * 3 + band(rng.standard_normal(len(x)), 1500, 9000) * np.exp(-x * 16); snd['impact'] = hall(np.tanh(boom * 1.5), 1.8, .3)
    x = t(1.5); w = .5 + .5 * np.sin(phase(8 + 5 * x)); snd['whirl'] = hall((np.sin(phase(420 + 60 * w)) * .2 + np.sin(phase(1260 + 90 * w)) * .08 + band(rng.standard_normal(len(x)), 600, 4200) * 1.4 * w) * np.sin(np.pi * x / 1.5), 1, .25)
    x = t(2.0); e = np.clip(x * 25, 0, 1) * np.clip((2 - x) * 2.2, 0, 1); snd['beam'] = np.tanh((np.sin(phase(55 + 2 * np.sin(x * 40))) * 1.2 + np.sin(phase(110 + 0 * x)) * .6 + np.sin(phase(331 + 6 * np.sin(x * 31))) * .25 + band(rng.standard_normal(len(x)), 300, 5000) * 1.6) * e * 1.3)
    x = t(2.2); snd['chime'] = hall(sum(np.sin(phase(f + 0 * x)) * np.exp(-x * dcy) * a for f, a, dcy in ((392, .5, 2), (587, .35, 2.4), (1046, .25, 3.2), (1571, .16, 4), (2637, .1, 6))), 2, .35)
    x = t(2.6); snd['time_stop'] = hall(np.tanh(np.sin(phase(520 * np.exp(-x * 2.6) + 28)) * np.exp(-x * 1.1) * 1.4 + band(rng.standard_normal(len(x)), 200, 3000) * np.exp(-x * 5)) + sum(np.exp(-((x - c) * 130) ** 2) * np.sin(x * 9000) * .5 for c in (1.0, 1.5, 2.0)), 1.6, .3)
    x = t(.7); snd['slash'] = hall((band(rng.standard_normal(len(x)), 1800, 11000) * np.exp(-((x - .09) * 16) ** 2) * 2.4 + np.sin(phase(3100 - 1500 * x)) * np.exp(-x * 13) * .35), .8, .22)
    # fusie: twee tonen schuiven naar elkaar en klappen na 1,5 s samen; ascend: een stijgend koor met een slag op 3 s
    x = t(3.0); k = np.clip(x / 1.5, 0, 1); pre = (x < 1.5); post = np.clip(x - 1.5, 0, None)
    duo = (np.sin(phase(150 + 180 * k ** 2)) + np.sin(phase(620 - 290 * k ** 2)) + .4 * np.sin(phase(305 + 360 * k ** 2))) * k ** 1.3 * (.7 + .3 * np.sin(phase(6 + 26 * k))) * .45 + band(rng.standard_normal(len(x)), 900, 8000) * k ** 3 * .9
    hit = np.sin(phase(38 + 110 * np.exp(-post * 10))) * np.exp(-post * 2.6) * 1.5 + band(rng.standard_normal(len(x)), 1200, 9000) * np.exp(-post * 9) * 1.3 + sum(np.sin(phase(f + 0 * x)) * np.exp(-post * 2.2) * .22 for f in (330, 495, 660, 990))
    snd['fusion'] = hall(np.tanh(np.where(pre, duo, hit)), 1.8, .32)
    x = t(5.5); k = np.clip(x / 3, 0, 1); post = np.clip(x - 3, 0, None)
    choir = sum(np.sin(phase(f * (1 + .004 * np.sin(x * (4.1 + i))) * (1 + .5 * k ** 3))) * a for i, (f, a) in enumerate(((98, .5), (147, .4), (196, .35), (294, .25), (392, .2), (588, .12)))) * k ** 1.5 * .8 + band(rng.standard_normal(len(x)), 500, 7000) * k ** 4 * 1.2
    bloom = np.sin(phase(34 + 100 * np.exp(-post * 8))) * np.exp(-post * 1.9) * 1.4 + band(rng.standard_normal(len(x)), 1000, 9000) * np.exp(-post * 7) * 1.3 + sum(np.sin(phase(f * (1 + .003 * np.sin(x * (5 + i))))) * np.exp(-post * .9) * .2 for i, f in enumerate((196, 294, 392, 494, 588, 784)))
    snd['ascend'] = hall(np.tanh(np.where(x < 3, choir, bloom)) * np.clip((5.5 - x) * 2, 0, 1), 2, .38)
    for name, y in snd.items():
        y = (y / np.abs(y).max() * .9 * 32767).astype('<i2')
        with tempfile.NamedTemporaryFile(suffix='.wav', delete=False) as f: tmp = f.name
        with wave.open(tmp, 'wb') as f: f.setnchannels(1); f.setsampwidth(2); f.setframerate(sr); f.writeframes(y.tobytes())
        subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', tmp, '-c:a', 'libvorbis', '-q:a', '4', f'{d}/{name}.ogg'], check=True); os.remove(tmp)
    json.dump({n: {'sounds': [f'tenrings_ascension:{n}']} for n in snd}, open(f'{A}/sounds.json', 'w'), indent=1)


def texts():
    os.makedirs(f'{A}/lang', exist_ok=True)
    names = {
        'storm': ('Ring of Storms', 'Ring van de Storm', "Heaven's Wrath", 'Hemelse Toorn', 'Raiden, Storm Warden', 'Raiden, Wachter van de Storm', 'The sky answers only to him.', 'De hemel luistert alleen naar hem.'),
        'flame': ('Ring of Flame', 'Ring van de Vlam', 'Dragon Inferno', 'Drakeninferno', 'Kagutsu, Ember Shogun', 'Kagutsu, Shogun van de Vlam', 'His blade has never cooled.', 'Zijn zwaard is nooit afgekoeld.'),
        'tide': ('Ring of Tides', 'Ring van het Getij', 'Leviathan Surge', 'Leviathanvloed', 'Nerath, Tide Sovereign', 'Nerath, Heerser van het Getij', 'The sea remembers every name.', 'De zee onthoudt elke naam.'),
        'frost': ('Ring of Frost', 'Ring van de Vorst', 'Absolute Zero', 'Absoluut Nulpunt', 'Yukara, Pale Empress', 'Yukara, Bleke Keizerin', 'Where she walks, time stands still.', 'Waar zij loopt, staat alles stil.'),
        'stone': ('Ring of the Mountain', 'Ring van de Berg', "Mountain's Fist", 'Vuist van de Berg', 'Gorran, Living Mountain', 'Gorran, de Levende Berg', 'Older than the road that leads here.', 'Ouder dan de weg hierheen.'),
        'wind': ('Ring of Winds', 'Ring van de Wind', 'Dragon Tempest', 'Drakentornado', 'Sylphane, Tempest Dancer', 'Sylphane, Danser van de Storm', 'You will hear her before you see her.', 'Je hoort haar voor je haar ziet.'),
        'sun': ('Ring of the Sun', 'Ring van de Zon', 'Solar Lance', 'Zonnelans', 'Amenra, Dawn Herald', 'Amenra, Heraut van de Dageraad', 'Kneel, or be light.', 'Kniel, of word licht.'),
        'shadow': ('Ring of Shadows', 'Ring van de Schaduw', 'Thousand Cuts', 'Duizend Sneden', 'Kuro, the Unseen', 'Kuro, de Ongeziene', 'You were already cut.', 'Je was al geraakt.'),
        'void': ('Ring of the Void', 'Ring van de Leegte', 'Singularity', 'Singulariteit', 'Xal-Vorath, Hollow Star', 'Xal-Vorath, de Holle Ster', 'Nothing leaves. Nothing returns.', 'Niets ontsnapt. Niets keert terug.'),
        'eternity': ('Ring of Eternity', 'Ring van de Eeuwigheid', 'Verdict of Eternity', 'Oordeel der Eeuwigheid', 'Wenzhao, Keeper of the Ten', 'Wenzhao, Hoeder van de Tien', 'A thousand years. One bearer.', 'Duizend jaar. Eén drager.')}
    base = {
        'itemGroup.tenrings_ascension': ('Ten Rings: Ascension',) * 2, 'item.tenrings_ascension.celestial_gong': ('Celestial Gong', 'Hemelse Gong'), 'entity.tenrings_ascension.flying_ring': ('Flying Ring', 'Vliegende Ring'),
        'key.categories.ascension': ('Ten Rings: Ascension',) * 2, 'key.ascension.cast': ('Use ring skill', 'Ringskill gebruiken'), 'key.ascension.wheel': ('Choose ring', 'Ring kiezen'), 'key.ascension.film': ('Toggle cinematic camera', 'Filmcamera aan/uit'),
        'ascension.locked': ('You do not carry this ring yet.', 'Je draagt deze ring nog niet.'), 'ascension.none': ('You carry no rings yet. Strike the Celestial Gong.', 'Je draagt nog geen ringen. Sla op de Hemelse Gong.'),
        'ascension.cooldown': ('Ready in %s s', 'Klaar over %s s'), 'ascension.film.on': ('Cinematic camera on', 'Filmcamera aan'), 'ascension.film.off': ('Cinematic camera off', 'Filmcamera uit'), 'ascension.wheel': ('Choose a ring', 'Kies een ring'), 'ascension.wheel.locked': ('Not yet earned', 'Nog niet verdiend'),
        'ascension.ring.number': ('Ring %s of 10', 'Ring %s van 10'), 'ascension.ring.unlocks': ('Unlocks: %s', 'Ontgrendelt: %s'), 'ascension.ring.use': ('Right-click to absorb', 'Rechtsklik om op te nemen'), 'ascension.ring.known': ('You already carry this ring.', 'Je draagt deze ring al.'), 'ascension.ring.early': ('First claim ring %s.', 'Neem eerst ring %s op.'),
        'ascension.unlocked': ('Skill unlocked: %s.', 'Skill ontgrendeld: %s.'), 'ascension.unlocked.keys': ('Press %s to use it, %s to choose a ring.', 'Druk op %s om hem te gebruiken, op %s om een ring te kiezen.'), 'ascension.complete': ('All ten rings are yours. The Ten Rings awaken.', 'Alle tien de ringen zijn van jou. De Ten Rings ontwaken.'),
        'ascension.gong.use': ('Right-click: summon the next guardian', 'Rechtsklik: roep de volgende bewaker op'), 'ascension.gong.pick': ('Sneak + right-click: choose a guardian', 'Sluipen + rechtsklik: kies een bewaker'), 'ascension.gong.picked': ('The gong calls: %s', 'De gong roept: %s'), 'ascension.gong.peaceful': ('Guardians do not answer on Peaceful.', 'Bewakers komen niet op Vredig.'),
        'ascension.gong.busy': ('A guardian is already here.', 'Er is al een bewaker in de buurt.'), 'ascension.gong.space': ('Not enough open space ahead of you.', 'Er is te weinig open ruimte voor je.'), 'ascension.command.rings': ('Rings: %s', 'Ringen: %s')}
    base.update({
        'item.tenrings_ascension.first_heart': ('Heart of the First', 'Hart van de Eerste'), 'entity.tenrings_ascension.guardian_first': ('Tianming, the First Bearer', 'Tianming, de Eerste Drager'), 'ascension.name.first': ('Tianming', 'Tianming'),
        'ascension.title.first': ('Every ring you wear was his.', 'Elke ring die jij draagt, was ooit van hem.'), 'ascension.skill.first': ('Judgement of the First', 'Oordeel van de Eerste'),
        'ascension.skill.deluge': ('Thunder Deluge', 'Onweersvloed'), 'ascension.skill.firestorm': ('Phoenix Firestorm', 'Vuurtornado'), 'ascension.skill.glacier': ('Falling Glacier', 'Hemelgletsjer'), 'ascension.skill.eclipse': ('Total Eclipse', 'Totale Eclips'), 'ascension.skill.endtime': ('End of Time', 'Einde der Tijden'),
        'ascension.combo': ('Combo ready', 'Combo klaar'), 'ascension.combo.with': ('Combo with %s: %s', 'Combo met %s: %s'), 'ascension.combo.locked': ('Combo: earn more rings', 'Combo: verdien eerst meer ringen'),
        'ascension.level': ('Level %s', 'Level %s'), 'ascension.level.up': ('%s reached level %s: more damage, shorter cooldown.', '%s is nu level %s: meer schade, kortere cooldown.'), 'ascension.level.max': ('%s mastered (level %s): its skill takes its final form.', '%s is meester (level %s): de skill krijgt zijn sterkste vorm.'),
        'ascension.form': ('Ascended', 'Ascended'), 'key.ascension.form': ('Ascended form', 'Ascended-vorm'), 'ascension.form.locked': ('Only the heart of the First Bearer unlocks this form.', 'Alleen het hart van de Eerste Drager ontgrendelt deze vorm.'), 'ascension.form.end': ('The Ascended form fades.', 'De Ascended-vorm dooft uit.'),
        'ascension.phase.2': ('The Second Life', 'Het Tweede Leven'), 'ascension.phase.2.line': ('He fuses what you kept apart.', 'Hij smelt samen wat jij gescheiden hield.'), 'ascension.phase.3': ('The Last Life', 'Het Laatste Leven'), 'ascension.phase.3.line': ('All ten. At once.', 'Alle tien. Tegelijk.'),
        'ascension.ring.again': ('Right-click: +15 ring experience', 'Rechtsklik: +15 ringervaring'), 'ascension.ring.xp': ('%s: +%s experience', '%s: +%s ervaring'), 'ascension.ring.full': ('This ring has already reached level 5.', 'Deze ring is al level 5.'),
        'ascension.whisper': ('The gong trembles. Something older than the rings has heard you.', 'De gong trilt. Iets dat ouder is dan de ringen heeft je gehoord.'),
        'ascension.heart.form': ('Right-click: unlock the Ascended form', 'Rechtsklik: ontgrendel de Ascended-vorm'), 'ascension.heart.again': ('Right-click: +%s experience for every ring', 'Rechtsklik: +%s ervaring voor elke ring'), 'ascension.heart.early': ('The heart only answers a bearer of all ten rings.', 'Het hart luistert alleen naar een drager van alle tien de ringen.'),
        'ascension.heart.full': ('Every ring has already reached level 5.', 'Alle ringen zijn al level 5.'), 'ascension.heart.xp': ('All rings: +%s experience', 'Alle ringen: +%s ervaring'), 'ascension.form.unlocked': ('The Ascended form is yours. Press %s to transform.', 'De Ascended-vorm is van jou. Druk op %s om te transformeren.'),
        'ascension.command.levels': ('Ring levels: %s', 'Ringlevels: %s')})
    for col, lang in enumerate(('en_us', 'nl_nl')):
        o = {k: v[col] for k, v in base.items()}
        for r, n in names.items():
            o[f'item.tenrings_ascension.ring_{r}'] = o[f'ascension.ring.{r}'] = n[col]; o[f'ascension.skill.{r}'] = n[2 + col]; o[f'entity.tenrings_ascension.guardian_{r}'] = n[4 + col]; o[f'ascension.title.{r}'] = n[6 + col]; o[f'ascension.name.{r}'] = n[4 + col].split(',')[0]
            o[f'item.tenrings_ascension.guardian_{r}_spawn_egg'] = (n[4] + ' Spawn Egg', 'Spawnei: ' + n[5])[col]
        json.dump(o, open(f'{A}/lang/{lang}.json', 'w'), indent=1, ensure_ascii=False)
    d = os.path.join(ROOT, 'data', 'tenrings_ascension', 'recipes'); os.makedirs(d, exist_ok=True)
    json.dump({'type': 'minecraft:crafting_shaped', 'category': 'misc', 'pattern': ['GEG', 'ABA', 'GGG'], 'key': {'G': {'item': 'minecraft:gold_ingot'}, 'E': {'item': 'minecraft:ender_pearl'}, 'A': {'item': 'minecraft:amethyst_shard'}, 'B': {'item': 'minecraft:bell'}}, 'result': {'item': 'tenrings_ascension:celestial_gong'}}, open(f'{d}/celestial_gong.json', 'w'), indent=1)


if __name__ == '__main__':
    build(); icons(); sounds(); texts()
