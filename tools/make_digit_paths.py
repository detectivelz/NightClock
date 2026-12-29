"""Build the Bezier outlines for the reference-digit clock styles (BUTANO / GOODGIRL / SERIF).

Each style takes the ten digits 0-9 straight from its reference image (ref/ref_digits_*.png),
traces each digit's silhouette with potrace (pure-Python port, pip install potracer) into smooth
cubic Bezier curves, and writes one compact text asset per style:

    app/src/main/assets/digits/butano.txt
    app/src/main/assets/digits/goodgirl.txt
    app/src/main/assets/digits/serif.txt

Design space of every digit: ink height = 1000 units (nominal digit height, y pointing down),
x = 0 on the cell centre line, y = 0 on the nominal ink top (round digits may overshoot a few
units above/below). The Java side (GlyphPaths) parses these files into android.graphics.Path and
draws them as vectors, so edges stay smooth at every size.

Run from the project root:  python tools/make_digit_paths.py
"""
import os
import numpy as np
from PIL import Image, ImageFilter
import potrace

OUT_DIR = "app/src/main/assets/digits"
UNITS = 1000.0
SUPERSAMPLE = 3.0     # trace at 3x the reference resolution
BLUR = 0.5            # gaussian blur in supersampled px before thresholding (removes pixel steps)


def smoothstep(e0, e1, x):
    t = np.clip((x - e0) / (e1 - e0), 0.0, 1.0)
    return t * t * (3.0 - 2.0 * t)


def alpha_butano(rgb):
    # black digits on orange rgb(255,85,31): the red channel carries the coverage
    return np.clip(1.0 - rgb[..., 0] / 255.0, 0.0, 1.0)


def alpha_goodgirl(rgb):
    # lime background rgb(219,254,108); top row black digits, bottom row light-grey digits
    bg = np.array([219.0, 254.0, 108.0])
    d = np.sqrt(((rgb - bg) ** 2).sum(axis=2))
    out = np.zeros(rgb.shape[:2])
    top = d[:480] / np.sqrt(((np.array([25.0, 23.0, 24.0]) - bg) ** 2).sum())
    bot = d[480:] / np.sqrt(((np.array([210.0, 210.0, 210.0]) - bg) ** 2).sum())
    out[:480] = np.clip(top, 0.0, 1.0)
    out[480:] = np.clip(bot, 0.0, 1.0)
    return out


def alpha_serif(rgb):
    # black digits on white
    lum = rgb.mean(axis=2)
    return np.clip(1.0 - lum / 255.0, 0.0, 1.0)


# style -> source, alpha fn, and the ink box (x0, x1, y0, y1) of every digit 0..9 in the sheet
STYLES = {
    "butano": {
        "src": "ref/ref_digits_butano.png",
        "alpha": alpha_butano,
        "boxes": {
            0: (66, 271, 61, 348), 1: (332, 457, 61, 348), 2: (556, 760, 61, 348),
            3: (812, 1014, 61, 348), 4: (66, 270, 400, 684), 5: (310, 516, 400, 686),
            6: (556, 761, 400, 686), 7: (811, 1014, 400, 684), 8: (66, 272, 735, 1020),
            9: (310, 515, 735, 1019),
        },
    },
    "goodgirl": {
        "src": "ref/ref_digits_goodgirl.png",
        "alpha": alpha_goodgirl,
        "boxes": {
            0: (40, 211, 138, 520), 1: (219, 362, 135, 520), 2: (369, 540, 135, 520),
            3: (548, 719, 135, 522), 4: (728, 898, 135, 520), 5: (40, 210, 538, 922),
            6: (220, 389, 536, 922), 7: (398, 568, 538, 919), 8: (578, 747, 536, 922),
            9: (757, 926, 536, 922),
        },
    },
    "serif": {
        "src": "ref/ref_digits_serif.png",
        "alpha": alpha_serif,
        "boxes": {
            0: (656, 786, 510, 894), 1: (9, 79, 82, 462), 2: (104, 229, 80, 462),
            3: (261, 387, 80, 464), 4: (408, 538, 82, 462), 5: (561, 691, 82, 464),
            6: (16, 146, 510, 894), 7: (172, 305, 512, 892), 8: (330, 460, 510, 894),
            9: (493, 623, 510, 894),
        },
    },
}


