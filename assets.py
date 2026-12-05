"""Grafikák a segédapphoz és az óralaphoz (PNG-k, 4× felbontásban rajzolva)."""
import math, os
from PIL import Image, ImageDraw, ImageFilter

ROOT = os.path.dirname(os.path.abspath(__file__))
APP_DRAW = os.path.join(ROOT, "app", "src", "main", "res", "drawable")
FACE_DRAW = os.path.join(ROOT, "face", "res", "drawable")
for d in (APP_DRAW, FACE_DRAW):
    os.makedirs(d, exist_ok=True)

Q = 4                                  # túlmintavételezés
CORAL = (226, 120, 86)
SPRITE = [
    "...############...",
    "...##.######.##...",
    ".################.",
    "...############...",
    "....#.#....#.#....",
]
BOX_W, BOX_H = 90, 56                  # a figura-kép logikai mérete az óralapon
PX = 2.6                               # egy terminál-pixel szélessége (magassága 2×)

def sprite(d, cx, cy, px, col, sleep=False):
    ph = px * 2
    w, h = len(SPRITE[0]), len(SPRITE)
    x0, y0 = cx - w * px / 2, cy - h * ph / 2
    def cell(i, j, c, top=0.0, bot=1.0):
        d.rectangle([(x0 + i * px) * Q, (y0 + (j + top) * ph) * Q,
                     (x0 + (i + 1) * px) * Q - 1, (y0 + (j + bot) * ph) * Q - 1], fill=c)
    for j, row in enumerate(SPRITE):
        for i, ch in enumerate(row):
            if ch == "#" or (sleep and j == 1 and i in (5, 12)):
                cell(i, j, col)
    if sleep:
        for i0 in (4, 11):
            for k in range(3):
                cell(i0 + k, 1, (34, 20, 16), 0.55, 0.8)
    return x0 + w * px, y0 + h * ph       # jobb alsó sarok

def canvas(w, h):
    return Image.new("RGBA", (w * Q, h * Q), (0, 0, 0, 0))

def save(im, path, w, h):
    im.resize((w * 2, h * 2), Image.LANCZOS).save(path)   # 2× felbontás az órára

def glow_layer(im, radius):
    g = im.filter(ImageFilter.GaussianBlur(radius * Q))
    return Image.alpha_composite(g, im)

# --- figura: ébren / alszik / felugrik --------------------------------------
def critter_awake():
    im = canvas(BOX_W, BOX_H); d = ImageDraw.Draw(im)
    sprite(d, BOX_W / 2, BOX_H / 2 + 4, PX, CORAL + (255,))
    return glow_layer(im, 3)

def critter_sleep():
    im = canvas(BOX_W, BOX_H); d = ImageDraw.Draw(im)
    col = (150, 82, 60, 255)
    right, _ = sprite(d, BOX_W / 2 - 6, BOX_H / 2 + 4, PX, col, sleep=True)
    Z = ["####", "..#.", ".#..", "####"]
    zc = (196, 120, 92, 255)
    for zx, zy, zs in ((right + 4, BOX_H / 2 - 8, 2.4), (right + 16, BOX_H / 2 - 16, 1.8)):
        for b, row in enumerate(Z):
            for a, ch in enumerate(row):
                if ch == "#":
                    d.rectangle([(zx + a * zs) * Q, (zy + b * zs) * Q, (zx + (a + 1) * zs) * Q - 1,
                                 (zy + (b + 1) * zs) * Q - 1], fill=zc)
    return im

def critter_jump():
    im = canvas(BOX_W, BOX_H); d = ImageDraw.Draw(im)
    col = (255, 170, 120, 255)
    cx, cy = BOX_W / 2, BOX_H / 2 - 6                       # 10 px-szel feljebb, mint ébren
    sprite(d, cx, cy, PX, col)
    bottom = cy + 5 * PX
    for dx in (-9, 0, 9):
        d.line([((cx + dx) * Q, (bottom + 5) * Q), ((cx + dx) * Q, (bottom + 11) * Q)],
               fill=(140, 94, 66, 255), width=int(1.4 * Q))
    for sx, sy in ((-32, -4), (32, -8), (-26, -14), (28, 6)):
        x, y = cx + sx, cy + sy
        d.rectangle([(x - 1) * Q, (y - 3) * Q, (x + 1) * Q, (y + 3) * Q], fill=(255, 220, 180, 255))
        d.rectangle([(x - 3) * Q, (y - 1) * Q, (x + 3) * Q, (y + 1) * Q], fill=(255, 220, 180, 255))
    return glow_layer(im, 4)

