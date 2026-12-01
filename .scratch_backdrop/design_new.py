# -*- coding: utf-8 -*-
"""Design + validate the NEW view-stacked backdrop palette (v2, tuned adjacency)."""
import math

def h2rgb(h):
    return (((h >> 16) & 255) / 255.0, ((h >> 8) & 255) / 255.0, (h & 255) / 255.0)

def mix(a, b, t):
    return tuple(a[i] + (b[i] - a[i]) * t for i in range(3))

def over(dst, src, a):
    return tuple(src[i] * a + dst[i] * (1 - a) for i in range(3))

def hexs(c):
    return "#%02X%02X%02X" % tuple(max(0, min(255, round(v * 255))) for v in c)

def srgb_lin(c):
    return c / 12.92 if c <= 0.04045 else ((c + 0.055) / 1.055) ** 2.4

def lum(c):
    r, g, b = (srgb_lin(v) for v in c)
    return 0.2126 * r + 0.7152 * g + 0.0722 * b

def lab(c):
    r, g, b = (srgb_lin(v) for v in c)
    x = (0.4124 * r + 0.3576 * g + 0.1805 * b) / 0.95047
    y = (0.2126 * r + 0.7152 * g + 0.0722 * b)
    z = (0.0193 * r + 0.1192 * g + 0.9505 * b) / 1.08883
    f = lambda t: t ** (1 / 3) if t > 0.008856 else 7.787 * t + 16 / 116
    fx, fy, fz = f(x), f(y), f(z)
    return (116 * fy - 16, 500 * (fx - fy), 200 * (fy - fz))

def de(a, b):
    la, lb = lab(a), lab(b)
    return math.sqrt(sum((la[i] - lb[i]) ** 2 for i in range(3)))