def fmt(v):
    s = "%.1f" % v
    if s.endswith(".0"):
        s = s[:-2]
    return "0" if s == "-0" else s


def build(name, cfg):
    rgb = np.asarray(Image.open(cfg["src"]).convert("RGB")).astype(float)
    full = cfg["alpha"](rgb)
    boxes = cfg["boxes"]
    heights = [b[3] - b[2] + 1 for b in boxes.values()]
    h_ref = float(np.median(heights))
    sc = UNITS / h_ref
    # several rows of digits on each sheet: cluster the ink bottoms into row baselines
    bottoms = sorted(b[3] for b in boxes.values())
    clusters = [[bottoms[0]]]
    for v in bottoms[1:]:
        if v - clusters[-1][-1] <= 40:
            clusters[-1].append(v)
        else:
            clusters.append([v])

    def baseline_of(b):
        for c in clusters:
            if c[0] <= b <= c[-1]:
                return float(np.median(c))
        return float(b)

    lines = ["# %s: Bezier outlines for digits 0-9, ink height 1000 units (y down),"
             % name,
             "# x = 0 on the cell centre line, y = 0 on the nominal ink top; M/C/Z path commands"]
    total_segs = 0
    for d in range(10):
        x0, x1, y0, y1 = boxes[d]
        m = 10
        ya, yb = max(0, y0 - m), min(full.shape[0], y1 + 1 + m)
        xa, xb = max(0, x0 - m), min(full.shape[1], x1 + 1 + m)
        crop = np.zeros((yb - ya, xb - xa))
        crop[:, :] = full[ya:yb, xa:xb]
        # keep only this digit: clear anything outside its own box (+2 px for the soft edge)
        keep = np.zeros_like(crop)
        keep[max(0, y0 - 2 - ya):y1 + 3 - ya, max(0, x0 - 2 - xa):x1 + 3 - xa] = 1.0
        crop *= keep
        S = SUPERSAMPLE
        im = Image.fromarray(np.clip(crop * 255.0, 0, 255).astype(np.uint8)).resize(
            (int(round(crop.shape[1] * S)), int(round(crop.shape[0] * S))), Image.BICUBIC)
        im = im.filter(ImageFilter.GaussianBlur(S * BLUR))
        ink = np.asarray(im) > 127
        # potracer treats False as the traced (dark) region -> pass the inverted mask
        curves = potrace.Bitmap(~ink).trace(turdsize=60, alphamax=1.1, opticurve=True, opttolerance=0.8)

        cx_src = (x0 + x1 + 1) / 2.0
        top_edge = baseline_of(y1) + 1.0 - h_ref

        def tr(px, py):
            sx = xa + px / S
            sy = ya + py / S
            return (sx - cx_src) * sc, (sy - top_edge) * sc

        parts = []
        nseg = 0
        for c in curves:
            sx, sy = tr(c.start_point.x, c.start_point.y)
            parts.append("M %s %s" % (fmt(sx), fmt(sy)))
            for seg in c.segments:
                if getattr(seg, "is_corner", False):
                    # corner: both control points sit on the corner vertex (potrace's rounded corner)
                    c1 = c2 = seg.c
                else:
                    c1, c2 = seg.c1, seg.c2
                c1x, c1y = tr(c1.x, c1.y)
                c2x, c2y = tr(c2.x, c2.y)
                ex, ey = tr(seg.end_point.x, seg.end_point.y)
                parts.append("C %s %s %s %s %s %s" % (fmt(c1x), fmt(c1y), fmt(c2x), fmt(c2y), fmt(ex), fmt(ey)))
                nseg += 1
            parts.append("Z")
        total_segs += nseg
        lines.append(str(d))
        lines.append(" ".join(parts))
        print("%s digit %d: %d curves, %d curve segments" % (name, d, len(curves), nseg))

    os.makedirs(OUT_DIR, exist_ok=True)
    out = os.path.join(OUT_DIR, name + ".txt")
    with open(out, "w", encoding="utf-8", newline="\n") as f:
        f.write("\n".join(lines) + "\n")
    print("%s: %d bytes, %d curve segments total" % (name, os.path.getsize(out), total_segs))


if __name__ == "__main__":
    for n, c in STYLES.items():
        build(n, c)
