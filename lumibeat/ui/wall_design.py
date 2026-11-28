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
    return np.clip(img, 0, 255).astype(np.uint8)


def make_design_image(cfg: Config, width: int = 2400) -> QImage:
    arr = np.ascontiguousarray(render_slat_wall(cfg, width))
    h, w, _ = arr.shape
    img = QImage(arr.data, w, h, w * 3, QImage.Format_RGB888)
    return img.copy()