# wash = (hex, alpha, cx, cy, radius[short-side mult], angle, period, phase, dx, dy)
BANDS = [
    # 00-02 深夜：紫罗兰（最深、最紫）
    dict(top=0xE7DCF4, bottom=0xF2EDFB, dtop=0x0C0F16, dbottom=0x10131B,
         bands=(1, 0.06, -20.0), stars=(22, 0.55), vig=0.06,
         washes=[(0xA87AD6, 0.42, 0.34, 0.26, 0.58, -18, 38.0, 0.0, 14, 10),
                 (0xC09AD8, 0.38, 0.78, 0.60, 0.44, 14, 27.0, 1.9, 11, 16),
                 (0xCFAAD0, 0.30, 0.52, 0.90, 0.30, -6, 44.0, 3.4, 18, 12)]),
    # 02-04 黎明前：薰衣草粉（紫往粉走）
    dict(top=0xEDDCEA, bottom=0xF6EAF3, dtop=0x0F0E16, dbottom=0x14121B,
         bands=(1, 0.06, -16.0), stars=(12, 0.40), vig=0.06,
         washes=[(0xBC7CBE, 0.46, 0.62, 0.24, 0.54, 16, 31.0, 0.8, 12, 14),
                 (0xD89CB8, 0.42, 0.26, 0.58, 0.44, -12, 46.0, 2.6, 16, 9),
                 (0xE0A8C0, 0.32, 0.80, 0.88, 0.28, 8, 22.0, 4.4, 9, 13)]),
    # 04-06 晨曦：玫瑰粉 + 蜜桃
    dict(top=0xF7DCE0, bottom=0xFDF1EF, dtop=0x141013, dbottom=0x181316,
         bands=(2, 0.10, -12.0), stars=(0, 0), vig=0.05,
         washes=[(0xE193A6, 0.50, 0.28, 0.30, 0.56, -22, 29.0, 0.3, 13, 15),
                 (0xF0B9B4, 0.44, 0.76, 0.52, 0.42, 12, 41.0, 2.2, 17, 11),
                 (0xF2CFA6, 0.38, 0.48, 0.90, 0.30, -8, 24.0, 3.9, 10, 12),
                 (0xE6B7C6, 0.30, 0.92, 0.14, 0.24, 20, 35.0, 5.1, 8, 9)]),
    # 06-08 清晨：青蓝 + 薄荷（一天里最"水"的时段）
    dict(top=0xDCEBF1, bottom=0xF1F8F5, dtop=0x0F1314, dbottom=0x131819,
         bands=(2, 0.08, -22.0), stars=(0, 0), vig=0.05,
         washes=[(0x7FAECB, 0.50, 0.70, 0.24, 0.56, 18, 33.0, 1.2, 14, 12),
                 (0xA8CFD8, 0.42, 0.24, 0.54, 0.44, -14, 26.0, 3.0, 12, 15),
                 (0xC6DFC8, 0.34, 0.54, 0.92, 0.30, 6, 48.0, 4.7, 18, 10)]),
    # 08-10 上午：薄荷绿主调
    dict(top=0xDEEDCC, bottom=0xF4F9E9, dtop=0x10140F, dbottom=0x141A12,
         bands=(2, 0.08, -26.0), stars=(0, 0), vig=0.05,
         washes=[(0x89B96E, 0.52, 0.24, 0.30, 0.58, -20, 28.0, 0.5, 15, 11),
                 (0xB2D394, 0.44, 0.78, 0.62, 0.42, 16, 39.0, 2.4, 13, 16),
                 (0xD3E3A6, 0.36, 0.48, 0.92, 0.28, -4, 23.0, 4.1, 9, 12)]),
    # 10-12 午前：柠檬黄绿（绿退、黄进）
    dict(top=0xEDEDB6, bottom=0xFAFBE0, dtop=0x13140E, dbottom=0x171A11,
         bands=(2, 0.09, -24.0), stars=(0, 0), vig=0.05,
         washes=[(0xB2BA4E, 0.48, 0.72, 0.30, 0.54, 20, 34.0, 1.6, 16, 12),
                 (0xD0D67C, 0.44, 0.26, 0.66, 0.44, -16, 27.0, 3.3, 11, 14),
                 (0xEFE795, 0.38, 0.52, 0.12, 0.30, 8, 45.0, 4.9, 17, 9)]),
    # 12-14 正午：暖奶油（最亮，低饱和，一天的中点）
    dict(top=0xF6EEDA, bottom=0xFDF8EC, dtop=0x14130E, dbottom=0x181A12,
         bands=(1, 0.07, -18.0), stars=(0, 0), vig=0.05,
         washes=[(0xDCC47E, 0.44, 0.50, 0.22, 0.52, -10, 36.0, 0.2, 14, 10),
                 (0xEBD8A6, 0.40, 0.20, 0.68, 0.42, 14, 25.0, 2.1, 12, 15),
                 (0xF2E4BE, 0.36, 0.84, 0.76, 0.30, -14, 42.0, 3.7, 18, 11)]),
    # 14-16 午后：沙金（暖度明显上升）
    dict(top=0xF5E0BC, bottom=0xFCF2DF, dtop=0x14110D, dbottom=0x1A1712,
         bands=(2, 0.10, -20.0), stars=(0, 0), vig=0.05,
         washes=[(0xCFA05C, 0.46, 0.30, 0.34, 0.56, -24, 30.0, 0.7, 15, 13),
                 (0xE7C68E, 0.44, 0.80, 0.64, 0.42, 18, 40.0, 2.7, 13, 15),
                 (0xF3DEB6, 0.34, 0.52, 0.92, 0.28, -6, 21.0, 4.3, 10, 11)]),
    # 16-18 斜阳：橙（最"金"的时段）
    dict(top=0xF9D9B4, bottom=0xFDEBD3, dtop=0x15100D, dbottom=0x1A1512,
         bands=(2, 0.12, -16.0), stars=(0, 0), vig=0.05,
         washes=[(0xD2703A, 0.52, 0.72, 0.28, 0.60, 22, 32.0, 1.4, 14, 12),
                 (0xF0B07A, 0.46, 0.22, 0.58, 0.44, -18, 26.0, 3.1, 12, 16),
                 (0xF7CE96, 0.36, 0.56, 0.92, 0.30, 10, 44.0, 4.6, 17, 10)]),
    # 18-20 黄昏：粉橘 + 玫瑰（一天里色相转折最大的一段）
    dict(top=0xF9DADE, bottom=0xFDF0F2, dtop=0x150F12, dbottom=0x1A1317,
         bands=(2, 0.10, -14.0), stars=(0, 0), vig=0.06,
         washes=[(0xD77E9A, 0.52, 0.32, 0.26, 0.56, -20, 30.0, 0.4, 14, 13),
                 (0xEFA8AE, 0.46, 0.78, 0.56, 0.42, 16, 38.0, 2.3, 16, 12),
                 (0xE7A5C4, 0.40, 0.20, 0.88, 0.32, -8, 24.0, 4.0, 10, 15),
                 (0xF2B98C, 0.34, 0.62, 0.94, 0.24, 12, 47.0, 5.3, 8, 9)]),
    # 20-22 夜：紫罗兰（粉退、蓝进）
    dict(top=0xE6DFF0, bottom=0xF4F0F9, dtop=0x110F15, dbottom=0x151219,
         bands=(1, 0.07, -22.0), stars=(10, 0.35), vig=0.06,
         washes=[(0x8E6FB8, 0.44, 0.58, 0.28, 0.56, 18, 35.0, 1.0, 13, 12),
                 (0xB08FC4, 0.40, 0.24, 0.60, 0.44, -14, 29.0, 2.9, 15, 14),
                 (0xC9A8C4, 0.32, 0.80, 0.90, 0.28, 6, 43.0, 4.8, 11, 10)]),
    # 22-24 深夜：靛蓝（比 00-02 更蓝更冷、更少紫）
    dict(top=0xD8DEF2, bottom=0xE9EDF9, dtop=0x0D0E15, dbottom=0x11121A,
         bands=(1, 0.06, -18.0), stars=(18, 0.50), vig=0.06,
         washes=[(0x44589C, 0.42, 0.38, 0.22, 0.62, -16, 37.0, 0.6, 14, 11),
                 (0x6A7CB8, 0.40, 0.78, 0.56, 0.46, 12, 28.0, 2.5, 12, 15),
                 (0x384A84, 0.32, 0.16, 0.46, 0.34, -6, 46.0, 4.2, 16, 12),
                 (0x8FA0CE, 0.28, 0.58, 0.92, 0.26, 16, 22.0, 5.5, 10, 9)]),
]

