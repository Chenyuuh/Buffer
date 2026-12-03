"""Render the NEW PaintBackdrop pipeline as written in the Swift file and measure it.

Mirrors PaintBackdrop.swift exactly:
  base LinearGradient(top->bottom)
  for each wash: Ellipse(RadialGradient 3 stops a/0.42a/0, endRadius=d) in a 2d x 2d frame,
                 scaleEffect(y:1.2), rotationEffect(angle), offset(cx*W-W/2, cy*H-H/2)
  1-2 white diagonal bands (0 -> a -> 0 across 1.6W wide rect, blurred 30)
  vignette: radial black, endRadius 0.62*max(W,H)
Stars omitted (1.2pt dots; <0.01% of pixels).
Blur omitted: mean-preserving for the metrics (only smooths edges).
"""
import numpy as np, json, math, sys
from PIL import Image, ImageDraw

W, H = 375.0, 667.0
SHORT = min(W, H)

BANDS = [
 dict(name="00-02 深夜·紫罗兰", top=0xE7DCF4, bot=0xF2EDFB, bands=(1,0.06,-20.0), vig=0.06,
      w=[(0xA87AD6,0.42,0.34,0.26,0.58,-18),(0xC09AD8,0.38,0.78,0.60,0.44,14),(0xCFAAD0,0.30,0.52,0.90,0.30,-6)]),
 dict(name="02-04 黎明前·薰衣草", top=0xEDDCEA, bot=0xF6EAF3, bands=(1,0.06,-16.0), vig=0.06,
      w=[(0xBC7CBE,0.46,0.62,0.24,0.54,16),(0xD89CB8,0.42,0.26,0.58,0.44,-12),(0xE0A8C0,0.32,0.80,0.88,0.28,8)]),
 dict(name="04-06 晨曦·玫瑰蜜桃", top=0xF7DCE0, bot=0xFDF1EF, bands=(2,0.10,-12.0), vig=0.05,
      w=[(0xE193A6,0.50,0.28,0.30,0.56,-22),(0xF0B9B4,0.44,0.76,0.52,0.42,12),(0xF2CFA6,0.38,0.48,0.90,0.30,-8),(0xE6B7C6,0.30,0.92,0.14,0.24,20)]),
 dict(name="06-08 清晨·青蓝", top=0xDCEBF1, bot=0xF1F8F5, bands=(2,0.08,-22.0), vig=0.05,
      w=[(0x7FAECB,0.50,0.70,0.24,0.56,18),(0xA8CFD8,0.42,0.24,0.54,0.44,-14),(0xC6DFC8,0.34,0.54,0.92,0.30,6)]),
 dict(name="08-10 上午·薄荷田", top=0xDEEDCC, bot=0xF4F9E9, bands=(2,0.08,-26.0), vig=0.05,
      w=[(0x89B96E,0.52,0.24,0.30,0.58,-20),(0xB2D394,0.44,0.78,0.62,0.42,16),(0xD3E3A6,0.36,0.48,0.92,0.28,-4)]),
 dict(name="10-12 午前·柠檬草", top=0xEDEDB6, bot=0xFAFBE0, bands=(2,0.09,-24.0), vig=0.05,
      w=[(0xB2BA4E,0.48,0.72,0.30,0.54,20),(0xD0D67C,0.44,0.26,0.66,0.44,-16),(0xEFE795,0.38,0.52,0.12,0.30,8)]),
 dict(name="12-14 正午·暖奶油", top=0xF6EEDA, bot=0xFDF8EC, bands=(1,0.07,-18.0), vig=0.05,
      w=[(0xDCC47E,0.44,0.50,0.22,0.52,-10),(0xEBD8A6,0.40,0.20,0.68,0.42,14),(0xF2E4BE,0.36,0.84,0.76,0.30,-14)]),
 dict(name="14-16 午后·沙金", top=0xF5E0BC, bot=0xFCF2DF, bands=(2,0.10,-20.0), vig=0.05,
      w=[(0xCFA05C,0.46,0.30,0.34,0.56,-24),(0xE7C68E,0.44,0.80,0.64,0.42,18),(0xF3DEB6,0.34,0.52,0.92,0.28,-6)]),
 dict(name="16-18 斜阳·橙", top=0xF9D9B4, bot=0xFDEBD3, bands=(2,0.12,-16.0), vig=0.05,
      w=[(0xD2703A,0.52,0.72,0.28,0.60,22),(0xF0B07A,0.46,0.22,0.58,0.44,-18),(0xF7CE96,0.36,0.56,0.92,0.30,10)]),
 dict(name="18-20 黄昏·粉橘", top=0xF9DADE, bot=0xFDF0F2, bands=(2,0.10,-14.0), vig=0.06,
      w=[(0xD77E9A,0.52,0.32,0.26,0.56,-20),(0xEFA8AE,0.46,0.78,0.56,0.42,16),(0xE7A5C4,0.40,0.20,0.88,0.32,-8),(0xF2B98C,0.34,0.62,0.94,0.24,12)]),
 dict(name="20-22 夜·梅子紫", top=0xE6DFF0, bot=0xF4F0F9, bands=(1,0.07,-22.0), vig=0.06,
      w=[(0x8E6FB8,0.44,0.58,0.28,0.56,18),(0xB08FC4,0.40,0.24,0.60,0.44,-14),(0xC9A8C4,0.32,0.80,0.90,0.28,6)]),
 dict(name="22-24 深夜·靛蓝", top=0xD8DEF2, bot=0xE9EDF9, bands=(1,0.06,-18.0), vig=0.06,
      w=[(0x44589C,0.42,0.38,0.22,0.62,-16),(0x6A7CB8,0.40,0.78,0.56,0.46,12),(0x384A84,0.32,0.16,0.46,0.34,-6),(0x8FA0CE,0.28,0.58,0.92,0.26,16)]),
]


