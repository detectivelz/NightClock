"""Build the G3-continuous Bezier outlines for the reference-digit clock styles
(BUTANO / GOODGIRL / SERIF).

Each style takes the ten digits 0-9 straight from its reference image (ref/ref_digits_*.png):

  1. the digit's coverage alpha is computed from the RGB image, upsampled 4x (bicubic) and
     lightly blurred so the silhouette edge is a smooth sub-pixel level set;
  2. the 0.5 iso-contour is extracted with marching squares (closed loops: outer outline + holes);
  3. sharp corners are detected with a two-scale turning-angle test; the contour is split there
     (corners are real features of the type design and stay G0 points);
  4. every smooth arc between corners (or the whole closed loop when there is no corner) is
     fitted with a least-squares QUINTIC B-spline (degree 5, simple knots) with adaptive knot
     refinement. A degree-5 B-spline is C4, hence G3-continuous (tangent, curvature and the
     derivative of curvature all match at every joint); closed loops use a periodic fit;
  5. each knot span of the B-spline is written as an exact quintic Bezier (power -> Bernstein),
     one text asset per style:

    app/src/main/assets/digits/butano.txt
    app/src/main/assets/digits/goodgirl.txt
    app/src/main/assets/digits/serif.txt

Design space of every digit: ink height = 1000 units (nominal digit height, y pointing down),
x = 0 on the cell centre line, y = 0 on the nominal ink top (round digits may overshoot a few
units above/below). Path commands: M x y (start contour), Q x1 y1 x2 y2 x3 y3 x4 y4 x y (quintic
Bezier, 4 control points + end point), Z (close). The Java side (GlyphPaths) reads the quintics
and subdivides each one into cubic Hermite pieces for android.graphics.Path.

Run from the project root:  python tools/make_digit_paths.py
"""
import math
import os

import numpy as np
from PIL import Image, ImageFilter
from scipy.interpolate import BSpline, PPoly

OUT_DIR = "app/src/main/assets/digits"
UNITS = 1000.0
SUPERSAMPLE = 4.0     # extract the level set at 4x the reference resolution
BLUR = 0.55           # gaussian blur (supersampled px = BLUR * SUPERSAMPLE) before thresholding
DEG = 5               # quintic B-spline: C4 continuous -> G3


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
        # corner / fit parameters (design units, degrees)
        "corner": dict(w1=10.0, w2=28.0, ang1=40.0, ratio=0.58, trim=14.0),
        "presmooth": 24.0, "span0": 120.0, "tol": 2.0,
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
        "corner": dict(w1=7.0, w2=22.0, ang1=38.0, ratio=0.66, trim=10.0),
        "presmooth": 3.0, "span0": 90.0, "tol": 1.8,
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
        "corner": dict(w1=5.0, w2=16.0, ang1=22.0, ratio=0.64, trim=6.0),
        "presmooth": 1.5, "span0": 85.0, "tol": 1.4,
    },
}


# ----------------------------------------------------------------------------- iso-contour