DARK_MIX = 0.30
DARK_ALPHA = 0.52

W, H = 375, 667
SHORT = min(W, H)

def render(b, dark=False):
    if dark:
        top = h2rgb(b["dtop"]); bot = h2rgb(b["dbottom"])
    else:
        top = h2rgb(b["top"]); bot = h2rgb(b["bottom"])
    cols = []
    for gy in range(0, 14):
        for gx in range(0, 10):
            x = W * gx / 9.0
            y = H * gy / 13.0
            c = mix(top, bot, y / H)
            for (hx, a, cx, cy, rad, ang, per, ph, dx, dy) in b["washes"]:
                r = rad * SHORT
                d = math.hypot(x - cx * W, y - cy * H) / r
                if d >= 1:
                    continue
                aa = a * (1 - d) ** 1.6
                col = h2rgb(hx)
                if dark:
                    col = mix(col, (0, 0, 0), DARK_MIX)
                    aa = a * DARK_ALPHA * (1 - d) ** 1.6
                c = over(c, col, aa)
            nd = math.hypot(x / W - 0.5, y / H - 0.5) / 0.72
            if nd < 1:
                c = over(c, (0, 0, 0), b["vig"] * (nd ** 2.2))
            cols.append(c)
    return cols

def mean(cols):
    n = len(cols)
    return tuple(sum(c[i] for c in cols) / n for i in range(3))

print("=== base luminance (>= 0.72 required) ===")
for i, b in enumerate(BANDS):
    lt, lb = lum(h2rgb(b["top"])), lum(h2rgb(b["bottom"]))
    print("%2d %02d-%02d  top %s %.3f   bottom %s %.3f %s" %
          (i, i * 2, i * 2 + 2, hexs(h2rgb(b["top"])), lt, hexs(h2rgb(b["bottom"])), lb,
           "OK" if min(lt, lb) >= 0.72 else "<<< LOW"))

print("\n=== LIGHT rendered ===")
means, ins, mins = [], [], []
for i, b in enumerate(BANDS):
    cols = render(b)
    m = mean(cols); means.append(m)
    ins.append(de(min(cols, key=lum), max(cols, key=lum)))
    mins.append(min(lum(c) for c in cols))
    print("%2d %02d-%02d mean %s lum %.3f  in-band ΔE %5.1f  min-lum %.3f" %
          (i, i * 2, i * 2 + 2, hexs(m), lum(m), ins[-1], mins[-1]))

print("\n=== adjacency ΔE (target >= 6) ===")
worst = 99
for i in range(12):
    j = (i + 1) % 12
    v = de(means[i], means[j]); worst = min(worst, v)
    print("  %02d-%02d -> %02d-%02d : %5.2f %s" % (i * 2, i * 2 + 2, j * 2, j * 2 + 2, v,
          "<-- WEAK" if v < 6 else ""))
print("  worst %.2f | noon-evng %.2f | noon-night %.2f | max %.2f" %
      (worst, de(means[6], means[9]), de(means[6], means[0]),
       max(de(means[i], means[j]) for i in range(12) for j in range(12))))
print("  min mean-lum %.3f | min local-lum %.3f" % (min(lum(m) for m in means), min(mins)))

print("\n=== DARK ===")
for i, b in enumerate(BANDS):
    m = mean(render(b, dark=True))
    print("%2d %02d-%02d base %s/%s mean %s lum %.4f" %
          (i, i * 2, i * 2 + 2, hexs(h2rgb(b["dtop"])), hexs(h2rgb(b["dbottom"])), hexs(m), lum(m)))