def rgb(h):
    return np.array([(h >> 16 & 255) / 255, (h >> 8 & 255) / 255, (h & 255) / 255], dtype=np.float64)


DARK = {"00-02": (0x0C0F16, 0x10131B), "12-14": (0x14130E, 0x181A12),
        "18-20": (0x150F12, 0x1A1317), "22-24": (0x0D0E15, 0x11121A)}


def render(b, dark=False):
    X, Y = np.meshgrid(np.arange(W) + 0.5, np.arange(H) + 0.5)
    top = rgb(b["top"]); bot = rgb(b["bot"])
    if dark:
        dt, db = DARK[b["name"][:5]]
        top = rgb(dt); bot = rgb(db)
    t = (Y / H)[..., None]
    img = top[None, None, :] * (1 - t) + bot[None, None, :] * t

    for (hexc, a, cx, cy, rad, ang) in b["w"]:
        c = rgb(hexc)
        if dark:
            c = c * 0.70
            a = a * 0.52
        d = rad * SHORT
        vx = X - cx * W
        vy = Y - cy * H
        th = math.radians(ang)
        cos_t, sin_t = math.cos(th), math.sin(th)
        lx = vx * cos_t + vy * sin_t
        ly = -vx * sin_t + vy * cos_t
        ly = ly / 1.2
        rho = np.sqrt(lx * lx + ly * ly) / d
        prof = np.where(rho <= 0.5, 1 - (1 - 0.42) * (rho / 0.5), 0.42 * np.maximum(0.0, 1 - (rho - 0.5) / 0.5))
        prof = np.clip(prof, 0, 1)
        alpha = np.clip(prof * a, 0, 1)[..., None]
        img = img * (1 - alpha) + c[None, None, :] * alpha

    cnt, ba, bang = b["bands"]
    if cnt > 0 and ba > 0:
        for i in range(cnt):
            h = H * (0.18 + 0.06 * i)
            off = (i - 0.4) * H * 0.42
            cy = H / 2 + off
            th = math.radians(bang)
            ct, st = math.cos(th), math.sin(th)
            vx = X - W / 2
            vy = Y - cy
            lx = vx * ct + vy * st
            ly = -vx * st + vy * ct
            inside = (np.abs(lx) <= W * 0.8) & (np.abs(ly) <= h / 2)
            u = (lx / (W * 1.6)) + 0.5
            aa = ba * (1 - np.abs(2 * u - 1))
            alpha = np.where(inside, np.clip(aa, 0, 1) * (0.55 if dark else 1.0), 0)[..., None]
            img = img * (1 - alpha) + alpha

    R = 0.62 * max(W, H)
    dc = np.sqrt((X - W / 2) ** 2 + (Y - H / 2) ** 2) / R
    va = np.clip(dc, 0, 1) * b["vig"]
    img = img * (1 - va[..., None])

    return np.clip(img, 0, 1)