def marching_squares(field, level=0.5):
    """Closed level-set loops of a 2D float field. Returns a list of (N, 2) arrays in pixel coords."""
    F = np.pad(field.astype(float), 1, mode="constant", constant_values=0.0)
    H, W = F.shape
    inside = F > level

    def h_point(r, c):
        a, b = F[r, c], F[r, c + 1]
        return (c + (level - a) / (b - a), float(r))

    def v_point(r, c):
        a, b = F[r, c], F[r + 1, c]
        return (float(c), r + (level - a) / (b - a))

    def key_pos(key):
        kind, r, c = key
        p = h_point(r, c) if kind == "h" else v_point(r, c)
        return (p[0] - 1.0, p[1] - 1.0)

    adj = {}

    def link(a, b):
        adj.setdefault(a, []).append(b)
        adj.setdefault(b, []).append(a)

    tl = inside[:-1, :-1]
    tr = inside[:-1, 1:]
    br = inside[1:, 1:]
    bl = inside[1:, :-1]
    code = (tl.astype(np.uint8) << 3) | (tr.astype(np.uint8) << 2) | (br.astype(np.uint8) << 1) | bl.astype(np.uint8)
    center = (F[:-1, :-1] + F[:-1, 1:] + F[1:, 1:] + F[1:, :-1]) * 0.25
    rows, cols = np.nonzero((code != 0) & (code != 15))
    for r, c in zip(rows.tolist(), cols.tolist()):
        k = int(code[r, c])
        T = ("h", r, c)
        B = ("h", r + 1, c)
        L = ("v", r, c)
        R = ("v", r, c + 1)
        cen = bool(center[r, c] > level)
        if k == 1:
            links = [(L, B)]
        elif k == 2:
            links = [(B, R)]
        elif k == 3:
            links = [(L, R)]
        elif k == 4:
            links = [(R, T)]
        elif k == 5:
            links = [(T, L), (B, R)] if cen else [(T, R), (L, B)]
        elif k == 6:
            links = [(T, B)]
        elif k == 7:
            links = [(T, L)]
        elif k == 8:
            links = [(T, L)]
        elif k == 9:
            links = [(T, B)]
        elif k == 10:
            links = [(T, R), (L, B)] if cen else [(T, L), (B, R)]
        elif k == 11:
            links = [(T, R)]
        elif k == 12:
            links = [(L, R)]
        elif k == 13:
            links = [(B, R)]
        elif k == 14:
            links = [(L, B)]
        else:
            links = []
        for a, b in links:
            link(a, b)

    loops = []
    visited = set()
    for start in list(adj.keys()):
        if start in visited:
            continue
        # walk the chain: every edge point has degree 2 (closed loops)
        chain = [start]
        visited.add(start)
        prev = None
        cur = start
        while True:
            nxts = adj[cur]
            nxt = nxts[0] if nxts[0] != prev else (nxts[1] if len(nxts) > 1 else None)
            if nxt is None or nxt == start:
                break
            if nxt in visited:
                # cannot happen for clean level sets; break defensively
                break
            chain.append(nxt)
            visited.add(nxt)
            prev, cur = cur, nxt
        if len(chain) >= 4:
            pts = np.array([key_pos(k) for k in chain], dtype=float)
            loops.append(pts)
    return loops


def signed_area(P):
    x, y = P[:, 0], P[:, 1]
    return 0.5 * float(np.sum(x * np.roll(y, -1) - np.roll(x, -1) * y))


def point_in_poly(pt, P):
    """Even-odd ray casting test (pt strictly inside the closed polygon P)."""
    x, y = pt
    xs, ys = P[:, 0], P[:, 1]
    x2, y2 = np.roll(xs, -1), np.roll(ys, -1)
    cond = ((ys > y) != (y2 > y))
    xint = xs + (y - ys) * (x2 - xs) / np.where(y2 == ys, 1.0, (y2 - ys))
    return bool(np.sum(cond & (x < xint)) % 2 == 1)


def orient_loops(loops):
    """Outer loops get positive signed area, holes (inside an odd number of other loops) negative —
    consistent orientation so both non-zero and even-odd fill rules render the holes correctly."""
    out = []
    for i, P in enumerate(loops):
        depth = 0
        for j, Q in enumerate(loops):
            if i != j and point_in_poly(P[0], Q):
                depth += 1
        a = signed_area(P)
        if (a > 0) != (depth % 2 == 0):
            P = P[::-1].copy()
        out.append(P)
    return out


def resample_closed(P, ds):
    """Uniform arc-length resampling of a closed polyline."""
    Q = np.vstack([P, P[:1]])
    seg = np.sqrt(((Q[1:] - Q[:-1]) ** 2).sum(axis=1))
    s = np.concatenate([[0.0], np.cumsum(seg)])
    L = float(s[-1])
    n = max(12, int(round(L / ds)))
    t = np.linspace(0.0, L, n, endpoint=False)
    x = np.interp(t, s, Q[:, 0])
    y = np.interp(t, s, Q[:, 1])
    return np.stack([x, y], axis=1), L


