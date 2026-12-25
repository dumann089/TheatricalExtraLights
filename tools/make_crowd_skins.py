# Gera as skins do bloco Crowd Member (textures/crowd/skin_XX.png) e o icone do item.
# Uso: python3 tools/make_crowd_skins.py   (precisa de Pillow)
#
# Cada skin e deterministica (seed). Usa as duas camadas da skin do Minecraft: a base (corpo, roupa, rosto)
# e o overlay (volume de cabelo, bone, oculos, jaqueta, cordao, pulseiras...). Skins "_slim" usam bracos de 3 px.
import os
import random
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.join(HERE, "..", "common", "src", "main", "resources", "assets", "theatricalextralights", "textures")
OUT = os.path.join(ROOT, "crowd")
ITEM = os.path.join(ROOT, "item")

N_WIDE = 32
N_SLIM = 16

SKIN_TONES = [(255, 226, 200), (245, 205, 170), (232, 184, 140), (214, 160, 112), (180, 120, 80), (140, 88, 58), (104, 64, 44), (80, 50, 36)]
HAIR_COLORS = [(20, 16, 14), (48, 32, 22), (86, 56, 32), (128, 84, 44), (176, 130, 66), (222, 190, 112), (150, 44, 30), (196, 196, 204),
               (36, 36, 60), (214, 70, 150), (60, 150, 210), (110, 60, 170), (40, 160, 110)]
NATURAL_HAIR = HAIR_COLORS[:8]
CLOTH = [(200, 40, 44), (46, 96, 204), (44, 166, 96), (236, 204, 48), (150, 66, 196), (244, 244, 244), (34, 34, 40), (240, 124, 34),
         (34, 176, 196), (232, 104, 156), (120, 124, 134), (96, 66, 44), (24, 52, 110), (120, 20, 48), (180, 210, 80)]
DENIM = [(58, 84, 140), (44, 66, 112), (78, 104, 156), (30, 40, 70), (96, 120, 168)]
PANTS = [(34, 34, 40), (84, 84, 92), (112, 84, 54), (62, 92, 62), (154, 154, 164), (126, 44, 54), (46, 46, 70)]
SHOES = [(30, 30, 32), (240, 240, 240), (170, 44, 44), (60, 64, 120), (200, 170, 80)]
EYES = [(60, 96, 206), (60, 144, 84), (96, 62, 40), (36, 30, 28), (112, 116, 126), (60, 120, 130)]
NEON = [(60, 255, 120), (255, 70, 190), (255, 150, 30), (50, 200, 255), (250, 240, 60)]

PRINTS = {
    "star": ["..#..", ".###.", "#####", ".###.", "#.#.#"],
    "heart": [".#.#.", "#####", "#####", ".###.", "..#.."],
    "bolt": ["..##.", ".##..", "####.", "..##.", ".##.."],
    "smile": [".###.", "#.#.#", "#####", "#.#.#", ".###."],
    "note": ["..###", "..#.#", "..#..", "##...", "##..."],
    "ring": [".###.", "#...#", "#.#.#", "#...#", ".###."],
}
DIGITS = {
    "0": ["###", "#.#", "#.#", "#.#", "###"], "1": [".#.", "##.", ".#.", ".#.", "###"], "2": ["###", "..#", "###", "#..", "###"],
    "3": ["###", "..#", "###", "..#", "###"], "4": ["#.#", "#.#", "###", "..#", "..#"], "5": ["###", "#..", "###", "..#", "###"],
    "6": ["###", "#..", "###", "#.#", "###"], "7": ["###", "..#", ".#.", ".#.", ".#."], "8": ["###", "#.#", "###", "#.#", "###"],
    "9": ["###", "#.#", "###", "..#", "###"],
}

FACE_SHADE = {"top": 1.10, "front": 1.00, "right": 0.86, "left": 0.92, "back": 0.88, "bottom": 0.70}


def clamp(v):
    return max(0, min(255, int(v)))


def shade(c, f):
    return (clamp(c[0] * f), clamp(c[1] * f), clamp(c[2] * f))


def mix(a, b, t):
    return (clamp(a[0] + (b[0] - a[0]) * t), clamp(a[1] + (b[1] - a[1]) * t), clamp(a[2] + (b[2] - a[2]) * t))


def lum(c):
    return 0.299 * c[0] + 0.587 * c[1] + 0.114 * c[2]


class Canvas:
    def __init__(self, rng):
        self.img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
        self.px = self.img.load()
        self.rng = rng

    def put(self, x, y, c, a=255):
        if 0 <= x < 64 and 0 <= y < 64:
            self.px[x, y] = (c[0], c[1], c[2], a)

    def get(self, x, y):
        return self.px[x, y]

    def rect(self, x, y, w, h, c, noise=0.0):
        for j in range(h):
            for i in range(w):
                f = 1.0 + (self.rng.random() - 0.5) * 2 * noise if noise else 1.0
                self.put(x + i, y + j, shade(c, f))

    def vgrad(self, x, y, w, h, top, bottom, noise=0.0):
        for j in range(h):
            t = j / max(1, h - 1)
            base = mix(top, bottom, t)
            for i in range(w):
                f = 1.0 + (self.rng.random() - 0.5) * 2 * noise if noise else 1.0
                self.put(x + i, y + j, shade(base, f))

    def tint(self, x, y, c, t):
        r, g, b, a = self.get(x, y)
        if a:
            m = mix((r, g, b), c, t)
            self.put(x, y, m, a)


