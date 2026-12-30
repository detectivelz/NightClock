"""Verify the continuity of the generated digit outlines (assets/digits/*.txt).

Every contour is a sequence of quintic Bezier segments. Adjacent segments that are part of the same
G3 spline arc must match in tangent direction (G1), curvature (G2) and the derivative of curvature
with respect to arc length (G3) at their joint; real type-design corners are G0 joints (tangent
direction changes) and are counted separately.

Usage (from the project root):  python tools/check_g3.py
"""
import io
import math
import os

import numpy as np


def derivs_at_start(P):
    """B'(0), B''(0), B'''(0) of a quintic Bezier with control points P[0..5]."""
    d1 = 5.0 * (P[1] - P[0])
    d2 = 20.0 * (P[2] - 2 * P[1] + P[0])
    d3 = 60.0 * (P[3] - 3 * P[2] + 3 * P[1] - P[0])
    return d1, d2, d3


def eval_derivs(P, t):
    mt = 1 - t
    # de Casteljau for value, derivative and second derivative via blossom-free formulas
    w1 = [5 * mt ** 4, 20 * mt ** 3 * t, 30 * mt ** 2 * t ** 2, 20 * mt * t ** 3, 5 * t ** 4]      # B'
    d1 = np.zeros(2)
    for i in range(5):
        d1 += w1[i] * (P[i + 1] - P[i])
    w2 = [20 * mt ** 3, 60 * mt ** 2 * t, 60 * mt * t ** 2, 20 * t ** 3]                          # B''
    d2 = np.zeros(2)
    for i in range(4):
        d2 += w2[i] * (P[i + 2] - 2 * P[i + 1] + P[i])
    return d1, d2


def curvature_at(P, t):
    d1, d2 = eval_derivs(P, t)
    sp = float(np.hypot(d1[0], d1[1]))
    if sp < 1e-12:
        return 0.0, 0.0
    k = (d1[0] * d2[1] - d1[1] * d2[0]) / (sp ** 3)
    return k, sp


def kappa_and_slope(P, t, eps=1e-4):
    k0, sp = curvature_at(P, t)
    if t < 0.5:
        k1, _ = curvature_at(P, t + eps)
        return k0, (k1 - k0) / (sp * eps)
    k1, _ = curvature_at(P, t - eps)
    return k0, (k0 - k1) / (sp * eps)


def parse_contours(path):
    contours = []
    pending = None
    lines = [l.strip() for l in io.open(path, encoding="utf-8") if l.strip() and not l.startswith("#")]
    for k in range(0, len(lines), 2):
        d = lines[k]
        t = lines[k + 1].split()
        i = 0
        while i < len(t):
            c = t[i]
            i += 1
            if c == "M":
                cur = np.array([float(t[i]), float(t[i + 1])])
                i += 2
                segs = []
                contours.append((d, cur, segs))
            elif c == "Q":
                v = np.array([float(x) for x in t[i:i + 10]]).reshape(5, 2)
                i += 10
                P = np.vstack([cur, v])
                segs.append(P)
                cur = v[4]
            elif c == "L":
                p = np.array([float(t[i]), float(t[i + 1])])
                i += 2
                P = np.vstack([cur, cur + (p - cur) * np.array([0.2, 0.4, 0.6, 0.8, 1.0])[:, None]])
                segs.append(P)
                cur = p
            elif c == "C":
                v = np.array([float(x) for x in t[i:i + 6]]).reshape(3, 2)
                i += 6
                cur = v[2]
            elif c == "Z":
                pass
    return contours


def main():
    root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    ddir = os.path.join(root, "app", "src", "main", "assets", "digits")
    for name in ["butano", "goodgirl", "serif"]:
        cs = parse_contours(os.path.join(ddir, name + ".txt"))
        joins = 0
        corners = 0
        bad1 = bad2 = bad3 = 0
        max_ang = 0.0
        max_dk = 0.0
        max_dks = 0.0
        worst = None
        nsegs = 0
        for d, start, segs in cs:
            nsegs += len(segs)
            n = len(segs)
            idxs = range(n) if n > 1 else []
            for j in idxs:
                A = segs[j]
                B = segs[(j + 1) % n]
                # closing join of a loop only when the contour really closes (end == contour start)
                if j == n - 1:
                    if np.hypot(*(A[5] - segs[0][0])) > 1e-3:
                        continue
                # tangential continuity
                ta = 5.0 * (A[5] - A[4])
                tb = 5.0 * (B[1] - B[0])
                na, nb = np.hypot(*ta), np.hypot(*tb)
                if na < 1e-9 or nb < 1e-9:
                    continue
                cosang = max(-1.0, min(1.0, float(np.dot(ta, tb) / (na * nb))))
                ang = math.degrees(math.acos(cosang))
                joins += 1
                if ang > 0.5:
                    corners += 1          # real corner (G0) of the type design
                    continue
                max_ang = max(max_ang, ang)
                if ang > 0.02:
                    bad1 += 1
                ka, dka = kappa_and_slope(A, 1.0)
                kb, dkb = kappa_and_slope(B, 0.0)
                dk = abs(ka - kb)
                scale = max(abs(ka), abs(kb), 1.0 / 200.0)
                max_dk = max(max_dk, dk / scale)
                if dk / scale > 0.01:
                    bad2 += 1
                dks = abs(dka - dkb) / max(scale, 1e-6)
                max_dks = max(max_dks, dks)
                if dks > 0.05:
                    bad3 += 1
                    if worst is None:
                        worst = (d, ang, ka, kb, dka, dkb)
        print("%-8s segments %4d  joints %4d  G0 corners %3d  smooth joints %4d" % (name, nsegs, joins, corners, joins - corners))
        print("         smooth joints: max tangent mismatch %.5f deg  | max |dkappa|/scale %.5f  | max |dkappa/ds|/scale %.5f" % (max_ang, max_dk, max_dks))
        print("         joints exceeding 0.02 deg: %d, 1%% curvature: %d, 5%% curvature slope: %d" % (bad1, bad2, bad3))
        if worst:
            print("         worst:", worst)


if __name__ == "__main__":
    main()
