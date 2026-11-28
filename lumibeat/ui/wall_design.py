"""Procedural rendering of the real living-room wall (used by the simulator).

Design "slats" reproduces the installation: walnut acoustic slat panels with black felt
gaps on both sides, a white chimney breast in the middle, the black fireplace opening,
a grey stone block under it and a light-oak slatted base down to the floor, a plain light
wall at the right edge.  Everything is derived from the editable wall geometry.
"""
from __future__ import annotations

import numpy as np
from PySide6.QtGui import QImage

from ..core.config import Config
from ..core.geometry import fireplace_rect


def _smooth_noise(n: int, scale: float, rng) -> np.ndarray:
    k = max(2, int(n / scale) + 2)
    pts = rng.random(k)
    x = np.linspace(0, k - 1.001, n)
    i = x.astype(int)
    f = x - i
    f = f * f * (3 - 2 * f)
    return pts[i] * (1 - f) + pts[i + 1] * f


def render_slat_wall(cfg: Config, W: int = 2400) -> np.ndarray:
    w = cfg.wall
    aspect = w.wall_width_cm / w.wall_height_cm
    H = int(W / aspect)
    pcm = W / w.wall_width_cm                      # pixels per cm
    rng = np.random.default_rng(11)
    img = np.zeros((H, W, 3), np.float32)

    # plain light wall + ceiling band
    img[:] = np.array([206, 199, 186], np.float32)
    ceil = int(H * 0.035)
    img[:ceil] = np.array([226, 221, 213], np.float32)
    # soft vertical light fall-off (evening)
    shade = np.linspace(0.92, 1.0, H)[:, None, None]
    img *= shade

    fx, fy, fw, fh = fireplace_rect(cfg)                       # normalised, y down
    ch_l, ch_r = int(fx * W), int((fx + fw) * W)
    open_t, open_b = int(fy * H), int((fy + fh) * H)
    xs = [p.x_cm for p in cfg.profiles]
    right_end = int(min(W, (max(xs) + 45) * pcm))

    # ---------------- walnut acoustic slat panels
    pitch = 4.0 * pcm
    slat_w = 2.7 * pcm
    top = ceil + int(1.0 * pcm)
    yy = np.arange(H)
    for (x0, x1) in ((0, ch_l - int(1.5 * pcm)), (ch_r + int(1.5 * pcm), right_end)):
        if x1 <= x0:
            continue
        img[top:, x0:x1] = np.array([16, 13, 12], np.float32)       # black felt
        s = x0 + (pitch - slat_w) / 2
        while s + slat_w <= x1:
            a, b = int(s), int(s + slat_w)
            base = np.array([118, 80, 50], np.float32) * (0.85 + 0.3 * rng.random())
            base[0] += rng.integers(-8, 8)
            width = b - a
            across = 0.82 + 0.18 * np.sin(np.linspace(0, np.pi, width))    # rounded edge shading
            grain = 0.88 + 0.12 * _smooth_noise(H, 18 * pcm, rng)[:, None] \
                + 0.05 * (rng.random((H, width)) - 0.5)
            streaks = 1 - 0.18 * (rng.random(width) < 0.25)[None, :] * _smooth_noise(H, 30 * pcm, rng)[:, None]
            tex = grain * streaks * across[None, :]
            img[top:, a:b] = base[None, None, :] * tex[top:, :, None]
            if rng.random() < 0.35:                                       # occasional knot
                ky = int(rng.integers(top + 20, H - 20))
                kr = max(2, int(rng.integers(2, 5) * pcm / 4))
                y0, y1 = max(top, ky - kr * 2), min(H, ky + kr * 2)
                yv, xv = np.mgrid[y0:y1, a:b]
                d = ((yv - ky) / (2 * kr)) ** 2 + ((xv - (a + b) / 2) / kr) ** 2
                img[y0:y1, a:b] *= np.where(d < 1, 0.55 + 0.45 * d, 1.0)[..., None]
            s += pitch
        # panel top shadow
        img[top:top + int(2 * pcm), x0:x1] *= 0.75

    # ---------------- white chimney breast
    box = img[ceil:open_t, ch_l:ch_r]
    bw = ch_r - ch_l
    sh = 0.9 + 0.1 * np.sin(np.linspace(0, np.pi, bw))
    box[:] = np.array([236, 235, 231], np.float32) * sh[None, :, None]
    img[ceil:open_t, ch_l:ch_l + 3] *= 0.8
    img[ceil:open_t, ch_r - 3:ch_r] *= 0.8
    # small vents near the top (as in the room)
    for vx in (ch_l + int(bw * 0.18), ch_r - int(bw * 0.18)):
        vy = ceil + int(5 * pcm)
        img[vy:vy + int(3 * pcm), vx - int(1.5 * pcm):vx + int(1.5 * pcm)] *= 0.86

    # ---------------- fireplace opening (black glass, slightly lit floor)
    img[open_t:open_b, ch_l:ch_r] = np.array([10, 8, 7], np.float32)
    img[open_b - int(4 * pcm):open_b, ch_l:ch_r] = np.array([28, 22, 18], np.float32)

    # ---------------- grey stone block
    st_h = int(min(36 * pcm, max(0, H - open_b - 10 * pcm)))
    st_l, st_r = ch_l - int(2 * pcm), ch_r + int(2 * pcm)
    if st_h > 4:
        veins = _smooth_noise(st_r - st_l, 10 * pcm, rng)[None, :] * 0.06 + \
            (rng.random((st_h, st_r - st_l)) - 0.5) * 0.05
        img[open_b:open_b + st_h, st_l:st_r] = np.array([168, 168, 166], np.float32) * (0.95 + veins)[..., None]
        img[open_b:open_b + 3, st_l:st_r] *= 1.08
        img[open_b + st_h - 3:open_b + st_h, st_l:st_r] *= 0.75

    # ---------------- light-oak slatted base down to the floor
    b_top = open_b + st_h
    if b_top < H:
        img[b_top:, ch_l:ch_r] = np.array([60, 44, 30], np.float32)
        p2, s2 = 5.0 * pcm, 3.2 * pcm
        s = ch_l + (p2 - s2) / 2
        while s + s2 <= ch_r:
            a, b = int(s), int(s + s2)
            img[b_top:, a:b] = np.array([196, 150, 96], np.float32) * (0.9 + 0.1 * rng.random())
            s += p2

    # baseboard / floor line
    img[H - int(1.2 * pcm):] *= 0.7

    # ---------------- benches in front of the wall
    def sheepskin(x0, x1, y_top, depth):
        """Fluffy white sheepskin draped over a bench top."""
        width = x1 - x0
        if width <= 4:
            return
        edge = 0.6 * _smooth_noise(width, 9 * pcm, rng) + 0.4 * _smooth_noise(width, 4 * pcm, rng)
        ends = np.sin(np.linspace(0.15, np.pi - 0.15, width)) ** 0.5      # rounded pelt outline
        fur = rng.random((depth, width))
        for j in range(width):
            hang = int(depth * (0.35 + 0.65 * edge[j]) * ends[j])
            ys = slice(y_top, min(H, y_top + hang))
            n = ys.stop - ys.start
            if n <= 0:
                continue
            tone = 214 + 26 * fur[:n, j]
            img[ys, x0 + j] = np.stack([tone, tone * 0.985, tone * 0.96], 1)

    seat_h = 45 * pcm
    seat_top = int(H - seat_h)
    # left: light-oak bench with legs, from profile 2 to the stone block
    lb0 = int((xs[1] - 10) * pcm)
    lb1 = ch_l - int(1 * pcm)
    if lb1 - lb0 > 20:
        board = int(5 * pcm)
        oak = np.array([196, 150, 98], np.float32)
        img[seat_top:seat_top + board, lb0:lb1] = oak * (0.92 + 0.08 * _smooth_noise(lb1 - lb0, 25 * pcm, rng))[None, :, None]
        img[seat_top + board:seat_top + board + int(1 * pcm), lb0:lb1] *= 0.6        # shadow under the top
        apron = int(8 * pcm)
        img[seat_top + board:seat_top + board + apron, lb0 + int(4 * pcm):lb1 - int(4 * pcm)] = oak * 0.82
        leg = int(5 * pcm)
        for lx in (lb0 + int(3 * pcm), lb1 - int(3 * pcm) - leg):
            img[seat_top + board:H, lx:lx + leg] = oak * 0.88
        sheepskin(lb0 + int((lb1 - lb0) * 0.12), lb0 + int((lb1 - lb0) * 0.68), seat_top - int(3 * pcm), int(26 * pcm))
    # right: grey upholstered (tufted) storage bench
    rb0 = ch_r + int(1 * pcm)
    rb1 = int(min(right_end - 10 * pcm, (xs[10] + 5) * pcm))
    if rb1 - rb0 > 20:
        grey = np.array([92, 94, 102], np.float32)
        body_top = seat_top
        img[body_top:H - int(3 * pcm), rb0:rb1] = grey * (0.95 + 0.05 * rng.random((H - int(3 * pcm) - body_top, rb1 - rb0)))[..., None]
        img[body_top:body_top + int(9 * pcm), rb0:rb1] *= 1.12                       # padded top
        img[body_top + int(9 * pcm):body_top + int(10 * pcm), rb0:rb1] *= 0.7
        for k in range(1, 9):                                                         # tufting buttons
            bx = rb0 + int((rb1 - rb0) * k / 9)
            by = body_top + int(4.5 * pcm)
            img[by - 2:by + 2, bx - 2:bx + 2] *= 0.6
        img[H - int(3 * pcm):, rb0 + int(2 * pcm):rb0 + int(6 * pcm)] = np.array([30, 30, 32], np.float32)
        img[H - int(3 * pcm):, rb1 - int(6 * pcm):rb1 - int(2 * pcm)] = np.array([30, 30, 32], np.float32)
        sheepskin(rb0 + int((rb1 - rb0) * 0.15), rb0 + int((rb1 - rb0) * 0.72), body_top - int(2 * pcm), int(17 * pcm))
    return np.clip(img, 0, 255).astype(np.uint8)


def make_design_image(cfg: Config, width: int = 2400) -> QImage:
    arr = np.ascontiguousarray(render_slat_wall(cfg, width))
    h, w, _ = arr.shape
    img = QImage(arr.data, w, h, w * 3, QImage.Format_RGB888)
    return img.copy()
