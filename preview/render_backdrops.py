import json, math, io, os, random
import numpy as np
from PIL import Image, ImageDraw, ImageFont

SPECS = json.load(io.open('preview-specs.json', encoding='utf-8'))
W, H = 300, 534
COLS, GAP, MARGIN = 4, 14, 16
LABEL_H = 46
BAND_Y = [0.22, 0.38, 0.54, 0.70, 0.84]
SOURCES = [(0.28, 0.34), (0.74, 0.58), (0.50, 0.82)]
CARD_TOP = 78

def rgb(h):
    h = h.lstrip('#')
    return np.array([int(h[i:i+2], 16) for i in (0, 2, 4)], dtype=np.float32)

def render_card(d, dark):
    top = rgb(d['darkTop'] if dark else d['top'])
    bot = rgb(d['darkBottom'] if dark else d['bottom'])
    yy, xx = np.mgrid[0:H, 0:W].astype(np.float32)
    t = (yy / (H - 1))[..., None]
    img = top[None, None, :] * (1 - t) + bot[None, None, :] * t
    # washes
    for w in d['washes']:
        col = rgb(w['dark'] if dark else w['color'])
        cx, cy, R = w['cx'] * W, w['cy'] * H, w['r'] * W
        dist = np.sqrt((xx - cx) ** 2 + (yy - cy) ** 2) / max(R, 1)
        a = np.interp(dist, [0, 0.35, 0.62, 0.82, 1.0], [1.0, 0.72, 0.38, 0.14, 0.0]) * w['eff']
        a = a[..., None]
        img = img * (1 - a) + col[None, None, :] * a
    # bands
    ang = math.radians(d['bandAngle'])
    for i in range(min(d['bands'], 5)):
        cy = BAND_Y[i] * H
        half = max(d['bandWidth'] * H * 0.5, 1)
        u = (xx - W * 0.5) * math.sin(ang) + (yy - cy) * math.cos(ang)
        f = np.clip(1 - np.abs(u) / half, 0, 1)[..., None]
        a = f * d['bandAlpha']
        img = img * (1 - a) + 255.0 * a
    # vein
    if d['vein'] > 0:
        alpha = (d['vein'] * 0.5) if dark else (d['vein'] * 0.6)
        color = np.array([255, 255, 255], dtype=np.float32) if dark else np.array([0, 0, 0], dtype=np.float32)
        p0 = (-20, 0.30 * H); p1 = (80, 0.35 * H); p2 = (200, 0.25 * H); p3 = (320, 0.32 * H)
        mask = np.zeros((H, W), dtype=np.float32)
        for s in range(241):
            tt = s / 240.0
            x = (1-tt)**3*p0[0] + 3*(1-tt)**2*tt*p1[0] + 3*(1-tt)*tt**2*p2[0] + tt**3*p3[0]
            y = (1-tt)**3*p0[1] + 3*(1-tt)**2*tt*p1[1] + 3*(1-tt)*tt**2*p2[1] + tt**3*p3[1]
            for dy in (-1, 0, 1):
                for dx in (-1, 0, 1):
                    xi, yi = int(round(x+dx)), int(round(y+dy))
                    if 0 <= xi < W and 0 <= yi < H:
                        mask[yi, xi] = max(mask[yi, xi], 1.0 if abs(dx)+abs(dy) <= 1 else 0.6)
        a = (mask * alpha)[..., None]
        img = img * (1 - a) + color[None, None, :] * a
    # ripples
    if d['ripples'] > 0:
        base = rgb(d['washes'][0]['dark'] if dark else d['washes'][0]['color'])
        for si in range(min(d['ripples'], 3)):
            sx, sy = SOURCES[si][0] * W, SOURCES[si][1] * H
            for k, rr in enumerate((0.28, 0.50, 0.72)):
                R = rr * W
                dist = np.abs(np.sqrt((xx - sx) ** 2 + (yy - sy) ** 2) - R)
                a = np.clip(1.4 - dist, 0, 1)[..., None] * (d['rippleAlpha'] * (1 - k * 0.28))
                img = img * (1 - a) + base[None, None, :] * a
    # stars
    if d['stars'] > 0:
        rnd = random.Random(20261201 + 0)
        for _ in range(d['stars']):
            sx, sy = rnd.random() * W, rnd.random() * 0.7 * H
            a = min(1.0, d['starAlpha'] * (0.55 + rnd.random() * 0.45))
            dist = np.sqrt((xx - sx) ** 2 + (yy - sy) ** 2)
            m = np.clip(1.6 - dist, 0, 1)[..., None]
            img = img * (1 - m * a) + 255.0 * (m * a)
    return Image.fromarray(np.clip(img, 0, 255).astype(np.uint8), 'RGB')

def rounded_mask(w, h, r):
    m = Image.new('L', (w, h), 0)
    d = ImageDraw.Draw(m)
    d.rounded_rectangle([0, 0, w-1, h-1], radius=r, fill=255)
    return m

def make_page(dark, out_path):
    rows = (len(SPECS) + COLS - 1) // COLS
    width = COLS * W + (COLS - 1) * GAP + MARGIN * 2
    height = CARD_TOP + rows * (H + LABEL_H + GAP) - GAP + MARGIN
    page = Image.new('RGB', (width, height), (255, 255, 255))
    draw = ImageDraw.Draw(page)
    font_title = ImageFont.truetype('C:/Windows/Fonts/msyhbd.ttc', 22)
    font_sub = ImageFont.truetype('C:/Windows/Fonts/msyh.ttc', 12)
    font_name = ImageFont.truetype('C:/Windows/Fonts/msyhbd.ttc', 13)
    font_meta = ImageFont.truetype('C:/Windows/Fonts/msyh.ttc', 11)
    mode = '深色模式' if dark else '浅色模式'
    draw.text((MARGIN, 14), f'Buffer · 12 时段背景（{mode}，静态示意）', font=font_title, fill=(17, 17, 17))
    draw.text((MARGIN, 46), '数值取自 SkySpecs.kt：底色渐变 + washes（α 已乘 WASH_GAIN=1.35 并压到 0.14–0.34）+ bands + vein + ripples + stars。', font=font_sub, fill=(102, 102, 102))
    mask = rounded_mask(W, H, 12)
    for idx, d in enumerate(SPECS):
        r, c = divmod(idx, COLS)
        x = MARGIN + c * (W + GAP)
        y = CARD_TOP + r * (H + LABEL_H + GAP)
        card = render_card(d, dark)
        page.paste(card, (x, y), mask)
        top = d['darkTop'] if dark else d['top']
        bot = d['darkBottom'] if dark else d['bottom']
        w0 = d['washes'][0]
        wh = w0['dark'] if dark else w0['color']
        draw.text((x, y + H + 7), d['name'], font=font_name, fill=(17, 17, 17))
        draw.text((x, y + H + 23), f'{top} → {bot}', font=font_meta, fill=(90, 90, 90))
        draw.text((x, y + H + 35), f'wash {wh} · α {w0["eff"]:.2f}', font=font_meta, fill=(90, 90, 90))
    page.save(out_path, optimize=True)
    return width, height

if __name__ == '__main__':
    print(make_page(False, 'preview/backdrop-light.png'))
    print(make_page(True, 'preview/backdrop-dark.png'))
