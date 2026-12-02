#!/usr/bin/env python3
"""Generate Alchemy 2.0's starter background textures into ../textures.

    python3 tools/make-textures.py

Needs numpy and Pillow. Every texture is procedural (no third-party images),
1920x1080, so they are free to ship under the project's GPL licence.
"""
import os
import numpy as np
from PIL import Image, ImageFilter

W, H = 1920, 1080
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "textures")
rng = np.random.default_rng(2026)


def upsample(a, w=W, h=H):
    return np.asarray(Image.fromarray(a.astype(np.float32), mode="F").resize((w, h), Image.BICUBIC))


def fbm(octaves=7, base=4, persistence=0.55):
    """Fractal value noise, 0..1"""
    out = np.zeros((H, W), np.float32)
    amp, total = 1.0, 0.0
    for o in range(octaves):
        cells = base * 2 ** o
        grid = rng.random((max(2, cells * H // W + 1), cells + 1)).astype(np.float32)
        out += amp * upsample(grid)
        total += amp
        amp *= persistence
    out /= total
    return (out - out.min()) / (out.max() - out.min() + 1e-9)


def ridged(octaves=6, base=3):
    n = fbm(octaves, base, 0.5)
    return 1 - np.abs(n * 2 - 1)


def fine(sigma=0.0):
    g = rng.random((H, W)).astype(np.float32)
    if sigma:
        g = np.asarray(Image.fromarray((g * 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(sigma))) / 255.0
    return g


def fibres(count, length, alpha, color):
    """Thin random strokes, like paper fibres"""
    from PIL import ImageDraw
    im = Image.new("L", (W, H), 0)
    d = ImageDraw.Draw(im)
    for _ in range(count):
        x, y = rng.random() * W, rng.random() * H
        a = rng.random() * np.pi
        l = length * (0.4 + rng.random())
        d.line([(x, y), (x + np.cos(a) * l, y + np.sin(a) * l)], fill=int(255 * alpha * rng.random()), width=1)
    return np.asarray(im.filter(ImageFilter.GaussianBlur(0.6)), np.float32) / 255.0


def colorize(v, dark, light):
    v = np.clip(v, 0, 1)[..., None]
    return np.array(dark, np.float32) * (1 - v) + np.array(light, np.float32) * v


def save(name, rgb):
    os.makedirs(OUT, exist_ok=True)
    Image.fromarray(np.clip(rgb, 0, 255).astype(np.uint8)).save(os.path.join(OUT, name + ".jpg"), quality=88)
    print("wrote", name)


def vignette(strength):
    y, x = np.mgrid[0:H, 0:W].astype(np.float32)
    r = np.sqrt(((x - W / 2) / (W / 2)) ** 2 + ((y - H / 2) / (H / 2)) ** 2)
    return (1 - strength * np.clip(r - 0.3, 0, 1))[..., None]


# Dark stone: deep grey-blue with mottling, veins and grit
v = 0.55 * fbm(8, 3) + 0.25 * ridged(6, 4) ** 3 + 0.2 * fine(0.7)
save("dark-stone", colorize(v, (18, 19, 22), (78, 80, 86)) * vignette(0.35))

# Slate: layered, slightly streaky cool grey
streak = upsample(rng.random((90, 14)).astype(np.float32))
v = 0.6 * fbm(8, 4) + 0.14 * streak + 0.12 * ridged(6, 5) ** 4 + 0.14 * fine(0.6)
save("slate", colorize(v, (34, 40, 46), (92, 100, 108)) * vignette(0.25))

# Charcoal: near black, soft smudges and dust
v = 0.6 * fbm(6, 2, 0.6) ** 1.5 + 0.25 * fine(1.2) + 0.15 * fine(0)
save("charcoal", colorize(v, (8, 8, 9), (52, 51, 50)) * vignette(0.4))

# Paper: warm off-white with cloudy formation and fibres
v = 0.5 * fbm(7, 5) + 0.3 * fine(0.8) + 0.2 * fine(0)
rgb = colorize(v, (226, 219, 203), (247, 243, 233))
rgb -= fibres(9000, 22, 0.35, None)[..., None] * 28
save("paper", rgb)

# Kraft paper: brown with fibres
v = 0.5 * fbm(7, 5) + 0.3 * fine(0.9) + 0.2 * fine(0)
rgb = colorize(v, (150, 112, 74), (190, 152, 108))
rgb -= fibres(12000, 26, 0.5, None)[..., None] * 35
save("kraft-paper", rgb)

# Concrete: mid grey with pits
pits = (fine(1.5) > 0.62).astype(np.float32) * 0.35
v = 0.6 * fbm(7, 4) + 0.25 * fine(0.5) - pits
save("concrete", colorize(v, (88, 88, 86), (160, 159, 154)))

# Deep space: black with faint nebula, for neon line work
neb = np.clip(fbm(7, 2, 0.62) * 1.25 - 0.15, 0, 1) ** 2
stars = (fine(0) > 0.9993).astype(np.float32)
rgb = colorize(neb, (2, 2, 7), (70, 30, 105)) + stars[..., None] * 200
save("deep-space", rgb)