def smooth_closed(P, sigma, ds):
    """Gaussian smoothing along arc length (circular) — drops small outline wobbles (e.g. the dab
    scallops of the marker reference) while keeping the overall shape."""
    if sigma <= 0.0:
        return P
    k = max(1, int(round(3.0 * sigma / ds)))
    x = np.arange(-k, k + 1) * ds
    w = np.exp(-0.5 * (x / sigma) ** 2)
    w /= w.sum()
    out = np.zeros_like(P)
    for j in range(P.shape[1]):
        col = np.concatenate([P[-k:, j], P[:, j], P[:k, j]])
        out[:, j] = np.convolve(col, w, mode="valid")
    return out


# ----------------------------------------------------------------------------- quintic fit


def _bernstein_to_bezier(c, h):
    """Power-basis coefficients c[0..5] on s in [0, h] -> quintic Bezier control points on t in [0, 1]."""
    a = np.array([c[j] * (h ** j) for j in range(6)], dtype=float)   # coefficients of t^j
    comb = [[math.comb(k, j) / math.comb(5, j) for j in range(k + 1)] for k in range(6)]
    b = np.zeros(6)
    for k in range(6):
        b[k] = sum(comb[k][j] * a[j] for j in range(k + 1))
    return b


def _power_to_bezier(pp, interval_index):
    """Returns 6 quintic Bezier control points (6, 2) for one PPoly interval."""
    h = pp.x[interval_index + 1] - pp.x[interval_index]
    c = pp.c[:, interval_index]    # shape (6, 2) highest power first -> convert order
    out = np.zeros((6, 2))
    for dim in range(2):
        cc = c[::-1, dim]          # cc[j] multiplies s^j
        out[:, dim] = _bernstein_to_bezier(cc, h)
    return out


def _spline_to_beziers(t, c, interval_filter=None):
    """Exact quintic Bezier control points (list of (6, 2) arrays) for each knot span of the spline."""
    pp0 = PPoly.from_spline(BSpline(t, c[:, 0], DEG))
    pp1 = PPoly.from_spline(BSpline(t, c[:, 1], DEG))
    n = pp0.c.shape[1]
    out = []
    for j in range(n):
        h = pp0.x[j + 1] - pp0.x[j]
        if h <= 1e-9:               # repeated knots -> zero-width intervals emitted by PPoly
            continue
        if interval_filter is not None and not interval_filter(pp0.x[j], pp0.x[j + 1]):
            continue
        b = np.zeros((6, 2))
        b[:, 0] = _bernstein_to_bezier(pp0.c[::-1, j], h)
        b[:, 1] = _bernstein_to_bezier(pp1.c[::-1, j], h)
        out.append(b)
    return out, pp0.x


def _bezier_eval(b, t):
    """Evaluate a quintic Bezier (6 control points) at parameter t in [0,1]."""
    mt = 1.0 - t
    w = [mt ** 5, 5 * mt ** 4 * t, 10 * mt ** 3 * t ** 2, 10 * mt ** 2 * t ** 3, 5 * mt * t ** 4, t ** 5]
    return sum(wi * bi for wi, bi in zip(w, b))


def fit_open(pts, n_spans):
    """Clamped quintic B-spline least-squares fit; first/last control points = pts[0] / pts[-1]."""
    m = len(pts)
    d = np.sqrt(((pts[1:] - pts[:-1]) ** 2).sum(axis=1))
    u = np.concatenate([[0.0], np.cumsum(d)])
    u = u / u[-1]
    n_ctrl = n_spans + DEG
    interior = np.linspace(0.0, 1.0, n_spans + 1)[1:-1]
    t = np.concatenate([np.zeros(DEG + 1), interior, np.ones(DEG + 1)])
    A = BSpline.design_matrix(u, t, DEG).toarray()
    fixed0 = pts[0]
    fixed1 = pts[-1]
    rhs = pts - np.outer(A[:, 0], fixed0) - np.outer(A[:, -1], fixed1)
    Amid = A[:, 1:-1]
    n_mid = Amid.shape[1]
    if A.shape[0] < n_mid + 2:
        # very short arc with fewer data samples than unknowns: ridge toward the straight chord so the
        # curve still passes through the samples without inventing loops
        prior = np.array([fixed0 + (fixed1 - fixed0) * ((j + 1.0) / (n_ctrl - 1.0)) for j in range(n_mid)])
        lam = math.sqrt(0.03)
        Aaug = np.vstack([Amid, lam * np.eye(n_mid)])
        baug = np.vstack([rhs, lam * prior])
        c_mid, *_ = np.linalg.lstsq(Aaug, baug, rcond=None)
    else:
        c_mid, *_ = np.linalg.lstsq(Amid, rhs, rcond=None)
    c = np.vstack([fixed0, c_mid, fixed1])
    # error at the data parameters and a slightly denser sample of the same span
    uu = np.linspace(0.0, 1.0, 4 * m)
    S = BSpline(t, c, DEG)(uu)
    # distance from each data point to the nearest densely sampled curve point (coarse but sufficient)
    from scipy.spatial import cKDTree
    err = cKDTree(S).query(pts)[0]
    return t, c, float(err.max()), float(np.sqrt((err ** 2).mean()))