def faces(x0, y0, w, h, d):
    return {
        "top": (x0 + d, y0, w, d),
        "bottom": (x0 + d + w, y0, w, d),
        "right": (x0, y0 + d, d, h),
        "front": (x0 + d, y0 + d, w, h),
        "left": (x0 + d + w, y0 + d, d, h),
        "back": (x0 + d + w + d, y0 + d, w, h),
    }


def paint_box(cv, x0, y0, w, h, d, color, noise=0.025):
    for name, (x, y, fw, fh) in faces(x0, y0, w, h, d).items():
        cv.rect(x, y, fw, fh, shade(color, FACE_SHADE[name]), noise)


def bitmap(cv, bm, x, y, color):
    for j, row in enumerate(bm):
        for i, ch in enumerate(row):
            if ch == "#":
                cv.put(x + i, y + j, color)


class Spec:
    pass


def make_spec(rng, slim):
    s = Spec()
    s.slim = slim
    s.aw = 3 if slim else 4
    s.skin = rng.choice(SKIN_TONES)
    s.hair = rng.choice(NATURAL_HAIR if rng.random() < 0.72 else HAIR_COLORS)
    s.eye = rng.choice(EYES)
    s.hair_style = rng.choice(["short", "short", "side", "long", "long", "bob", "afro", "buzz", "mohawk", "bald", "ponytail", "spiky"])
    s.top = rng.choice(["tee", "tee", "tee", "print", "print", "long", "hoodie", "jersey", "tank", "jacket", "jacket"])
    s.top_color = rng.choice(CLOTH)
    s.accent = rng.choice([c for c in CLOTH if c != s.top_color])
    s.inner = rng.choice([c for c in CLOTH if c != s.top_color])
    s.bottom = rng.choice(["jeans", "jeans", "jeans", "shorts", "joggers", "skirt", "cargo"])
    s.jeans = rng.choice(DENIM)
    s.pants = rng.choice(PANTS)
    s.shoe = rng.choice(SHOES)
    s.shoe_accent = rng.choice(CLOTH)
    s.hat = rng.choice(["none"] * 5 + ["cap", "cap", "beanie", "bucket", "headband", "bandana", "headphones", "flowers"])
    if s.hair_style in ("afro", "mohawk", "spiky", "bald") and s.hat in ("beanie", "bucket", "cap"):
        s.hat = "none"
    s.hat_color = rng.choice(CLOTH)
    s.glasses = rng.choice(["none"] * 5 + ["sun", "round", "square"])
    s.beard = rng.choice(["none"] * 6 + ["stubble", "mustache", "beard"])
    s.freckles = rng.random() < 0.16
    s.blush = rng.random() < 0.5
    s.facepaint = rng.random() < 0.12
    s.wristbands = rng.random() < 0.34
    s.wrist_color = rng.choice(NEON)
    s.watch = rng.random() < 0.16
    s.lanyard = rng.random() < 0.2
    s.scarf = rng.random() < 0.1
    s.straps = rng.random() < 0.13
    s.necklace = rng.random() < 0.14
    s.earring = rng.random() < 0.18
    s.tattoo = rng.random() < 0.12
    s.belt = rng.random() < 0.45
    s.socks = rng.random() < 0.3
    s.print = rng.choice(list(PRINTS))
    s.number = str(rng.randint(0, 99))
    if s.glasses != "none" and s.hat == "headphones":
        s.glasses = "none"
    if s.top == "jacket" and s.lanyard:
        s.lanyard = False
    return s


def arms(s):
    return [(40, 16, "r"), (32, 48, "l")]