# --- egyéb óralap-elemek -----------------------------------------------------
def background():
    S = 450
    g = Image.radial_gradient("L").resize((S * 2, S * 2))      # 0 középen → 255 a sarkokban
    inner = Image.new("RGB", g.size, (24, 18, 15))
    outer = Image.new("RGB", g.size, (4, 4, 4))
    return Image.composite(outer, inner, g)

def tip_glow():
    im = canvas(40, 40); d = ImageDraw.Draw(im)
    d.ellipse([16 * Q, 16 * Q, 24 * Q, 24 * Q], fill=(255, 236, 214, 255))
    g = im.filter(ImageFilter.GaussianBlur(6 * Q))
    g = Image.eval(g, lambda v: min(255, v * 2))
    return Image.alpha_composite(g, im)

def ic_reset():
    im = canvas(16, 16); d = ImageDraw.Draw(im); r = 5.2; c = 8
    d.arc([(c - r) * Q, (c - r) * Q, (c + r) * Q, (c + r) * Q], -50, 250, fill=(255, 255, 255, 255), width=int(1.6 * Q))
    a = math.radians(40 - 90); ax, ay = c + r * math.cos(a), c + r * math.sin(a)
    d.polygon([((ax - 3) * Q, (ay - 2.4) * Q), ((ax + 2.6) * Q, (ay - 2.6) * Q), (ax * Q, (ay + 2.4) * Q)],
              fill=(255, 255, 255, 255))
    return im

def ic_bat():
    im = canvas(20, 12); d = ImageDraw.Draw(im)
    d.rounded_rectangle([1 * Q, 2 * Q, 16 * Q, 10 * Q], 2 * Q, outline=(255, 255, 255, 255), width=int(1.3 * Q))
    d.rectangle([17 * Q, 4.5 * Q, 18.5 * Q, 7.5 * Q], fill=(255, 255, 255, 255))
    d.rectangle([3.2 * Q, 4.2 * Q, 11 * Q, 7.8 * Q], fill=(255, 255, 255, 255))
    return im

def ic_steps():
    im = canvas(14, 14); d = ImageDraw.Draw(im)
    for dx, dy in ((4, 8), (10, 5)):
        d.ellipse([(dx - 2.6) * Q, (dy - 4.6) * Q, (dx + 2.6) * Q, (dy + 3) * Q], fill=(255, 255, 255, 255))
    return im

def app_icon():
    im = canvas(48, 48); d = ImageDraw.Draw(im)
    d.ellipse([0, 0, 48 * Q - 1, 48 * Q - 1], fill=(24, 18, 15, 255))
    sprite(d, 24, 25, 2.0, CORAL + (255,))
    return im

def main():
    save(critter_awake(), os.path.join(FACE_DRAW, "critter_awake.png"), BOX_W, BOX_H)
    save(critter_sleep(), os.path.join(FACE_DRAW, "critter_sleep.png"), BOX_W, BOX_H)
    save(critter_jump(), os.path.join(FACE_DRAW, "critter_jump.png"), BOX_W, BOX_H)
    background().save(os.path.join(FACE_DRAW, "bg.png"))
    save(tip_glow(), os.path.join(FACE_DRAW, "tip_glow.png"), 40, 40)
    save(ic_reset(), os.path.join(FACE_DRAW, "ic_reset.png"), 16, 16)
    save(ic_bat(), os.path.join(FACE_DRAW, "ic_bat.png"), 20, 12)
    save(ic_steps(), os.path.join(FACE_DRAW, "ic_steps.png"), 14, 14)
    app_icon().resize((96, 96), Image.LANCZOS).save(os.path.join(APP_DRAW, "ic_critter.png"))
    print("ok")

if __name__ == "__main__":
    main()