def fit_periodic(pts, n_spans):
    """Periodic (closed, C4 everywhere) quintic B-spline least-squares fit via a tripled domain."""
    m = len(pts)
    # pts are uniformly spaced along the loop -> parameter u_i = i / m
    u = np.arange(m, dtype=float) / m
    shifts = (-1.0, 0.0, 1.0)
    U = np.concatenate([u + s for s in shifts])
    Pts = np.vstack([pts for _ in shifts])
    # open uniform B-spline over [-1, 2] with N spans per unit interval, clamped far from [0,1]
    h = 1.0 / n_spans
    n_interior_total = 3 * n_spans - 1
    interior = -1.0 + h * np.arange(1, n_interior_total + 1)
    t = np.concatenate([np.full(DEG + 1, -1.0), interior, np.full(DEG + 1, 2.0)])
    A = BSpline.design_matrix(U, t, DEG).toarray()
    c, *_ = np.linalg.lstsq(A, Pts, rcond=None)
    spl = BSpline(t, c, DEG)
    segs, xs = _spline_to_beziers(t, c, lambda a, b: a >= -1e-7 and b <= 1.0 + 1e-7)
    # error: sample the fitted spline over one period densely and query nearest distance
    uu = np.linspace(0.0, 1.0, 4 * m)
    S = spl(uu)
    from scipy.spatial import cKDTree
    err = cKDTree(S).query(pts)[0]
    return segs, float(err.max()), float(np.sqrt((err ** 2).mean()))


def straight_quintic(p0, p1):
    return np.array([p0 + (p1 - p0) * (k / 5.0) for k in range(6)])


def fit_arc(pts, span0, tol):
    """Adaptive fit of an open arc. Returns (segments as list of 6x2 Bezier arrays, err)."""
    d = np.sqrt(((pts[1:] - pts[:-1]) ** 2).sum(axis=1))
    L = float(d.sum())
    if len(pts) < 3 or L < 4.0:
        return [straight_quintic(pts[0], pts[-1])], 0.0
    m = len(pts)
    n = max(1, int(round(L / span0)))
    n = min(n, max(1, m - 5))
    nmax = max(n, min(int(math.ceil(L / 9.0)), max(1, m - 5)))
    best = None
    for _ in range(20):
        t, c, emax, erms = fit_open(pts, n)
        # PPoly intervals: t[DEG] .. t[n_ctrl] -> n spans
        segs, _ = _spline_to_beziers(t, c)
        best = (segs, emax, erms, n)
        if emax <= tol or n >= nmax:
            break
        n = min(nmax, max(n + 1, int(math.ceil(n * 1.35))))
    return best[0], best[1]


# ----------------------------------------------------------------------------- corners


