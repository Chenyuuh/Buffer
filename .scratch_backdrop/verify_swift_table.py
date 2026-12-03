"""Parse the SHIPPED SkySpecs.swift seed table and render/measure it.

This reads ios/Buffer/Theme/SkySpecs.swift directly, so the numbers below are
guaranteed to describe the constants that ship — no hand-copied table.
"""
import re, math, sys, numpy as np
from PIL import Image

SWIFT = "D:/DSH本地工作区/时间管理软件/ios/Buffer/Theme/SkySpecs.swift"
Wpx, Hpx = 375.0, 667.0
SHORT = min(Wpx, Hpx)

src = open(SWIFT, encoding="utf-8").read()
body = src.split("private static let seeds: [BandSeed] = [", 1)[1]
body = body.split("// MARK: 构造", 1)[0]

blocks = re.split(r"\n\s*//\s*[^\n]*\n\s*BandSeed\(", body)
raw_bands = re.findall(r"BandSeed\((.*?)\)\]?,\n", body, re.S)
# simpler: find every 'BandSeed(' ... matching close by scanning
seeds = []
i = 0
while True:
    j = body.find("BandSeed(", i)
    if j < 0:
        break
    k = body.find("bands:", j)
    head = body[j:k]
    m_top = re.search(r"top:\s*0x([0-9A-Fa-f]{6})", head)
    m_bot = re.search(r"bottom:\s*0x([0-9A-Fa-f]{6})", head)
    m_dt = re.search(r"darkTop:\s*0x([0-9A-Fa-f]{6})", head)
    m_db = re.search(r"darkBottom:\s*0x([0-9A-Fa-f]{6})", head)
    m_bands = re.search(r"bands:\s*\(([^)]*)\)", body[k:])
    rest = body[k + m_bands.end():]
    m_stars = re.search(r"stars:\s*\(([^)]*)\)", rest)
    m_vig = re.search(r"vignette:\s*([0-9.]+)", rest)
    m_close = re.search(r"\]\),", rest)
    washblock = rest[m_vig.end():m_close.start()]
    washes = re.findall(
        r"W\(0x([0-9A-Fa-f]{6}),\s*([0-9.]+),\s*([0-9.]+),\s*([0-9.]+),\s*([0-9.]+),\s*(-?[0-9.]+)",
        washblock)
    b = dict(top=int(m_top.group(1), 16), bot=int(m_bot.group(1), 16),
             dtop=int(m_dt.group(1), 16), dbot=int(m_db.group(1), 16),
             bands=tuple(float(x) for x in m_bands.group(1).split(",")),
             stars=tuple(float(x) for x in m_stars.group(1).split(",")),
             vig=float(m_vig.group(1)),
             w=[(int(h, 16), float(a), float(cx), float(cy), float(r), float(an))
                for h, a, cx, cy, r, an in washes])
    seeds.append(b)
    i = body.find("]),", k) + 3

assert len(seeds) == 12, len(seeds)
for n, b in enumerate(seeds):
    assert 3 <= len(b["w"]) <= 4, (n, len(b["w"]))


def rgb(h):
    return np.array([(h >> 16 & 255) / 255, (h >> 8 & 255) / 255, (h & 255) / 255])


def render(b, dark=False):
    X, Y = np.meshgrid(np.arange(Wpx) + 0.5, np.arange(Hpx) + 0.5)
    top = rgb(b["dtop"] if dark else b["top"])
    bot = rgb(b["dbot"] if dark else b["bot"])
    t = (Y / Hpx)[..., None]
    img = top[None, None, :] * (1 - t) + bot[None, None, :] * t
    for (hexc, a, cx, cy, rad, ang) in b["w"]:
        c = rgb(hexc)
        if dark:
            c = c * (1 - 0.30)
            a = a * 0.52
        d = rad * SHORT
        vx, vy = X - cx * Wpx, Y - cy * Hpx
        th = math.radians(ang)
        ct, st = math.cos(th), math.sin(th)
        lx, ly = vx * ct + vy * st, (-vx * st + vy * ct) / 1.2
        rho = np.sqrt(lx * lx + ly * ly) / d
        prof = np.where(rho <= 0.5, 1 - 0.58 * (rho / 0.5), 0.42 * np.maximum(0, 1 - (rho - 0.5) / 0.5))
        alpha = np.clip(np.clip(prof, 0, 1) * a, 0, 1)[..., None]
        img = img * (1 - alpha) + c[None, None, :] * alpha
    cnt, ba, bang = int(b["bands"][0]), b["bands"][1], b["bands"][2]
    for i in range(cnt):
        if ba <= 0:
            continue
        h = Hpx * (0.18 + 0.06 * i)
        cy = Hpx / 2 + (i - 0.4) * Hpx * 0.42
        th = math.radians(bang)
        ct, st = math.cos(th), math.sin(th)
        vx, vy = X - Wpx / 2, Y - cy
        lx, ly = vx * ct + vy * st, -vx * st + vy * ct
        inside = (np.abs(lx) <= Wpx * 0.8) & (np.abs(ly) <= h / 2)
        u = lx / (Wpx * 1.6) + 0.5
        aa = ba * (1 - np.abs(2 * u - 1)) * (0.55 if dark else 1.0)
        alpha = np.where(inside, np.clip(aa, 0, 1), 0)[..., None]
        img = img * (1 - alpha) + alpha
    R = 0.62 * max(Wpx, Hpx)
    dc = np.sqrt((X - Wpx / 2) ** 2 + (Y - Hpx / 2) ** 2) / R
    img = img * (1 - (np.clip(dc, 0, 1) * b["vig"])[..., None])
    return np.clip(img, 0, 1)


