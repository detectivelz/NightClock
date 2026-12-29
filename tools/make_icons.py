import math, os, sys
from PIL import Image, ImageDraw

base = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src", "main", "res")
sizes = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}

def render(size):
    ss = 8
    S = size * ss
    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    # rounded square dark background
    r = int(S * 0.22)
    d.rounded_rectangle([0, 0, S - 1, S - 1], radius=r, fill=(8, 12, 20, 255))
    # subtle radial-ish inner border
    b = int(S * 0.035)
    d.rounded_rectangle([b, b, S - 1 - b, S - 1 - b], radius=int(r * 0.82), outline=(30, 42, 60, 255), width=int(S * 0.012))
    cx = cy = S / 2.0
    # dial
    R = S * 0.30
    w = S * 0.055
    d.ellipse([cx - R, cy - R, cx + R, cy + R], outline=(255, 255, 255, 255), width=int(w))
    # ticks
    blue = (170, 199, 255, 255)
    tw = S * 0.03
    for i in range(12):
        a = i * math.pi / 6
        r1, r2 = R * 0.80, R * 0.90
        d.line([cx + math.sin(a) * r1, cy - math.cos(a) * r1, cx + math.sin(a) * r2, cy - math.cos(a) * r2], fill=blue, width=int(tw if i % 3 else tw * 1.6))
    # hands (10:10-ish, 9:00-ish?) draw 10:08
    hw = S * 0.05
    d.line([cx, cy, cx + R * 0.42, cy - R * 0.42], fill=(255, 255, 255, 255), width=int(hw))
    d.line([cx, cy, cx - R * 0.58, cy - R * 0.22], fill=(255, 255, 255, 255), width=int(hw))
    d.line([cx, cy, cx + R * 0.70, cy + R * 0.10], fill=blue, width=int(hw * 0.72))
    # round caps via circles at ends
    cap = hw / 2.0
    for (x, y, rr, c) in [(cx + R * 0.42, cy - R * 0.42, cap, (255, 255, 255, 255)),
                          (cx - R * 0.58, cy - R * 0.22, cap, (255, 255, 255, 255)),
                          (cx + R * 0.70, cy + R * 0.10, cap * 0.72, blue)]:
        d.ellipse([x - rr, y - rr, x + rr, y + rr], fill=c)
    hub = S * 0.045
    d.ellipse([cx - hub, cy - hub, cx + hub, cy + hub], fill=(255, 255, 255, 255))
    d.ellipse([cx - hub * 0.38, cy - hub * 0.38, cx + hub * 0.38, cy + hub * 0.38], fill=(8, 12, 20, 255))
    return img.resize((size, size), Image.LANCZOS)

for dens, px in sizes.items():
    out_dir = os.path.join(base, "mipmap-" + dens)
    os.makedirs(out_dir, exist_ok=True)
    render(px).save(os.path.join(out_dir, "ic_launcher.png"))
    print("wrote", dens, px)