def detect_corners(P, ds, w1, w2, ang1, ratio):
    """Two-scale turning test. Returns list of (sample index, wide-window turn angle) for each corner.

    A corner turns the tangent by more than `ang1` within the narrow window w1, and that turn is
    concentrated (not the steady turn of a round arc: |T1| >= ratio * |T2| where T2 is the turn
    over the wider window w2). Tightly spaced cusps (marker dabs of BUTANO) make T2 cancel while
    T1 stays large, so they are kept as G0 corners too."""
    n = len(P)
    k1 = max(1, int(round(w1 / ds)))
    k2 = max(2, int(round(w2 / ds)))

    def turn(k):
        a = P - np.roll(P, k, axis=0)          # incoming over k samples: P[i] - P[i-k]
        b = np.roll(P, -k, axis=0) - P         # outgoing: P[i+k] - P[i]
        cross = a[:, 0] * b[:, 1] - a[:, 1] * b[:, 0]
        dot = a[:, 0] * b[:, 0] + a[:, 1] * b[:, 1]
        return np.degrees(np.arctan2(cross, dot))

    T1 = turn(k1)
    T2 = turn(k2)
    cand = (np.abs(T1) > ang1) & (np.abs(T1) >= ratio * np.abs(T2))
    # group contiguous candidates (cyclic)
    idx = np.nonzero(cand)[0]
    if len(idx) == 0:
        return []
    groups = []
    cur = [idx[0]]
    for a in idx[1:]:
        if a == cur[-1] + 1:
            cur.append(a)
        else:
            groups.append(cur)
            cur = [a]
    groups.append(cur)
    # merge wrap-around group
    if len(groups) > 1 and groups[0][0] == 0 and groups[-1][-1] == n - 1:
        groups[0] = groups[-1] + groups[0]
        groups.pop()
    corners = []
    for g in groups:
        g = np.array(g)
        j = int(g[np.argmax(np.abs(T1[g]))])
        if abs(T1[j]) < ang1 * 1.1:
            continue
        corners.append((j, float(T2[g[len(g) // 2]])))
    # sort by index
    corners.sort()
    return corners


# ----------------------------------------------------------------------------- per-digit build


def fmt(v):
    s = "%.4f" % v
    s = s.rstrip("0").rstrip(".")
    return "0" if s in ("-0", "") else s


def build_digit(name, d, cfg, full, x0, x1, y0, y1, cx_src, top_edge, sc):
    m = 10
    ya, yb = max(0, y0 - m), min(full.shape[0], y1 + 1 + m)
    xa, xb = max(0, x0 - m), min(full.shape[1], x1 + 1 + m)
    crop = np.zeros((yb - ya, xb - xa))
    crop[:, :] = full[ya:yb, xa:xb]
    keep = np.zeros_like(crop)
    keep[max(0, y0 - 2 - ya):y1 + 3 - ya, max(0, x0 - 2 - xa):x1 + 3 - xa] = 1.0
    crop *= keep
    S = SUPERSAMPLE
    im = Image.fromarray(np.clip(crop * 255.0, 0, 255).astype(np.uint8)).resize(
        (int(round(crop.shape[1] * S)), int(round(crop.shape[0] * S))), Image.BICUBIC)
    im = im.filter(ImageFilter.GaussianBlur(S * BLUR))
    field = np.asarray(im).astype(float) / 255.0

    loops = marching_squares(field, 0.5)

    def tr(px, py):
        sx = xa + px / S
        sy = ya + py / S
        return (sx - cx_src) * sc, (sy - top_edge) * sc

    cp = cfg["corner"]
    ds = 2.0
    raw = []
    for lp in loops:
        pts = np.array([tr(x, y) for x, y in lp])
        area = signed_area(pts)
        if abs(area) < 140.0:      # specks / tiny noise loops
            continue
        raw.append(pts)
    raw = orient_loops(raw)
    contours = []
    for pts in raw:
        P, L = resample_closed(pts, ds)
        P = smooth_closed(P, cfg.get("presmooth", 0.0), ds)
        corners = detect_corners(P, L / len(P), cp["w1"], cp["w2"], cp["ang1"], cp["ratio"])
        segs_all = []               # list of (start_point, [bezier ...])
        if not corners:
            n = max(8, int(round(L / cfg["span0"])))
            nmax = max(n, int(math.ceil(L / 9.0)))
            segs = None
            emax = 0.0
            for _ in range(20):
                segs, emax, erms = fit_periodic(P, n)
                if emax <= cfg["tol"] or n >= nmax:
                    break
                n = min(nmax, max(n + 1, int(math.ceil(n * 1.3))))
            contours.append((segs, "loop", len(segs), emax))
        else:
            nc = len(P)
            trim = max(1, int(round(cp["trim"] / ds)))
            parts = []
            emax = 0.0
            for ci in range(len(corners)):
                a = corners[ci][0]
                b = corners[(ci + 1) % len(corners)][0]
                # sample indices strictly between a+trim and b-trim walking forward (mod nc)
                i0 = a + trim
                i1 = b - trim
                if b <= a:
                    i1 += nc
                if i1 < i0:
                    i1 = i0
                mids = [P[i % nc] for i in range(i0, i1 + 1)]
                arc = np.vstack([P[a:a + 1], np.array(mids), P[b % nc:b % nc + 1]])
                # drop consecutive duplicates
                keepmask = np.ones(len(arc), dtype=bool)
                keepmask[1:] = np.sqrt(((arc[1:] - arc[:-1]) ** 2).sum(axis=1)) > 1e-6
                arc = arc[keepmask]
                segs, e = fit_arc(arc, cfg["span0"], cfg["tol"])
                emax = max(emax, e)
                parts.append((P[a], segs))
            contours.append((parts, "corners", len(corners), emax))

    parts_out = []
    total_q = 0
    for item in contours:
        if item[1] == "loop":
            segs = item[0]
            b0 = segs[0][0]
            parts_out.append("M %s %s" % (fmt(b0[0]), fmt(b0[1])))
            for b in segs:
                parts_out.append("Q " + " ".join("%s %s" % (fmt(p[0]), fmt(p[1])) for p in b[1:]))
                total_q += 1
            parts_out.append("Z")
        else:
            parts = item[0]
            first = True
            for start_pt, segs in parts:
                # segs[0][0] == start_pt (clamped)
                if first:
                    parts_out.append("M %s %s" % (fmt(start_pt[0]), fmt(start_pt[1])))
                    first = False
                for b in segs:
                    parts_out.append("Q " + " ".join("%s %s" % (fmt(p[0]), fmt(p[1])) for p in b[1:]))
                    total_q += 1
            parts_out.append("Z")
    info = "; ".join("%s c=%d q=%d err=%.2f" % (it[1], it[2], (len(it[0]) if it[1] == "loop" else sum(len(s) for _, s in it[0])), it[3]) for it in contours)
    return " ".join(parts_out), total_q, info


def build(name, cfg):
    rgb = np.asarray(Image.open(cfg["src"]).convert("RGB")).astype(float)
    full = cfg["alpha"](rgb)
    boxes = cfg["boxes"]
    heights = [b[3] - b[2] + 1 for b in boxes.values()]
    h_ref = float(np.median(heights))
    sc = UNITS / h_ref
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

    lines = ["# %s: G3-continuous (quintic B-spline) Bezier outlines for digits 0-9, ink height 1000 units" % name,
             "# (y down), x = 0 on the cell centre line, y = 0 on the nominal ink top; M/Q/Z commands,",
             "# Q = quintic Bezier (4 control points + end point)"]
    total_q = 0
    for d in range(10):
        x0, x1, y0, y1 = boxes[d]
        cx_src = (x0 + x1 + 1) / 2.0
        top_edge = baseline_of(y1) + 1.0 - h_ref
        path, q, info = build_digit(name, d, cfg, full, x0, x1, y0, y1, cx_src, top_edge, sc)
        total_q += q
        lines.append(str(d))
        lines.append(path)
        print("%s digit %d: %s  (%d quintic segments)" % (name, d, info, q))

    os.makedirs(OUT_DIR, exist_ok=True)
    out = os.path.join(OUT_DIR, name + ".txt")
    with open(out, "w", encoding="utf-8", newline="\n") as f:
        f.write("\n".join(lines) + "\n")
    print("%s: %d bytes, %d quintic segments total" % (name, os.path.getsize(out), total_q))


if __name__ == "__main__":
    which = os.sys.argv[1:] or list(STYLES.keys())
    for n in which:
        build(n, STYLES[n])
