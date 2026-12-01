"""Original petal artwork for Petal Clock: a vivid spiral bloom of broad rounded petals seen from above,
its heart low on the screen. Everything is computed here from shapes and gradients; no source images.

    python3 art/generate_petals.py 3 petals.png    # seed 3 is the artwork in the app
"""
import numpy as np, sys
from PIL import Image, ImageFilter

W, H = 920, 2048
SS = 1  # edges are anti-aliased analytically
yy, xx = np.mgrid[0:H, 0:W].astype(np.float32)

def hexc(s):
    s = s.lstrip('#'); return np.array([int(s[i:i+2], 16) / 255 for i in (0, 2, 4)], np.float32)

def sm(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1); return t * t * (3 - 2 * t)

seed = int(sys.argv[1]) if len(sys.argv) > 1 else 7
CX = float(sys.argv[3]) if len(sys.argv) > 3 else 0.62
CY = float(sys.argv[4]) if len(sys.argv) > 4 else 0.80
N = int(sys.argv[5]) if len(sys.argv) > 5 else 24
out = sys.argv[2] if len(sys.argv) > 2 else 'petals.png'
rng = np.random.default_rng(seed)

# background: deep navy, a faint glow around the bloom heart
cx, cy = CX * W, CY * H
rr = np.hypot(xx - cx, yy - cy) / H
img = np.zeros((H, W, 3), np.float32)
bg0, bg1 = hexc('#123099'), hexc('#071552')
img[:] = bg0 * (1 - sm(0.0, 1.1, rr))[..., None] + bg1 * sm(0.0, 1.1, rr)[..., None]

# palette, outer petals to inner: indigo -> cobalt -> periwinkle -> ice, with two teal accents
pal = [('#1430b8', '#3d6bff'), ('#1838d0', '#4f86ff'), ('#0a50b8', '#19b6ff'), ('#2236d8', '#5f86ff'),
       ('#1c48e8', '#5aa0ff'), ('#057a9c', '#10e0e0'), ('#2340f0', '#74a8ff'), ('#2a48f0', '#7fa6ff'),
       ('#0b62d8', '#38c8ff'), ('#2a58ff', '#a6c8ff'), ('#3060ff', '#bcd8ff'), ('#2f6cff', '#cfe8ff')]

GOLD = np.deg2rad(137.508)
light = np.array([-0.55, -0.83], np.float32)  # light from the upper left
start = np.deg2rad(rng.uniform(0, 360))
for i in range(N):
    f = i / (N - 1)                       # 0 = outermost (drawn first), 1 = innermost
    L = H * (0.98 - 0.80 * f ** 0.9)     # petal length in px
    Wn = 0.36 - 0.04 * f                  # half-width relative to length (broad, rounded)
    ang = start + i * GOLD
    d = np.array([np.cos(ang), np.sin(ang)], np.float32)
    p = np.array([-d[1], d[0]], np.float32)
    bend = rng.uniform(-0.18, 0.18)       # petals curl slightly to one side
    dx, dy = xx - cx, yy - cy
    u = (dx * d[0] + dy * d[1]) / L
    v = (dx * p[0] + dy * p[1]) / L
    v = v - bend * u * u                  # curved axis
    uc = np.clip(u, 0, 1)
    w = Wn * np.sqrt(uc) * np.power(np.clip(1 - uc, 0, 1), 0.42) * (1 + 0.25 * uc)
    sd = (np.abs(v) - w) * L              # rough signed distance to the edge, px
    sd = np.maximum(sd, -u * L)           # nothing behind the heart
    a = np.clip(0.5 - sd / 1.6, 0, 1) * (u < 1.0)
    if a.max() <= 0: continue

    # shadow cast on what is underneath, toward the lower right
    sh = Image.fromarray((a * 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(26))
    sh = np.asarray(sh, np.float32) / 255
    sh = np.roll(np.roll(sh, 16, 0), 10, 1)
    img *= (1 - 0.42 * sh * (1 - a))[..., None]

    c0, c1 = pal[i % len(pal)]
    c0, c1 = hexc(c0), hexc(c1)
    t = sm(0.0, 1.0, uc) ** 0.75
    col = c0 * (1 - t)[..., None] + c1 * t[..., None]
    # cupped petal: one side catches the light
    side = np.clip(v / np.maximum(w, 1e-3), -1, 1)
    facing = float(np.dot(p, light))
    shade = 1 + 0.20 * side * facing - 0.10 * side * side
    # soft crease along the middle and a darker heart
    shade *= 1 - 0.10 * np.exp(-(side / 0.18) ** 2) * sm(0.05, 0.5, uc)
    shade *= 0.70 + 0.30 * sm(0.0, 0.35, uc)
    col = col * shade[..., None]
    # thin rim light on the edge
    rim = np.exp(-np.maximum(-sd, 0) / 5.0) * (0.10 + 0.12 * max(facing, 0)) * sm(0.2, 0.7, uc)
    col = col + rim[..., None] * hexc('#dfe9ff')
    a = a * (0.80 + 0.20 * f)
    img = img * (1 - a)[..., None] + col * a[..., None]

# heart of the bloom: a soft cool glow
g = np.exp(-(np.hypot(xx - cx, yy - cy) / 90.0) ** 2)
img = img + g[..., None] * hexc('#6fd6ff') * 0.45
# gentle vignette and grain so the gradients do not band
vy = sm(0.0, 0.35, yy / H)
img *= (0.88 + 0.12 * vy)[..., None]
# a little extra colour
lum = (img * np.array([0.2126, 0.7152, 0.0722], np.float32)).sum(-1, keepdims=True)
img = lum + (img - lum) * 1.25
img += rng.normal(0, 0.6 / 255, img.shape).astype(np.float32)
img = np.clip(img, 0, 1)
Image.fromarray((img * 255 + 0.5).astype(np.uint8)).save(out)
print('saved', out)