def lum(img):
    lin = np.where(img <= 0.04045, img / 12.92, ((img + 0.055) / 1.055) ** 2.4)
    return 0.2126 * lin[..., 0] + 0.7152 * lin[..., 1] + 0.0722 * lin[..., 2]


def lab(c):
    r, g, bl = [x / 12.92 if x <= 0.04045 else ((x + 0.055) / 1.055) ** 2.4 for x in c]
    X = (0.4124 * r + 0.3576 * g + 0.1805 * bl) / 0.95047
    Y = 0.2126 * r + 0.7152 * g + 0.0722 * bl
    Z = (0.0193 * r + 0.1192 * g + 0.9505 * bl) / 1.08883
    f = lambda t: t ** (1 / 3) if t > 0.008856 else 7.787 * t + 16 / 116
    fx, fy, fz = f(X), f(Y), f(Z)
    return np.array([116 * fy - 16, 500 * (fx - fy), 200 * (fy - fz)])


def de(a, b):
    return float(np.linalg.norm(lab(a) - lab(b)))


hx = lambda c: "#%02X%02X%02X" % tuple(int(round(x * 255)) for x in c)

NAMES = ["00–02 深夜·紫罗兰", "02–04 黎明前·薰衣草", "04–06 晨曦·玫瑰蜜桃", "06–08 清晨·青蓝",
         "08–10 上午·薄荷", "10–12 午前·柠檬草", "12–14 正午·暖奶油", "14–16 午后·沙金",
         "16–18 斜阳·橙", "18–20 黄昏·粉橘", "20–22 夜·梅子紫", "22–24 深夜·靛蓝"]

rows, tiles = [], []
for idx, b in enumerate(seeds):
    img = render(b)
    L = lum(img).reshape(-1)
    flat = img.reshape(-1, 3)
    order = np.argsort(L)
    n = order.size // 20
    rows.append(dict(name=NAMES[idx], mean=img.reshape(-1, 3).mean(0), lum=float(L.mean()),
                     lmin=float(L.min()), lmax=float(L.max()),
                     struct=de(flat[order[:n]].mean(0), flat[order[-n:]].mean(0)),
                     top=b["top"], bot=b["bot"], dtop=b["dtop"], dbot=b["dbot"]))
    tiles.append(Image.fromarray((img * 255).astype(np.uint8)).resize((150, 267), Image.LANCZOS))

print("=== 逐档（按 Swift 现行常量逐像素合成 375×667）===")
for r in rows:
    print("%-14s mean %s lum %.3f [%.3f..%.3f] structΔE %4.1f  base %06X/%06X"
          % (r["name"].replace("–", "-"), hx(r["mean"]), r["lum"], r["lmin"], r["lmax"],
             r["struct"], r["top"], r["bot"]))
print("\n=== 相邻档 ΔE（含 22–24 → 00–02 回卷）===")
worst = 99
for i in range(12):
    j = (i + 1) % 12
    v = de(rows[i]["mean"], rows[j]["mean"])
    worst = min(worst, v)
    print("%-14s → %-14s %5.2f" % (rows[i]["name"].replace("–", "-"),
                                   rows[j]["name"].replace("–", "-"), v))
print("worst adjacent = %.2f" % worst)
print("\n=== 关键对比 ===")
for (na, i) in [("正午", 6), ("黄昏", 9), ("深夜", 11), ("上午", 4), ("清晨", 3)]:
    for (nb, j) in [("正午", 6), ("黄昏", 9), ("深夜", 11), ("上午", 4), ("清晨", 3)]:
        if i < j:
            print("%s vs %s  ΔE %.2f" % (na, nb, de(rows[i]["mean"], rows[j]["mean"])))

dnext = min(de(rows[i]["mean"], rows[(i + 1) % 12]["mean"]) for i in range(12))
print("\ndark mode:")
for idx in (0, 6, 9, 11):
    img = render(seeds[idx], dark=True)
    L = lum(img)
    print("  %-14s mean %s lum %.4f" % (NAMES[idx].replace("–", "-"),
                                         hx(img.reshape(-1, 3).mean(0)), float(L.mean())))

sheet = Image.new("RGB", (150 * 6, 267 * 2), "white")
for i, t in enumerate(tiles):
    sheet.paste(t, ((i % 6) * 150, (i // 6) * 267))
sheet.save("D:/DSH本地工作区/时间管理软件/.scratch_backdrop/final_12.png")
print("\nsaved final_12.png")