def build(seed, slim):
    rng = random.Random(seed * 100003 + 17)
    s = make_spec(rng, slim)
    cv = Canvas(rng)
    aw = s.aw
    skin = s.skin
    skin_dark = shade(skin, 0.86)

    # ---------------------------------------------------------------- BASE: pele em todas as partes
    paint_box(cv, 0, 0, 8, 8, 8, skin)                       # cabeca
    paint_box(cv, 16, 16, 8, 12, 4, skin)                    # tronco
    paint_box(cv, 0, 16, 4, 12, 4, skin)                     # perna direita
    paint_box(cv, 16, 48, 4, 12, 4, skin)                    # perna esquerda
    paint_box(cv, 40, 16, aw, 12, 4, skin)                   # braco direito
    paint_box(cv, 32, 48, aw, 12, 4, skin)                   # braco esquerdo

    # ---------------------------------------------------------------- ROUPA DE CIMA
    long_sleeve = s.top in ("long", "hoodie", "jacket")
    sleeve_rows = 12 if long_sleeve else (3 if s.top != "tank" else 0)
    body_cloth = s.inner if s.top == "jacket" else s.top_color
    if s.top == "tank":
        body_cloth = s.top_color

    torso = faces(16, 16, 8, 12, 4)
    for name, (x, y, fw, fh) in torso.items():
        f = FACE_SHADE[name]
        if name == "bottom":
            continue
        cv.vgrad(x, y, fw, fh, shade(body_cloth, f * 1.04), shade(body_cloth, f * 0.94), 0.03)
    # pregas de tecido
    for _ in range(7):
        x, y, fw, fh = torso["front"]
        cv.tint(x + rng.randrange(fw), y + 2 + rng.randrange(fh - 3), (0, 0, 0), 0.12)
    # gola / pescoco
    fx, fy, fw, fh = torso["front"]
    if s.top in ("tee", "print", "tank", "jersey", "long"):
        for i, wd in enumerate((4, 2)):
            cv.rect(fx + (8 - wd) // 2, fy + i, wd, 1, shade(skin, 0.95 - i * 0.04))
        cv.rect(fx + 1, fy, 2, 1, shade(body_cloth, 1.1)) if s.top != "jersey" else None
        if s.top == "jersey":
            cv.rect(fx + 2, fy, 4, 1, s.accent)
            cv.rect(fx + 3, fy + 1, 2, 1, s.accent)
    bx, by, bw, bh = torso["back"]
    cv.rect(bx + 2, by, 4, 1, shade(skin, 0.9))
    if s.top == "hoodie":
        cv.rect(fx + 1, fy, 6, 1, shade(body_cloth, 1.15))
        cv.rect(fx + 2, fy + 1, 4, 1, shade(skin, 0.92))
        cv.put(fx + 3, fy + 2, (235, 235, 235)); cv.put(fx + 4, fy + 2, (235, 235, 235))
        cv.put(fx + 3, fy + 3, (235, 235, 235)); cv.put(fx + 4, fy + 3, (235, 235, 235))
        cv.rect(fx + 1, fy + 8, 6, 3, shade(body_cloth, 0.84), 0.02)           # bolso canguru
        cv.rect(fx + 1, fy + 8, 6, 1, shade(body_cloth, 0.7))
        cv.rect(bx + 1, by, 6, 3, shade(body_cloth, 1.12))                      # capuz atras
        cv.rect(bx + 1, by + 3, 6, 1, shade(body_cloth, 0.8))
    if s.top == "print":
        px_, py_ = fx + 1 + (6 - 5) // 2, fy + 3
        bitmap(cv, PRINTS[s.print], px_, py_, s.accent if lum(s.accent) > 40 else (250, 250, 250))
    if s.top == "jersey":
        # listras laterais + numero atras + escudo na frente
        for name in ("right", "left"):
            x, y, fw, fh = torso[name]
            cv.rect(x + fw // 2 - 0, y, 1, fh, s.accent)
        digits = s.number[-2:]
        nx = bx + (8 - (len(digits) * 4 - 1)) // 2
        for k, ch in enumerate(digits):
            bitmap(cv, DIGITS[ch], nx + k * 4, by + 3, s.accent)
        bitmap(cv, ["##", "##"], fx + 5, fy + 3, s.accent)
        cv.rect(bx, by + 1, 8, 1, shade(s.accent, 0.9))
    if s.top == "long":
        cv.rect(fx, fy + 6, 8, 1, shade(body_cloth, 0.85)) if rng.random() < 0.5 else None
        if rng.random() < 0.5:
            for yy in range(2, 12, 3):
                cv.rect(fx, fy + yy, 8, 1, shade(body_cloth, 0.82))
    # cinto
    if s.belt and s.bottom in ("jeans", "cargo", "joggers") and s.top in ("tee", "print", "long", "jersey", "tank"):
        for name in ("front", "back", "right", "left"):
            x, y, fw, fh = torso[name]
            cv.rect(x, y + fh - 1, fw, 1, (40, 30, 26))
        cv.put(fx + 3, fy + 11, (220, 190, 90)); cv.put(fx + 4, fy + 11, (220, 190, 90))
    elif s.top in ("tee", "print", "tank", "jersey", "long"):
        for name in ("front", "back", "right", "left"):
            x, y, fw, fh = torso[name]
            cv.rect(x, y + fh - 1, fw, 1, shade(body_cloth, 0.78))

    # bracos (manga)
    for (ax, ay, side) in arms(s):
        fc = faces(ax, ay, aw, 12, 4)
        for name, (x, y, fw, fh) in fc.items():
            f = FACE_SHADE[name]
            if name == "bottom":
                cv.rect(x, y, fw, fh, shade(skin, f))
                continue
            if sleeve_rows >= 12:
                cloth_h = 10 if name not in ("top",) else fh
            else:
                cloth_h = sleeve_rows
            if name == "top":
                if s.top == "tank":
                    cv.rect(x, y, fw, fh, shade(skin, f))
                else:
                    cv.rect(x, y, fw, fh, shade(body_cloth, f), 0.025)
                continue
            for j in range(fh):
                if j < cloth_h:
                    t = j / max(1, cloth_h)
                    cv.rect(x, y + j, fw, 1, shade(body_cloth, f * (1.03 - 0.1 * t)), 0.03)
                else:
                    shadeskin = f * (0.97 if j < fh - 2 else 1.0)
                    cv.rect(x, y + j, fw, 1, shade(skin, shadeskin), 0.02)
            if cloth_h and cloth_h < fh:
                cv.rect(x, y + cloth_h - 1, fw, 1, shade(body_cloth, f * 0.8))   # barra da manga
            if s.top == "jersey" and cloth_h:
                cv.rect(x, y + max(0, cloth_h - 2), fw, 1, s.accent)
            if s.top == "tank":
                cv.rect(x, y, fw, 2, shade(body_cloth, f)) if name in ("front", "back") and aw == 4 and False else None
            if long_sleeve and s.top == "hoodie":
                cv.rect(x, y + 9, fw, 1, shade(body_cloth, f * 0.78))               # punho
        # tatuagem / pulseira / relogio
        front = fc["front"]
        if s.tattoo and (sleeve_rows < 12) and side == "r":
            for k in range(5):
                cv.tint(front[0] + rng.randrange(aw), front[1] + 5 + k, (30, 30, 50), 0.55)
        if s.wristbands:
            for name in ("front", "back", "right", "left"):
                x, y, fw, fh = fc[name]
                cv.rect(x, y + 9, fw, 1, s.wrist_color)
        elif s.watch and side == "l":
            for name in ("front", "back", "right", "left"):
                x, y, fw, fh = fc[name]
                cv.rect(x, y + 9, fw, 1, (60, 60, 66))
            cv.put(fc["front"][0] + 1, fc["front"][1] + 9, (210, 210, 220))
        # cotovelo
        if sleeve_rows < 12:
            for name in ("front", "back"):
                x, y, fw, fh = fc[name]
                cv.rect(x, y + 6, fw, 1, shade(skin, FACE_SHADE[name] * 0.93))

    # ---------------------------------------------------------------- PERNAS
    legs = [(0, 16), (16, 48)]
    pants_rows = {"jeans": 12, "cargo": 12, "joggers": 12, "shorts": 5, "skirt": 0}[s.bottom]
    pc = s.jeans if s.bottom == "jeans" else s.pants
    for (lx, ly) in legs:
        fc = faces(lx, ly, 4, 12, 4)
        for name, (x, y, fw, fh) in fc.items():
            f = FACE_SHADE[name]
            if name == "bottom":
                cv.rect(x, y, fw, fh, shade(s.shoe, f))
                continue
            if name == "top":
                cv.rect(x, y, fw, fh, shade(pc if pants_rows else skin, f))
                continue
            for j in range(fh):
                if j < pants_rows:
                    t = j / 12.0
                    base = pc
                    if s.bottom == "jeans":
                        base = mix(pc, shade(pc, 1.28), (1 - abs(t - 0.35) * 2) * 0.35 if t < 0.7 else 0)
                    cv.rect(x, y + j, fw, 1, shade(base, f * (1.0 - 0.06 * t)), 0.035)
                else:
                    cv.rect(x, y + j, fw, 1, shade(skin, f), 0.02)
            if pants_rows and pants_rows < 12:
                cv.rect(x, y + pants_rows - 1, fw, 1, shade(pc, f * 0.8))
        # costura / bolso / listra
        fxl, fyl, fwl, fhl = fc["front"]
        if s.bottom == "jeans":
            cv.rect(fxl, fyl, 1, 8, shade(pc, 1.3)); cv.rect(fxl + fwl - 1, fyl, 1, 8, shade(pc, 1.3))
            cv.put(fxl + 1, fyl + 1, shade(pc, 0.75)); cv.put(fxl + 2, fyl + 1, shade(pc, 0.75))
        if s.bottom == "joggers":
            for name in ("right", "left"):
                x, y, fw, fh = fc[name]
                cv.rect(x + fw // 2, y, 1, 10, (240, 240, 240))
            cv.rect(fxl, fyl + 10 - 1, fwl, 1, shade(pc, 0.7))
        if s.bottom == "cargo":
            cv.rect(fxl, fyl + 4, fwl, 3, shade(pc, 0.86)); cv.rect(fxl, fyl + 4, fwl, 1, shade(pc, 0.7))
        # meia + tenis
        if s.socks and pants_rows >= 5:
            for name in ("front", "back", "right", "left"):
                x, y, fw, fh = fc[name]
                cv.rect(x, y + 9, fw, 1, (240, 240, 240))
        for name in ("front", "back", "right", "left"):
            x, y, fw, fh = fc[name]
            f = FACE_SHADE[name]
            cv.rect(x, y + 10, fw, 2, shade(s.shoe, f), 0.03)
            cv.rect(x, y + 11, fw, 1, shade((240, 240, 240) if lum(s.shoe) < 200 else (200, 200, 204), f))
        cv.rect(fxl, fyl + 10, fwl, 1, shade(s.shoe_accent, 1.0)) if rng.random() < 0.5 else None
        cv.put(fxl + 1, fyl + 10, (250, 250, 250)); cv.put(fxl + 2, fyl + 10, (250, 250, 250))

    # ---------------------------------------------------------------- ROSTO
    hx, hy, hw, hh = faces(0, 0, 8, 8, 8)["front"]    # (8,8)
    skin_f = skin
    # sobrancelhas, olhos
    brow = shade(s.hair, 0.85) if lum(s.hair) < 200 else shade(s.hair, 0.6)
    if s.hair_style == "bald" and rng.random() < 0.5:
        brow = shade(skin, 0.7)
    cv.rect(hx + 1, hy + 3, 2, 1, brow); cv.rect(hx + 5, hy + 3, 2, 1, brow)
    cv.put(hx + 1, hy + 4, (252, 252, 252)); cv.put(hx + 2, hy + 4, s.eye)
    cv.put(hx + 5, hy + 4, s.eye); cv.put(hx + 6, hy + 4, (252, 252, 252))
    cv.put(hx + 2, hy + 4, shade(s.eye, 0.55)); cv.put(hx + 5, hy + 4, shade(s.eye, 0.55))
    cv.tint(hx + 1, hy + 5, (0, 0, 0), 0.10); cv.tint(hx + 6, hy + 5, (0, 0, 0), 0.10)   # sombra sob os olhos
    # nariz
    cv.put(hx + 3, hy + 5, shade(skin, 0.88)); cv.put(hx + 4, hy + 5, shade(skin, 0.80))
    # boca
    lips = mix(skin, (186, 70, 84), 0.55)
    smile = rng.random() < 0.7
    cv.rect(hx + 3, hy + 6, 2, 1, lips)
    if smile:
        cv.put(hx + 2, hy + 5 + 0, shade(skin, 0.94)) if False else None
        cv.put(hx + 2, hy + 6, mix(skin, (170, 60, 70), 0.3)); cv.put(hx + 5, hy + 6, mix(skin, (170, 60, 70), 0.3))
    if s.blush:
        cv.tint(hx + 1, hy + 5, (255, 120, 130), 0.28); cv.tint(hx + 6, hy + 5, (255, 120, 130), 0.28)
    if s.freckles:
        for _ in range(6):
            cv.tint(hx + 1 + rng.randrange(6), hy + 4 + rng.randrange(2), (120, 70, 40), 0.45)
    if s.facepaint:
        c = rng.choice(NEON + CLOTH)
        cv.put(hx + 0, hy + 5, c); cv.put(hx + 1, hy + 5, c); cv.put(hx + 0, hy + 6, c)
        cv.put(hx + 7, hy + 5, c); cv.put(hx + 6, hy + 5, c); cv.put(hx + 7, hy + 6, c)
    # barba
    bc = shade(s.hair, 0.8)
    if s.beard in ("stubble", "beard"):
        a = 0.32 if s.beard == "stubble" else 0.95
        for j in range(5, 8):
            for i in range(8):
                if (j == 5 and i in (3, 4)) or (j == 6 and i in (3, 4)):
                    continue
                if rng.random() < (0.9 if s.beard == "beard" else 0.45):
                    cv.tint(hx + i, hy + j, bc, a)
        for name in ("right", "left"):
            x, y, fw, fh = faces(0, 0, 8, 8, 8)[name]
            xs = range(fw - 3, fw) if name == "right" else range(0, 3)
            for i in xs:
                for j in range(5, 8):
                    if rng.random() < 0.8:
                        cv.tint(x + i, y + j, bc, a)
    if s.beard == "mustache":
        for i in range(2, 6):
            cv.tint(hx + i, hy + 5, bc, 0.9)
    # orelhas nas laterais
    for name in ("right", "left"):
        x, y, fw, fh = faces(0, 0, 8, 8, 8)[name]
        ex = x + (3 if name == "right" else 4)
        cv.rect(ex, y + 3, 1, 2, shade(skin, FACE_SHADE[name] * 0.92))
        if s.earring:
            cv.put(ex, y + 5, (230, 200, 80))

    # ---------------------------------------------------------------- CABELO (base + overlay)
    H = faces(0, 0, 8, 8, 8)
    HO = faces(32, 0, 8, 8, 8)

    def hair_px(x, y, f=1.0):
        # textura de fios: variacao vertical + brilho
        streak = 1.0 + ((x * 7 + (y // 2) * 3) % 5 - 2) * 0.035
        cv.put(x, y, shade(s.hair, f * streak * (1.0 + (rng.random() - 0.5) * 0.06)))

    def hair_rect(x, y, w, h, f=1.0):
        for j in range(h):
            for i in range(w):
                hair_px(x + i, y + j, f)

    st = s.hair_style
    if st != "bald":
        top_depth = {"buzz": 1, "short": 2, "side": 2, "spiky": 2, "mohawk": 1, "long": 3, "bob": 3, "afro": 3, "ponytail": 2}[st]
        fx, fy, fw_, fh_ = H["front"]
        tx, ty, tw, th = H["top"]
        if st == "mohawk":
            hair_rect(tx + 3, ty, 2, 8, 1.1)
            hair_rect(fx + 3, fy, 2, 2)
            hair_rect(H["back"][0] + 3, H["back"][1], 2, 5)
        else:
            hair_rect(tx, ty, tw, th, 1.1)
            hair_rect(fx, fy, fw_, top_depth)
            if st == "side":
                hair_rect(fx, fy + top_depth, 3, 1)
            if st in ("long", "bob", "afro"):
                hair_rect(fx, fy + top_depth, 1, 2); hair_rect(fx + fw_ - 1, fy + top_depth, 1, 2)
            bkx, bky, bkw, bkh = H["back"]
            back_rows = {"buzz": 4, "short": 5, "side": 5, "spiky": 5, "long": 8, "bob": 6, "afro": 7, "ponytail": 5}[st]
            hair_rect(bkx, bky, bkw, back_rows, 0.92)
            for name in ("right", "left"):
                x, y, fw, fh = H[name]
                rows = top_depth + (0 if st in ("buzz",) else 1)
                hair_rect(x, y, fw, rows, 0.96)
                length = {"long": 8, "bob": 6, "afro": 6, "ponytail": 5, "short": 4, "side": 4, "spiky": 4, "buzz": 3}[st]
                if name == "right":
                    hair_rect(x, y, 4, length, 0.94)
                    if st in ("long", "bob", "afro"):
                        hair_rect(x + 5, y, 3, 3)
                else:
                    hair_rect(x + 4, y, 4, length, 0.94)
                    if st in ("long", "bob", "afro"):
                        hair_rect(x, y, 3, 3)
        # overlay de volume
        if st in ("afro", "long", "bob", "ponytail", "spiky", "short", "side") and s.hat in ("none", "headphones", "flowers", "headband"):
            ox, oy, ow, oh = HO["top"]
            if st in ("afro", "spiky"):
                hair_rect(ox, oy, ow, oh, 1.08)
            if st == "spiky":
                for i in range(0, 8, 2):
                    cv.put(ox + i, oy + 1, shade(s.hair, 1.3))
            if st in ("afro", "long", "bob"):
                for name in ("front", "right", "left", "back"):
                    x, y, fw, fh = HO[name]
                    rows = 2 if st != "afro" else 4
                    if name == "front":
                        hair_rect(x, y, fw, 1, 1.05)
                        if st == "afro":
                            hair_rect(x, y + 1, 1, 3); hair_rect(x + fw - 1, y + 1, 1, 3)
                    elif name == "back":
                        hair_rect(x, y, fw, {"afro": 7, "long": 7, "bob": 5}[st], 1.0)
                    else:
                        hair_rect(x, y, fw, rows + (2 if st == "afro" else 0), 1.0)
                        if st in ("long", "bob"):
                            if name == "right":
                                hair_rect(x, y, 3, 6)
                            else:
                                hair_rect(x + fw - 3, y, 3, 6)
            if st == "ponytail":
                bx, by, bw, bh = HO["back"]
                hair_rect(bx + 3, by + 1, 2, 7, 0.95)
                cv.rect(bx + 3, by + 1, 2, 1, s.accent)
        # brilho nos fios
        for _ in range(4):
            x, y, fw, fh = H["top"]
            cv.tint(x + rng.randrange(fw), y + rng.randrange(fh), (255, 255, 255), 0.22)

    # ---------------------------------------------------------------- OVERLAY: chapeus, oculos, acessorios
    hc = s.hat_color
    fxo, fyo, fwo, fho = HO["front"]
    if s.hat == "cap":
        for name in ("top",):
            x, y, fw, fh = HO[name]
            cv.rect(x, y, fw, fh, shade(hc, 1.05), 0.025)
        for name in ("front", "right", "left", "back"):
            x, y, fw, fh = HO[name]
            cv.rect(x, y, fw, 3, shade(hc, FACE_SHADE[name]), 0.025)
        cv.rect(fxo, fyo + 3, fwo, 1, shade(hc, 0.6))                       # aba
        cv.put(fxo + 3, fyo + 1, (250, 250, 250)); cv.put(fxo + 4, fyo + 1, (250, 250, 250))
        cv.rect(HO["back"][0] + 2, HO["back"][1] + 2, 4, 1, shade(hc, 0.75))
    elif s.hat == "beanie":
        x, y, fw, fh = HO["top"]
        cv.rect(x, y, fw, fh, shade(hc, 1.05), 0.025)
        for name in ("front", "right", "left", "back"):
            x, y, fw, fh = HO[name]
            cv.rect(x, y, fw, 4, shade(hc, FACE_SHADE[name]), 0.02)
            for i in range(0, fw, 2):
                cv.rect(x + i, y + 3, 1, 1, shade(hc, FACE_SHADE[name] * 0.75))
    elif s.hat == "bucket":
        x, y, fw, fh = HO["top"]
        cv.rect(x, y, fw, fh, shade(hc, 1.05), 0.025)
        for name in ("front", "right", "left", "back"):
            x, y, fw, fh = HO[name]
            cv.rect(x, y, fw, 3, shade(hc, FACE_SHADE[name]), 0.025)
            cv.rect(x, y + 3, fw, 1, shade(hc, FACE_SHADE[name] * 0.7))
    elif s.hat == "headband":
        for name in ("front", "right", "left", "back"):
            x, y, fw, fh = HO[name]
            cv.rect(x, y + 2, fw, 1, s.accent)
    elif s.hat == "bandana":
        x, y, fw, fh = HO["top"]
        cv.rect(x, y, fw, fh, shade(hc, 1.05), 0.03)
        for name in ("front", "right", "left", "back"):
            x, y, fw, fh = HO[name]
            cv.rect(x, y, fw, 2, shade(hc, FACE_SHADE[name]), 0.03)
            for i in range(0, fw, 2):
                cv.put(x + i, y, (250, 250, 250))
    elif s.hat == "headphones":
        x, y, fw, fh = HO["top"]
        cv.rect(x + 3, y, 2, fh, (40, 40, 46))
        cv.rect(x + 3, y, 2, 1, (90, 90, 100))
        for name in ("right", "left"):
            x, y, fw, fh = HO[name]
            cv.rect(x + 2, y + 2, 4, 5, (36, 36, 42))
            cv.rect(x + 3, y + 3, 2, 3, s.accent)
        for name in ("front", "back"):
            x, y, fw, fh = HO[name]
            cv.rect(x + 3, y, 2, 1, (40, 40, 46))
    elif s.hat == "flowers":
        for name in ("front", "right", "left", "back"):
            x, y, fw, fh = HO[name]
            for i in range(0, fw, 2):
                cv.put(x + i, y + 1, rng.choice([(255, 120, 170), (255, 220, 80), (250, 250, 250), (180, 120, 240)]))
                cv.put(x + i + 1, y + 1, (70, 160, 80))
    # oculos
    if s.glasses == "sun":
        cv.rect(fxo + 0, fyo + 4, 8, 1, (24, 24, 28))
        cv.rect(fxo + 1, fyo + 4, 3, 2, (24, 24, 30)); cv.rect(fxo + 4, fyo + 4, 3, 2, (24, 24, 30))
        cv.put(fxo + 1, fyo + 4, (90, 90, 120)); cv.put(fxo + 5, fyo + 4, (90, 90, 120))
        cv.rect(HO["right"][0] + 4, HO["right"][1] + 4, 4, 1, (24, 24, 28))
        cv.rect(HO["left"][0], HO["left"][1] + 4, 4, 1, (24, 24, 28))
    elif s.glasses in ("round", "square"):
        fc_ = (50, 50, 56) if rng.random() < 0.6 else (210, 170, 70)
        for ex in (1, 4):
            cv.rect(fxo + ex, fyo + 3, 3, 1, fc_); cv.rect(fxo + ex, fyo + 5, 3, 1, fc_)
            cv.put(fxo + ex, fyo + 4, fc_); cv.put(fxo + ex + 2, fyo + 4, fc_)
        cv.put(fxo + 3, fyo + 4, fc_)
        cv.put(HO["right"][0] + 7, HO["right"][1] + 4, fc_); cv.put(HO["left"][0], HO["left"][1] + 4, fc_)

    # jaqueta por cima (overlay do corpo e mangas)
    JO = faces(16, 32, 8, 12, 4)
    if s.top == "jacket":
        jc = s.top_color
        jdark = shade(jc, 0.8)
        for name, (x, y, fw, fh) in JO.items():
            f = FACE_SHADE[name]
            if name == "bottom":
                continue
            if name == "front":
                cv.vgrad(x, y, 3, fh, shade(jc, f * 1.04), shade(jc, f * 0.94), 0.03)
                cv.vgrad(x + 5, y, 3, fh, shade(jc, f * 1.04), shade(jc, f * 0.94), 0.03)
                cv.rect(x + 2, y, 1, fh, jdark); cv.rect(x + 5, y, 1, fh, jdark)    # lapelas
                cv.rect(x + 1, y, 1, 2, shade(jc, f * 1.2)); cv.rect(x + 6, y, 1, 2, shade(jc, f * 1.2))
            else:
                cv.vgrad(x, y, fw, fh, shade(jc, f * 1.04), shade(jc, f * 0.94), 0.03)
        cv.rect(JO["front"][0], JO["front"][1] + 11, 8, 1, jdark)
        cv.rect(JO["back"][0], JO["back"][1] + 11, 8, 1, jdark)
        for (ox, oy) in ((40, 32), (48, 48)):
            fc = faces(ox, oy, aw, 12, 4)
            for name, (x, y, fw, fh) in fc.items():
                f = FACE_SHADE[name]
                if name == "bottom":
                    continue
                if name == "top":
                    cv.rect(x, y, fw, fh, shade(jc, f), 0.03)
                    continue
                cv.vgrad(x, y, fw, 10, shade(jc, f * 1.03), shade(jc, f * 0.92), 0.03)
                cv.rect(x, y + 9, fw, 1, jdark)
    # cordao com credencial
    if s.lanyard:
        x, y, fw, fh = JO["front"]
        lc = rng.choice(NEON + [(220, 40, 40), (40, 40, 220)])
        for k in range(5):
            cv.put(x + 2 - (1 if k > 3 else 0) + (1 if k > 3 else 0), y + k, lc)
            cv.put(x + 5, y + k, lc)
        cv.rect(x + 2, y + 5, 4, 5, (245, 245, 245)); cv.rect(x + 2, y + 5, 4, 1, lc)
        cv.rect(x + 3, y + 7, 2, 1, (120, 120, 130))
        bx_, by_, bw_, bh_ = JO["back"]
        cv.rect(bx_ + 2, by_, 1, 1, lc); cv.rect(bx_ + 5, by_, 1, 1, lc)
        cv.rect(JO["right"][0] + 1, JO["right"][1] + 0, 1, 1, lc); cv.rect(JO["left"][0] + 2, JO["left"][1] + 0, 1, 1, lc)
    # cachecol
    if s.scarf:
        sc = rng.choice(CLOTH)
        for name in ("front", "right", "left", "back"):
            x, y, fw, fh = JO[name]
            cv.rect(x, y, fw, 2, shade(sc, FACE_SHADE[name]), 0.03)
            for i in range(0, fw, 2):
                cv.put(x + i, y, shade(sc, FACE_SHADE[name] * 0.7))
        cv.rect(JO["front"][0] + 5, JO["front"][1] + 2, 2, 4, shade(sc, 0.92))
    # alcas de mochila
    if s.straps:
        x, y, fw, fh = JO["front"]
        for k in range(10):
            cv.put(x + 1, y + k, (40, 38, 36)); cv.put(x + 6, y + k, (40, 38, 36))
        cv.put(x + 1, y + 5, (200, 200, 210)); cv.put(x + 6, y + 5, (200, 200, 210))
        cv.rect(JO["back"][0], JO["back"][1], 8, 12, (46, 44, 42), 0.04) if rng.random() < 0.0 else None
    # colar
    if s.necklace and not s.lanyard:
        x, y, fw, fh = JO["front"]
        cv.put(x + 2, y, (226, 196, 90)); cv.put(x + 5, y, (226, 196, 90)); cv.put(x + 3, y + 1, (226, 196, 90)); cv.put(x + 4, y + 1, (226, 196, 90))
        cv.put(x + 3, y + 2, (240, 90, 120)) if rng.random() < 0.4 else None
    # saia por cima das pernas
    if s.bottom == "skirt":
        sk = rng.choice(CLOTH) if rng.random() < 0.7 else s.pants
        for (ox, oy) in ((0, 32), (0, 48)):
            fc = faces(ox, oy, 4, 12, 4)
            for name, (x, y, fw, fh) in fc.items():
                if name in ("bottom", "top"):
                    if name == "top":
                        cv.rect(x, y, fw, fh, shade(sk, 1.05))
                    continue
                f = FACE_SHADE[name]
                cv.vgrad(x, y, fw, 5, shade(sk, f * 1.05), shade(sk, f * 0.9), 0.03)
                cv.rect(x, y + 4, fw, 1, shade(sk, f * 0.7))
        # cintura da saia no tronco (overlay do corpo)
        for name in ("front", "back", "right", "left"):
            x, y, fw, fh = JO[name]
            cv.rect(x, y + 11, fw, 1, shade(sk, FACE_SHADE[name]))
    return cv.img, s


def make_files():
    os.makedirs(OUT, exist_ok=True)
    os.makedirs(ITEM, exist_ok=True)
    for f in os.listdir(OUT):
        if f.startswith("skin_") and f.endswith(".png"):
            os.remove(os.path.join(OUT, f))
    sheet_items = []
    for i in range(N_WIDE + N_SLIM):
        slim = i >= N_WIDE
        img, spec = build(i, slim)
        name = f"skin_{i:02d}{'_slim' if slim else ''}.png"
        img.save(os.path.join(OUT, name))
        sheet_items.append((img, spec))
    return sheet_items


def _view(img, spec, face):
    """Composicao (base + overlay) de uma vista: face = 'front' ou 'back'."""
    aw = spec.aw
    fig = Image.new("RGBA", (16, 32), (0, 0, 0, 0))

    def comp(part, pos):
        x, y, w, h = part
        fig.alpha_composite(img.crop((x, y, x + w, y + h)), pos)

    F = lambda x0, y0, w, h, d: faces(x0, y0, w, h, d)[face]
    legs_r = (F(0, 16, 4, 12, 4), F(0, 32, 4, 12, 4))
    legs_l = (F(16, 48, 4, 12, 4), F(0, 48, 4, 12, 4))
    body = (F(16, 16, 8, 12, 4), F(16, 32, 8, 12, 4))
    arm_r = (F(40, 16, aw, 12, 4), F(40, 32, aw, 12, 4))
    arm_l = (F(32, 48, aw, 12, 4), F(48, 48, aw, 12, 4))
    head = (F(0, 0, 8, 8, 8), F(32, 0, 8, 8, 8))
    if face == "front":
        left_leg_pos, right_leg_pos = (8, 20), (4, 20)
        arm_r_pos, arm_l_pos = (4 - aw, 8), (12, 8)
    else:
        left_leg_pos, right_leg_pos = (4, 20), (8, 20)
        arm_r_pos, arm_l_pos = (12, 8), (4 - aw, 8)
    for part in legs_r:
        comp(part, right_leg_pos)
    for part in legs_l:
        comp(part, left_leg_pos)
    for part in body:
        comp(part, (4, 8))
    for part in arm_r:
        comp(part, arm_r_pos)
    for part in arm_l:
        comp(part, arm_l_pos)
    for part in head:
        comp(part, (4, 0))
    return fig


def front_figure(img, spec):
    return _view(img, spec, "front")


def back_figure(img, spec):
    return _view(img, spec, "back")


def preview(items, path, scale=6):
    cols = 12
    rows = (len(items) + cols - 1) // cols
    cell_w, cell_h = 20, 36
    sheet = Image.new("RGBA", (cols * cell_w, rows * cell_h * 2), (52, 54, 66, 255))
    for i, (img, spec) in enumerate(items):
        cx, cy = (i % cols) * cell_w + 2, (i // cols) * cell_h * 2 + 2
        sheet.alpha_composite(front_figure(img, spec), (cx, cy))
        sheet.alpha_composite(back_figure(img, spec), (cx, cy + cell_h - 2))
    sheet.resize((sheet.width * scale, sheet.height * scale), Image.NEAREST).save(path)


if __name__ == "__main__":
    items = make_files()
    img, spec = items[3]
    icon = Image.new("RGBA", (8, 8), (0, 0, 0, 0))
    icon.alpha_composite(img.crop((8, 8, 16, 16))); icon.alpha_composite(img.crop((40, 8, 48, 16)))
    icon.resize((16, 16), Image.NEAREST).save(os.path.join(ITEM, "crowd.png"))
    preview(items, os.path.join(HERE, "crowd_skins_preview.png"))
    print("ok", len(items))
