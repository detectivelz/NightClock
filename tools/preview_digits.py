"""Render assets/digits/*.txt to a PNG so the digit outlines can be inspected without a phone.

Usage (from the project root):
    python tools/preview_digits.py                 -> build/preview_digits.png (all three styles)
    python tools/preview_digits.py goodgirl 0      -> build/preview_goodgirl_0.png (one digit, large)

Path commands in the text assets: M x y, L x y, C x1 y1 x2 y2 x y (cubic Bezier),
Q x1 y1 x2 y2 x3 y3 x4 y4 x y (quintic Bezier), Z. Coordinates are design units (ink height 1000,
y down, x = 0 on the cell centre line, y = 0 on the nominal ink top).
"""
import io
import os
import sys

import numpy as np


def parse(path_line):
    """Returns a list of contours; each contour is an (N, 2) polyline (flattened curves)."""
    t = path_line.split()
    i = 0
    contours = []
    cur = None
    p0 = None
    while i < len(t):
        c = t[i]
        i += 1
        if c == "M":
            p0 = np.array([float(t[i]), float(t[i + 1])]); i += 2
            cur = [p0]
            contours.append(cur)
        elif c == "L":
            p = np.array([float(t[i]), float(t[i + 1])]); i += 2
            cur.append(p); p0 = p
        elif c == "C":
            v = np.array([float(x) for x in t[i:i + 6]]).reshape(3, 2); i += 6
            tt = np.linspace(0, 1, 17)[1:, None]
            mt = 1 - tt
            cur.extend(mt ** 3 * p0 + 3 * mt ** 2 * tt * v[0] + 3 * mt * tt ** 2 * v[1] + tt ** 3 * v[2])
            p0 = v[2]
        elif c == "Q":
            v = np.array([float(x) for x in t[i:i + 10]]).reshape(5, 2); i += 10
            tt = np.linspace(0, 1, 33)[1:, None]
            mt = 1 - tt
            cur.extend(mt ** 5 * p0 + 5 * mt ** 4 * tt * v[0] + 10 * mt ** 3 * tt ** 2 * v[1]
                       + 10 * mt ** 2 * tt ** 3 * v[2] + 5 * mt * tt ** 4 * v[3] + tt ** 5 * v[4])
            p0 = v[4]
        elif c == "Z":
            pass
    return [np.array(c) for c in contours]


# digit advance / ink height for the three reference-digit styles (same as ClockView.java)
STYLE_DW = {"butano": 0.865, "goodgirl": 0.4644, "serif": 0.4125}


def load(path):
    digits = {}
    pending = None
    with io.open(path, encoding="utf-8") as f:
        for line in f:
            line = line.strip()
            if not line or line.startswith("#"):
                continue
            if pending is None:
                pending = int(line[0])
            else:
                digits[pending] = parse(line)
                pending = None
    return digits


def render(digits, sequence, out_png, height_px=900, dw=0.62, gap=0.06):
    """Lays the digits out left to right (slot width dw * 1000) and rasterises with matplotlib Agg."""
    import matplotlib
    matplotlib.use("Agg")
    import matplotlib.pyplot as plt
    from matplotlib.path import Path
    from matplotlib.patches import PathPatch

    total_w = (len(sequence) * (dw + gap) + gap) * 1000.0
    pad = 80.0
    w_units = total_w + 2 * pad
    h_units = 1000.0 + 2 * pad
    fig = plt.figure(figsize=(w_units / 1000.0 * height_px / 1000.0 * (1000.0 / 1000.0) * 1.0,
                               h_units / 1000.0 * height_px / 1000.0), dpi=100)
    # simpler: fixed data-to-pixel scale
    plt.close(fig)
    px_per_unit = height_px / 1000.0
    fig = plt.figure(figsize=(w_units * px_per_unit / 100.0, h_units * px_per_unit / 100.0), dpi=100)
    ax = fig.add_axes([0, 0, 1, 1])
    ax.set_xlim(-pad, w_units - pad)
    ax.set_ylim(h_units - pad, -pad)  # y down
    ax.set_aspect("equal")
    ax.axis("off")
    fig.patch.set_facecolor("white")
    for k, ch in enumerate(sequence):
        contours = digits[int(ch)]
        x_off = (gap + k * (dw + gap)) * 1000.0 + dw * 500.0
        verts = []
        codes = []
        for c in contours:
            verts.extend(c + np.array([x_off, 0.0]))
            codes.extend([Path.MOVETO] + [Path.LINETO] * (len(c) - 1))
        if not verts:
            continue
        p = Path(np.array(verts), codes)
        ax.add_patch(PathPatch(p, facecolor="black", edgecolor="none", antialiased=True))
    fig.savefig(out_png, dpi=100, facecolor="white")
    plt.close(fig)


def main():
    root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    digits_dir = os.path.join(root, "app", "src", "main", "assets", "digits")
    out_dir = os.path.join(root, "build")
    os.makedirs(out_dir, exist_ok=True)
    if len(sys.argv) >= 3:
        name = sys.argv[1]
        seq = sys.argv[2]
        digits = load(os.path.join(digits_dir, name + ".txt"))
        out = os.path.join(out_dir, "preview_%s_%s.png" % (name, seq))
        render(digits, seq, out, dw=STYLE_DW.get(name, 0.62))
        print(out)
    else:
        for name in ["butano", "goodgirl", "serif"]:
            digits = load(os.path.join(digits_dir, name + ".txt"))
            out = os.path.join(out_dir, "preview_%s.png" % name)
            render(digits, "0123456789", out, height_px=300, dw=STYLE_DW.get(name, 0.62))
            print(out)


if __name__ == "__main__":
    main()