def lum(img):
    lin = np.where(img <= 0.04045, img / 12.92, ((img + 0.055) / 1.055) ** 2.4)
    return 0.2126 * lin[..., 0] + 0.7152 * lin[..., 1] + 0.0722 * lin[..., 2]


def lab(c):
    r, g, b = [x / 12.92 if x <= 0.04045 else ((x + 0.055) / 1.055) ** 2.4 for x in c]
    X = (0.4124 * r + 0.3576 * g + 0.1805 * b) / 0.95047
    Y = 0.2126 * r + 0.7152 * g + 0.0722 * b
    Z = (0.0193 * r + 0.1192 * g + 0.9505 * b) / 1.08883
    f = lambda t: t ** (1 / 3) if t > 0.008856 else 7.787 * t + 16 / 116
    fx, fy, fz = f(X), f(Y), f(Z)
    return np.array([116 * fy - 16, 500 * (fx - fy), 200 * (fy - fz)])


def de(a, b):
    return float(np.linalg.norm(lab(a) - lab(b)))


if __name__ == "__main__":
    rows = []
    tiles = []
    for b in BANDS:
        img = render(b)
        L = lum(img)
        mean = img.reshape(-1, 3).mean(axis=0)
        flat = img.reshape(-1, 3)
        order = np.argsort(L.reshape(-1))
        n = max(1, order.size // 20)
        dark_m = flat[order[:n]].mean(axis=0)
        light_m = flat[order[-n:]].mean(axis=0)
        rows.append(dict(name=b["name"], mean=mean, lum=float(L.mean()),
                         lmin=float(L.min()), lmax=float(L.max()),
                         struct=de(dark_m, light_m),
                         top=b["top"], bot=b["bot"]))
        small = Image.fromarray((img * 255).astype(np.uint8)).resize((150, 267), Image.LANCZOS)
        tiles.append(small)

    def hx(c):
        return "#%02X%02X%02X" % tuple(int(round(x * 255)) for x in c)

    print("=== 逐档（新实现，按 Swift 代码逐像素合成）===")
    for i, r in enumerate(rows):
        print("%-16s mean %s  lum %.3f (min %.3f max %.3f)  structΔE %.1f  base %06X/%06X"
              % (r["name"], hx(r["mean"]), r["lum"], r["lmin"], r["lmax"], r["struct"], r["top"], r["bot"]))

    print("\n=== 相邻档 ΔE ===")
    for i in range(12):
        j = (i + 1) % 12
        print("%-16s -> %-16s %.2f" % (rows[i]["name"], rows[j]["name"], de(rows[i]["mean"], rows[j]["mean"])))
    print("\n=== 关键对比 ===")
    key = [("12-14 正午", 6), ("18-20 黄昏", 9), ("22-24 深夜", 11), ("08-10 上午", 4)]
    for (na, i) in key:
        for (nb, j) in key:
            if i < j:
                print("%s vs %s  ΔE %.2f" % (na, nb, de(rows[i]["mean"], rows[j]["mean"])))

    # contact sheet 6x2
    sheet = Image.new("RGB", (150 * 6, 267 * 2), "white")
    for i, t in enumerate(tiles):
        sheet.paste(t, ((i % 6) * 150, (i // 6) * 267))
    sheet.save("new_12.png")

    # dark mode sample
    dark_tiles = []
    for b in [BANDS[0], BANDS[6], BANDS[9], BANDS[11]]:
        img = render(b, dark=True)
        dark_tiles.append(Image.fromarray((img * 255).astype(np.uint8)).resize((150, 267), Image.LANCZOS))
    ds = Image.new("RGB", (150 * 4, 267), "white")
    for i, t in enumerate(dark_tiles):
        ds.paste(t, (i * 150, 0))
    ds.save("new_12_dark.png")
    print("\nsaved new_12.png / new_12_dark.png")
