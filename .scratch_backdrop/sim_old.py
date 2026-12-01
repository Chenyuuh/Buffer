# -*- coding: utf-8 -*-
"""Simulate the CURRENT PaintBackdrop (Canvas version) to measure how flat it is."""
import colorsys, math

def h2rgb(h):
    return (((h >> 16) & 255) / 255.0, ((h >> 8) & 255) / 255.0, (h & 255) / 255.0)

def mix(a, b, t):
    return tuple(a[i] + (b[i] - a[i]) * t for i in range(3))

def over(dst, src, a):
    return tuple(src[i] * a + dst[i] * (1 - a) for i in range(3))

def hexs(c):
    return "#%02X%02X%02X" % tuple(max(0, min(255, round(v * 255))) for v in c)

# (top, bottom, [wash colors], [alphas])
LIGHTS = [
    (0xEDF0F7, 0xF7F9FD, [0xB6C1DC, 0xC6CEE4], [0.27, 0.19]),
    (0xE8EDF6, 0xF5F7FC, [0xB9C2DE, 0xCBD2E6], [0.27, 0.19]),
    (0xF7E6E7, 0xFCF2EF, [0xE3B7BC, 0xF0CDC6, 0xEFDCC2], [0.34, 0.24, 0.19]),
    (0xE8F0F4, 0xF6FAF8, [0xB4CFE0, 0xCFE4EC, 0xDCEBE4], [0.34, 0.24, 0.19]),
    (0xEBF4E7, 0xF8FCF3, [0xABCD9B, 0xC6DDB4, 0xD8E6C4], [0.34, 0.24, 0.19]),
    (0xF2F6E6, 0xFBFDF3, [0xCFD9A8, 0xE2E7C2], [0.34, 0.22]),
    (0xF2F6EA, 0xFBFDF3, [0xEFD79F], [0.34]),
    (0xF3EDDD, 0xFCF8ED, [0xD9BC8C, 0xEBD5B6, 0xF0E2C8], [0.34, 0.24, 0.19]),
    (0xF7E7DB, 0xFDF5EE, [0xD89F7E, 0xE9C0A6, 0xF0D6C2], [0.34, 0.24, 0.19]),
    (0xF6E3EA, 0xFDF3F6, [0xCF9DB6, 0xE6C0C4, 0xE3B8C8], [0.34, 0.24, 0.19]),
    (0xECEEF6, 0xF7F8FC, [0xA3ABD0, 0xC0C6DD], [0.32, 0.20]),
    (0xEEF0F7, 0xF6F8FC, [0xB4BCD8, 0xCBD0E4], [0.27, 0.19]),
]
POS = [(0.50, 0.42, 0.92), (0.18, 0.18, 0.70), (0.82, 0.76, 0.72), (0.30, 0.82, 0.60)]
STOP_T = [(0.0, 1.0), (0.38, 0.74), (0.66, 0.40), (0.86, 0.14), (1.0, 0.0)]

# iPad in iPhone-compatibility mode: iPhone 8 logical 375 x 667 (family = iPhone only)
W, H = 375, 667
SHORT = min(W, H)

def spec(i):
    top, bot, ws, al = LIGHTS[i]
    lead = h2rgb(ws[0])
    return mix(h2rgb(top), lead, 0.38), mix(h2rgb(bot), lead, 0.12), [(h2rgb(c), a) for c, a in zip(ws, al)]

def sample(i):
    top, bot, washes = spec(i)
    out = []
    for gy in range(0, 13):
        for gx in range(0, 9):
            x = W * gx / 8.0
            y = H * gy / 12.0
            col = mix(top, bot, y / H)
            for k, (c, a) in enumerate(washes):
                cx, cy, rad = POS[k] if k < len(POS) else POS[-1]
                r = rad * SHORT * 0.82
                d = math.hypot(x - cx * W, y - cy * H) / r
                if d >= 1:
                    continue
                # radial stop interpolation
                aa = 0.0
                for s in range(len(STOP_T) - 1):
                    t0, m0 = STOP_T[s]
                    t1, m1 = STOP_T[s + 1]
                    if t0 <= d <= t1:
                        u = (d - t0) / (t1 - t0)
                        aa = (m0 + (m1 - m0) * u) * a
                        break
                col = over(col, c, aa)
            col = over(col, (1, 1, 1), 0.03)  # veil
            out.append(col)
    return out

def mean(cols):
    n = len(cols)
    return tuple(sum(c[i] for c in cols) / n for i in range(3))

def srgb_lin(c):
    return c / 12.92 if c <= 0.04045 else ((c + 0.055) / 1.055) ** 2.4

def lum(c):
    r, g, b = (srgb_lin(v) for v in c)
    return 0.2126 * r + 0.7152 * g + 0.0722 * b

def lab(c):
    r, g, b = (srgb_lin(v) for v in c)
    x = (0.4124 * r + 0.3576 * g + 0.1805 * b) / 0.95047
    y = (0.2126 * r + 0.7152 * g + 0.0722 * b) / 1.0
    z = (0.0193 * r + 0.1192 * g + 0.9505 * b) / 1.08883
    f = lambda t: t ** (1 / 3) if t > 0.008856 else 7.787 * t + 16 / 116
    fx, fy, fz = f(x), f(y), f(z)
    return (116 * fy - 16, 500 * (fx - fy), 200 * (fy - fz))

def de(a, b):
    la, lb = lab(a), lab(b)
    return math.sqrt(sum((la[i] - lb[i]) ** 2 for i in range(3)))

rows = []
means = []
for i in range(12):
    cols = sample(i)
    m = mean(cols)
    means.append(m)
    lo = min(cols, key=lum)
    hi = max(cols, key=lum)
    rows.append((i, m, de(lo, hi), de(m, (1, 1, 1))))

print("OLD Canvas backdrop — per 2h band (iPad compat 375x667)")
print("band  hours     mean color   maxΔE inside band  ΔE vs white  mean_lum")
for (i, m, inside, dw) in rows:
    print("%2d   %02d-%02d   %s     %5.2f            %5.2f        %.3f" %
          (i, i * 2, i * 2 + 2, hexs(m), inside, dw, lum(m)))

print("\nAdjacent-band ΔE (mean color) — how distinguishable two neighbouring bands are:")
for i in range(12):
    j = (i + 1) % 12
    print("  %02d-%02d -> %02d-%02d : ΔE = %5.2f" % (i * 2, i * 2 + 2, j * 2, j * 2 + 2, de(means[i], means[j])))

print("\nNoon(12-14) vs Evening(18-20): ΔE = %.2f   %s vs %s" % (de(means[6], means[9]), hexs(means[6]), hexs(means[9])))
print("Noon(12-14) vs Night(00-02):   ΔE = %.2f   %s vs %s" % (de(means[6], means[0]), hexs(means[6]), hexs(means[0])))
print("max ΔE across all 12 bands:          %.2f" % max(de(means[i], means[j]) for i in range(12) for j in range(12)))
