#!/usr/bin/env python3
"""GeoVila – Piesa de reglaj: a song made of written notes, from hardly anything to a full club, then every instrument alone.

What sounds and when is known to the sample, so what the panels and the heads do can be held against the truth and not against a guess.
    python3 test_song.py OUT_DIR      -> piesa.wav (44.1 kHz stereo), piesa.json (sections and strokes, in seconds)
Everything is synthesised here; no recording of anyone is used.
"""
import json
import sys
import wave

import numpy as np
from scipy.signal import butter, fftconvolve, sosfilt

SR = 44100
rng = np.random.default_rng(7)


def hz(m):
    return 440.0 * 2 ** ((m - 69) / 12)


def filt(x, kind, f, order=2):
    return sosfilt(butter(order, f, kind, fs=SR, output="sos"), x)


def env(n, a, d, s=0.0, r=0.01):
    """Attack and release in seconds; falls with the time constant d towards s."""
    t = np.arange(n) / SR
    e = np.minimum(1, t / max(a, 1e-4)) * (s + (1 - s) * np.exp(-np.maximum(0, t - a) / d))
    k = max(1, min(n, int(r * SR)))
    e[-k:] *= np.linspace(1, 0, k)
    return e


def saw(f, n, phase=0.0):
    """Without the false tones of a naive saw."""
    dt = np.broadcast_to(np.asarray(f, float) / SR, (n,))
    p = (phase + np.cumsum(dt)) % 1.0
    y = 2 * p - 1
    a = p < dt
    t = p[a] / dt[a]
    y[a] -= 2 * t - t * t - 1
    b = p > 1 - dt
    t = (p[b] - 1) / dt[b]
    y[b] -= t * t + 2 * t + 1
    return y


# ------------------------------------------------------------------ the instruments
def kick(v=1.0, hard=1.0):
    n = int(0.42 * SR)
    t = np.arange(n) / SR
    f = 47 + 120 * np.exp(-t / 0.028)
    return v * (np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-t / 0.13) + hard * 0.25 * filt(rng.normal(size=n), "high", 2500) * np.exp(-t / 0.004))


def snare(v=1.0):
    n = int(0.28 * SR)
    t = np.arange(n) / SR
    return v * (0.5 * np.sin(2 * np.pi * (185 + 60 * np.exp(-t / 0.02)) * t) * np.exp(-t / 0.07) + 0.55 * filt(rng.normal(size=n), "band", [900, 9000]) * np.exp(-t / 0.075))


def clap(v=1.0):
    n = int(0.3 * SR)
    t = np.arange(n) / SR
    e = sum(np.where(t >= d, np.exp(-np.maximum(0, t - d) / 0.007), 0) for d in (0, 0.011, 0.022)) + np.where(t >= 0.03, np.exp(-np.maximum(0, t - 0.03) / 0.07), 0)
    return v * 0.45 * filt(rng.normal(size=n), "band", [900, 5500]) * e


def hat(v=1.0, long=False):
    n = int((0.26 if long else 0.07) * SR)
    t = np.arange(n) / SR
    return v * 0.5 * filt(rng.normal(size=n), "high", 7500, 4) * np.exp(-t / (0.09 if long else 0.018))


def crash(v=1.0):
    n = int(2.4 * SR)
    t = np.arange(n) / SR
    return v * 0.4 * filt(rng.normal(size=n), "high", 3800) * np.exp(-t / 0.65)


def bass(m, d, v=1.0, bright=700):
    n = int(d * SR)
    return v * 0.7 * filt(0.6 * saw(hz(m), n) + 0.8 * np.sin(2 * np.pi * hz(m) * np.arange(n) / SR), "low", bright) * env(n, 0.006, 0.5, 0.6, 0.03)


def piano(m, d, v=1.0):
    n = int((d + 0.6) * SR)
    t = np.arange(n) / SR
    f = hz(m)
    y = sum(a * np.sin(2 * np.pi * f * k * (1 + 0.0004 * k * k) * t) * np.exp(-t * (1.6 + 0.9 * k)) for k, a in enumerate((1, 0.5, 0.3, 0.16, 0.09, 0.05), 1))
    return v * 0.42 * y * env(n, 0.004, 9, 0, 0.3)


VOWELS = dict(a=(740, 1180, 2700), o=(450, 820, 2650), e=(520, 1850, 2550), i=(300, 2250, 3000), u=(330, 720, 2450))


def voice(m, d, v=1.0, say="a", high=1.0):
    """A sung syllable: a saw with a vibrato heard through the resonances of a throat, after a consonant (s, t, n or none)."""
    n = int(d * SR)
    t = np.arange(n) / SR
    f = hz(m) * (1 + 0.006 * np.minimum(1, t / 0.35) * np.sin(2 * np.pi * 5.3 * t)) * (1 - 0.03 * np.exp(-t / 0.05))
    s = saw(f, n) + 0.02 * rng.normal(size=n)
    y = sum(a * filt(s, "band", [c * high - w, c * high + w]) for c, w, a in zip(VOWELS[say[-1]] + (3500,), (90, 110, 200, 250), (1.0, 0.7, 0.35, 0.2)))
    y = 1.1 * y * env(n, 0.05, 9, 1, min(0.12, d / 3))
    if len(say) > 1:
        c = rng.normal(size=n)
        y += dict(s=0.35 * filt(c, "high", 5000) * env(n, 0.02, 0.05), t=0.5 * filt(c, "high", 2500) * env(n, 0.001, 0.012), n=0 * c)[say[0]]
    return v * y


def guitar(ms, d, v=1.0):
    """A driven guitar: fifths through a bent curve and a speaker."""
    n = int(d * SR)
    y = np.tanh(6 * sum(saw(hz(m) * k, n, rng.random()) for m in ms for k in (0.998, 1.002)) / len(ms) / 2)
    return v * 0.3 * filt(filt(y, "low", 3800, 3), "high", 90) * env(n, 0.004, 0.9, 0.5, 0.03)


def accordion(m, d, v=1.0):
    n = int(d * SR)
    y = sum(np.sign(filt(saw(hz(m) * k, n, rng.random()), "low", 6000)) for k in (0.995, 1.0, 1.006))
    return v * 0.13 * filt(filt(y, "low", 4500), "high", 200) * env(n, 0.015, 9, 1, 0.03)


def brass(ms, d, v=1.0):
    n = int(d * SR)
    y = sum(saw(hz(m) * k, n, rng.random()) for m in ms for k in (0.997, 1.003))
    k = np.minimum(1, np.arange(n) / SR / 0.05)
    return v * 0.13 * ((1 - k) * filt(y, "low", 900) + k * filt(y, "low", 4200)) * env(n, 0.02, 0.3, 0.7, 0.04)


def pad(ms, d, v=1.0, bright=1400, a=0.9, r=0.9):
    n = int(d * SR)
    y = sum(saw(hz(m) * k, n, rng.random()) for m in ms for k in (0.9965, 1.0, 1.0035))
    return v * 0.1 * filt(y, "low", bright) * env(n, a, 9, 1, r)


def strings(ms, d, v=1.0):
    return pad(ms, d, v * 1.2, 4200, 0.25, 0.3)


def lead(m, d, v=1.0, bright=6500):
    n = int(d * SR)
    y = sum(saw(hz(m) * k, n, rng.random()) for k in (0.991, 0.996, 1.0, 1.004, 1.009))
    return v * 0.16 * filt(y, "low", bright) * env(n, 0.004, 0.25, 0.45, 0.02)


def pluck(m, d, v=1.0):
    n = int((d + 0.15) * SR)
    y = saw(hz(m), n)
    k = np.exp(-np.arange(n) / SR / 0.06)
    return v * 0.3 * (k * filt(y, "low", 5000) + (1 - k) * filt(y, "low", 900)) * env(n, 0.003, 0.16, 0, 0.05)


def riser(d, v=1.0):
    n = int(d * SR)
    t = np.arange(n) / n
    s = rng.normal(size=n)
    y = np.zeros(n)
    for i in range(6):  # the band climbs from 300 Hz to 9 kHz
        c = 300 * 30 ** (i / 5)
        y += filt(s, "band", [c * 0.75, min(20000, c * 1.33)]) * np.exp(-((t * 5 - i) ** 2) / 0.8)
    tone = saw(hz(57) * 2 ** (2 * t), n) * 0.12
    return v * (0.7 * y + tone) * t ** 1.6


# ------------------------------------------------------------------ the song
class Song:
    def __init__(self, seconds):
        self.n = int(seconds * SR)
        self.bus = {k: np.zeros((self.n, 2)) for k in ("drum", "low", "tune", "room")}
        self.events, self.sections, self.kicks = [], [], []

    def put(self, bus, t, x, name=None, v=1.0, pan=0.0, room=0.0):
        i = int(round(t * SR))
        x = x[: max(0, self.n - i)]
        lr = np.stack([x * np.cos((pan + 1) * np.pi / 4), x * np.sin((pan + 1) * np.pi / 4)], 1) * 1.414
        self.bus[bus][i:i + len(x)] += lr
        if room:
            self.bus["room"][i:i + len(x)] += room * lr
        if name:
            self.events.append([round(t, 4), name, round(float(v), 2)])

    def section(self, t, end, name, what, bpm, energy):
        self.sections.append(dict(start=round(t, 3), end=round(end, 3), name=name, what=what, bpm=bpm, energy=energy))

    def drum(self, t, what, v=1.0, pan=0.0, room=0.05):
        f = dict(kick=kick, snare=snare, clap=clap, hat=hat, open=lambda v: hat(v, True), crash=crash)[what]
        if what == "kick":
            self.kicks.append((t, v))
        self.put("drum", t, f(v), what, v, pan, room)

    def master(self):
        # everything that is not a drum ducks under a strong kick, as on the radio
        duck = np.ones(self.n)
        for t, v in self.kicks:
            i = int(t * SR)
            m = min(self.n - i, int(0.3 * SR))
            duck[i:i + m] = np.minimum(duck[i:i + m], 1 - 0.6 * v * v * np.exp(-np.arange(m) / SR / 0.09))
        k = int(1.9 * SR)
        ir = np.stack([filt(rng.normal(size=k), "low", 6000) * np.exp(-np.arange(k) / SR / 0.42) for _ in range(2)], 1)
        ir /= np.sqrt((ir ** 2).sum(0))
        room = np.stack([fftconvolve(self.bus["room"][:, c], ir[:, c])[: self.n] for c in range(2)], 1)
        y = self.bus["drum"] + (self.bus["low"] + self.bus["tune"] + 0.8 * room) * duck[:, None]
        return np.tanh(y * 0.8) * 0.95


AM, F, C, G, DM, EM = (57, 60, 64), (53, 57, 60), (55, 60, 64), (55, 59, 62), (57, 62, 65), (55, 59, 64)
ROOT = {AM: 33, F: 29, C: 36, G: 31, DM: 38, EM: 28}


def styles(s, t):
    """Twelve kinds of music, eight bars or so of each, all of them written for this."""
    low = lambda ch: ROOT[ch] + (0 if ROOT[ch] > 32 else 12)

    def sing(t, b, notes, v=0.75, high=1.0):
        for q, m, d, say in notes:
            s.put("tune", t + q * b, voice(m, d * b * 0.95, v, say, high), "voice", v, 0, 0.2)

    # disco: a floor of kicks, an octave bass, a clipped guitar, a woman sings
    b, a = 60 / 116, t
    for i in range(8):
        ch = (AM, DM, G, C)[i % 4]
        for q in range(4):
            s.drum(t + q * b, "kick", 0.9)
            s.drum(t + (q + 0.5) * b, "open", 0.7, 0.2)
            if q % 2:
                s.drum(t + q * b, "snare", 0.7, 0, 0.12)
            for z in range(2):
                s.put("low", t + (q + z / 2) * b, bass(low(ch) + 12 * z, 0.4 * b, 0.85, 1000), "bass", 0.85)
        for q in (0.25, 0.75, 1.5, 1.75, 2.25, 2.75, 3.5, 3.75):
            for m in ch:
                s.put("tune", t + q * b, pluck(m + 12, 0.08, 0.45), None, 0, -0.4)
            s.events.append([round(t + q * b, 4), "pluck", 0.5])
        if i % 4 == 0:
            sing(t, b, [(0, 76, 1, "sa"), (1, 74, .5, "ta"), (1.5, 72, 1.5, "no"), (4, 74, 1, "si"), (5, 77, 1, "ta"), (6, 74, 1.8, "na"), (8, 74, .5, "to"), (8.5, 74, .5, "to"), (9, 71, 1, "ne"), (10, 74, 1.8, "sa"), (12, 72, 3, "na")], 0.8, 1.12)
        if i % 4 == 3:
            s.put("tune", t + 3 * b, brass([m + 12 for m in ch], 0.8 * b, 0.9), "brass", 0.9, 0.3, 0.15)
        t += 4 * b
    s.section(a, t, "Disco", "bas în octave, chitară tăiată, voce de femeie, alămuri", 116, 75)
    # latino: the kick on the floor, the snare across it, a man half sings and half talks
    b, a = 60 / 95, t
    for i in range(8):
        ch = (AM, F, C, G)[i % 4]
        for q in range(4):
            s.drum(t + q * b, "kick", 0.95)
        for q in (0.75, 1.5, 2.75, 3.5):
            s.drum(t + q * b, "snare", 0.75, 0, 0.1)
        for q in range(8):
            s.drum(t + q * b / 2, "hat", 0.5, 0.3)
        for q, d in ((0, .7), (1.5, .4), (2, .7), (3.5, .4)):
            s.put("low", t + q * b, bass(low(ch), d * b, 0.95, 500), "bass", 0.95)
        for q in (0, 0.75, 1.5, 2.5, 3.25):
            s.put("tune", t + q * b, pluck(ch[int(q * 4) % 3] + 24, 0.25, 0.9), "pluck", 0.7, -0.3, 0.2)
        sing(t, b, [(k / 2, m, 0.45, y) for k, (m, y) in enumerate(zip((57, 57, 60, 57, 59, 57, 55, 57) if i % 2 == 0 else (60, 60, 62, 60, 59, 57, 57, 55), ("ta", "to", "na", "si", "ta", "ne", "to", "sa"))) if k != 5 or i % 2], 0.85, 0.94)
        t += 4 * b
    s.section(a, t, "Latino", "toba mică peste toba mare, voce de bărbat aproape vorbită", 95, 70)
    # rock
    b, a = 60 / 142, t
    s.drum(t, "crash", 1.0)
    for i in range(10):
        r = (45, 41, 48, 43, 45)[i // 2]
        for q in (0, 1.5, 2) if i % 2 == 0 else (0, 2, 2.5):
            s.drum(t + q * b, "kick", 0.95)
        for q in (1, 3):
            s.drum(t + q * b, "snare", 1.0, 0, 0.15)
        for q in range(4):
            s.drum(t + q * b, "open", 0.7, 0.3)
        for q in range(8):
            s.put("low", t + q * b / 2, bass(r - 12 if r > 43 else r, 0.45 * b, 0.8, 900), "bass", 0.8)
        for q, d in ((0, 1.4), (1.5, .4), (2, 1), (3, .9)):
            s.put("tune", t + q * b, guitar((r, r + 7, r + 12), d * b, 1.0), "guitar", 0.9, -0.2, 0.05)
        if i % 2 == 0 and i < 8:
            sing(t, b, [(0, 69, 1.5, "ta"), (1.5, 71, .5, "ne"), (2, 72, 2, "sa"), (4, 69, 1, "to"), (5, 67, 2.5, "na")], 0.9)
        t += 4 * b
    s.section(a, t, "Rock", "chitară tare, tobe, voce", 142, 85)
    # trap: half as fast, a very low bass, hats that stutter
    b, a = 60 / 140, t
    for i in range(8):
        ch = (AM, F)[i // 2 % 2]
        for q in (0, 1.75) if i % 2 == 0 else (0.5, 1.5):
            s.drum(t + q * b, "kick", 0.95)
        s.drum(t + 2 * b, "clap", 1.0, 0, 0.2)
        for q in range(8):
            for z in range(4 if (i % 2 and q == 5) else 1):
                s.drum(t + (q / 2 + z / 8) * b, "hat", 0.7 - 0.08 * z, 0.3)
        s.put("low", t, bass(ROOT[ch], 1.6 * b, 1.1, 220), "bass", 1)
        s.put("low", t + 2.5 * b, bass(ROOT[ch] + 3, 1.2 * b, 1.0, 220), "bass", 0.9)
        for q in (0, 1, 2, 3):
            s.put("tune", t + q * b, piano(ch[q % 3] + 24, b, 0.35), "piano", 0.35, 0.3, 0.4)
        sing(t, b, [(q, m, 0.3, y) for q, m, y in ((0, 55, "ta"), (.33, 55, "ne"), (.67, 57, "to"), (1, 55, "sa"), (2.5, 52, "ta"), (3, 55, "to"), (3.33, 55, "ta"), (3.67, 52, "ne"))], 0.8, 0.9)
        t += 4 * b
    s.section(a, t, "Trap", "bas foarte jos, cinele care se bâlbâie, voce ritmată", 70, 60)
    # techno: hardly any tune
    b, a = 60 / 132, t
    for i in range(8):
        for q in range(4):
            s.drum(t + q * b, "kick", 1.0)
            s.drum(t + (q + 0.5) * b, "open", 0.9, 0.2)
            for z in (0.25, 0.5, 0.75):
                s.put("low", t + (q + z) * b, bass(33, 0.2 * b, 0.8, 300 + 160 * i), "bass", 0.8)
        for q in (0.75, 1.5, 3.25):
            s.put("tune", t + q * b, brass((57, 60, 67), 0.18 * b, 0.9), "brass", 0.8, 0.2, 0.35)
        t += 4 * b
    s.section(a, t, "Techno", "aproape numai tobă și bas", 132, 85)
    # a waltz
    b, a = 60 / 168, t
    for i in range(16):
        ch = (AM, AM, DM, DM, G, G, C, C)[i % 8]
        s.put("low", t, bass(low(ch), 0.9 * b, 0.6, 500), "bass", 0.6)
        for q in (1, 2):
            s.put("tune", t + q * b, strings([m + 12 for m in ch], 0.5 * b, 0.7), "chord", 0.5, 0.2, 0.2)
        for q, m, d in (((0, 76, 2), (2, 74, 1)), ((0, 72, 3),), ((0, 77, 2), (2, 76, 1)), ((0, 74, 3),), ((0, 79, 2), (2, 77, 1)), ((0, 74, 3),), ((0, 76, 1), (1, 79, 1), (2, 84, 1)), ((0, 79, 3),))[i % 8]:
            s.put("tune", t + q * b, strings((m, m + 12), d * b, 1.0), "strings", 0.7, -0.2, 0.35)
        t += 3 * b
    s.section(a, t, "Vals", "trei timpi, viori, fără tobe", 168, 40)
    # hora
    b, a = 60 / 132, t
    m1 = (69, 71, 72, 74, 76, 74, 72, 71, 72, 74, 76, 77, 76, 74, 72, 71)
    m2 = (76, 77, 79, 77, 76, 74, 72, 74, 71, 72, 74, 72, 71, 69, 69, 69)
    for i in range(16):
        ch = (AM, AM, DM, AM, G, C, EM, AM)[i % 8]
        for q in (0, 1):
            s.drum(t + q * b, "kick", 0.85)
            s.put("low", t + q * b, bass(low(ch) + 7 * q, 0.7 * b, 0.8, 600), "bass", 0.8)
            for m in ch:
                s.put("tune", t + (q + 0.5) * b, pluck(m + 12, 0.12, 0.6), None, 0, 0.3)
            s.events.append([round(t + (q + 0.5) * b, 4), "pluck", 0.6])
            s.drum(t + (q + 0.5) * b, "hat", 0.7, -0.3)
        for q in range(4):
            m = (m1 if i % 8 < 4 else m2)[(i % 4) * 4 + q]
            s.put("tune", t + q * b / 2, accordion(m + 12, 0.45 * b, 1.0), "accordion", 0.8, 0, 0.12)
            if i >= 8:
                s.put("tune", t + q * b / 2, strings((m + 12,), 0.45 * b, 1.3), None, 0, -0.4, 0.2)
        t += 2 * b
    s.section(a, t, "Horă", "acordeon, vioară, bas și contratimp", 132, 65)
    # manele: the oriental scale (D, Eb, F#, G, A, Bb, C), a beat of darbuka, a voice with ornaments and a clarinet that answers
    b, a = 60 / 98, t
    dm, eb, cm = (62, 66, 69), (63, 67, 70), (60, 63, 67)
    root = {dm: 38, eb: 39, cm: 36}

    def turned(m, d, v, orn):
        """A long note that begins with a quick turn around itself, as an oriental singer does."""
        n = int(d * SR)
        k = np.arange(n) / SR
        bend = np.select([k < 0.07, k < 0.14, k < 0.21], [0.0, orn, 0.0], 0.0) + 0.35 * np.sin(2 * np.pi * 6 * k) * np.minimum(1, np.maximum(0, k - 0.25) / 0.2)
        f = hz(m) * 2 ** (np.convolve(np.pad(bend, 400, mode="edge"), np.ones(801) / 801, "same")[400:-400] / 12)
        return saw(f, n), n

    for i in range(8):
        ch = (dm, dm, cm, dm, eb, dm, cm, dm)[i]
        for q, w, v in ((0, "kick", 0.95), (0.75, "snare", 0.5), (1, "snare", 0.75), (1.75, "hat", 0.7), (2, "kick", 0.95), (2.5, "kick", 0.7), (3, "clap", 0.85), (3.5, "hat", 0.7), (3.75, "snare", 0.4)):
            s.drum(t + q * b, w, v, 0, 0.1)
        for q in range(8):
            s.drum(t + q * b / 2, "hat", 0.45, 0.4)
        for q, d, u in ((0, .7, 0), (1, .4, 0), (1.5, .4, 7), (2, .7, 12), (3, .4, 7), (3.5, .4, 0)):
            s.put("low", t + q * b, bass(root[ch] + u, d * b, 0.9, 700), "bass", 0.9)
        for q in (0.5, 1.5, 2.5, 3.5):
            s.put("tune", t + q * b, accordion(ch[1] + 12, 0.25 * b, 0.9), "accordion", 0.6, -0.4, 0.1)
            s.put("tune", t + q * b, accordion(ch[2] + 12, 0.25 * b, 0.9), None, 0, -0.4, 0.1)
        if i % 2 == 0:
            for q, m, d, o, y in ((0, 69, 1, 1, "o"), (1, 70, .5, -1, "a"), (1.5, 69, .5, 1, "a"), (2, 67, 1, 2, "e"), (3, 66, 2.6, 1, "a")):
                x, n = turned(m, d * b, 1, o)
                s.put("tune", t + q * b, 0.85 * 1.1 * sum(k * filt(x, "band", [c - w, c + w]) for c, w, k in zip(VOWELS[y], (90, 110, 200), (1, .7, .35))) * env(n, 0.04, 9, 1, 0.05), "voice", 0.85, 0, 0.3)
        else:
            for q, m in enumerate((74, 75, 78, 75, 74, 72, 70, 69, 70, 72, 70, 69, 67, 66, 63, 62)):
                n = int(0.24 * b * SR)
                k = np.arange(n) / SR
                x = np.sin(2 * np.pi * hz(m + 12) * k) + 0.35 * np.sin(6 * np.pi * hz(m + 12) * k) + 0.12 * np.sin(10 * np.pi * hz(m + 12) * k)
                s.put("tune", t + q * b / 4, 0.3 * x * env(n, 0.012, 9, 1, 0.02), "clarinet", 0.8, 0.3, 0.25)
        t += 4 * b
    s.section(a, t, "Manele", "ritm oriental, voce cu înflorituri, clarinet, acordeon", 98, 75)
    # the brass of the Balkans, quick, in two
    b, a = 60 / 152, t
    tr = (74, 74, 75, 74, 72, 70, 72, 74, 70, 70, 72, 70, 69, 67, 66, 67, 74, 74, 75, 77, 75, 74, 72, 70, 69, 70, 69, 67, 66, 66, 67, 67)
    for i in range(16):
        r = (43, 43, 36, 43, 39, 38, 38, 43)[i % 8]
        for q in (0, 1):
            s.drum(t + q * b, "kick", 0.9)
            s.drum(t + (q + 0.5) * b, "snare", 0.7, 0.1, 0.1)
            s.put("low", t + q * b, brass((r - 12 * (q % 2) + (12 if r < 40 else 0),), 0.45 * b, 1.6), "bass", 0.85)
            s.put("tune", t + (q + 0.5) * b, brass((r + 24, r + 27 if r in (43, 36) else r + 28, r + 31), 0.25 * b, 0.6), "brass", 0.6, -0.3, 0.1)
        for q in range(4):
            m = tr[(i % 8) * 4 + q]
            s.put("tune", t + q * b / 2, brass((m, m - 3) if i >= 8 else (m,), 0.45 * b, 1.3 if i < 8 else 0.9), "trumpet", 0.85, 0.2, 0.15)
        t += 2 * b
    s.section(a, t, "Balcanic", "trompete și tubă, foarte vioi", 152, 80)
    # reggae: the guitar between the beats, a deep bass, one stroke on the third
    b, a = 60 / 78, t
    for i in range(6):
        ch = (AM, G)[i % 2]
        s.drum(t + 2 * b, "kick", 0.95)
        s.drum(t + 2 * b, "snare", 0.6, 0, 0.2)
        for q in range(8):
            s.drum(t + q * b / 2, "hat", 0.6 if q % 2 else 0.35, 0.3)
        for q in (1, 3):
            for m in ch:
                s.put("tune", t + q * b, pluck(m + 12, 0.1, 0.8), None, 0, -0.4, 0.15)
            s.events.append([round(t + q * b, 4), "pluck", 0.8])
        for q, u, d in ((0, 0, .7), (1.5, 0, .4), (2, 3 if ch == AM else 4, .4), (2.5, 7, .9)):
            s.put("low", t + q * b, bass(low(ch) + u, d * b, 1.0, 300), "bass", 1)
        if i % 2 == 0:
            sing(t, b, [(0.5, 64, .5, "na"), (1, 67, 1, "o"), (2.5, 64, .5, "ne"), (3, 62, 1, "o"), (4.5, 62, .5, "sa"), (5, 59, 2, "a")], 0.85)
        t += 4 * b
    s.section(a, t, "Reggae", "chitară între bătăi, bas adânc", 78, 45)
    # hip-hop with words
    b, a = 60 / 90, t
    for i in range(6):
        ch = (DM, AM)[i % 2]
        for q in (0, 1.75, 2.5):
            s.drum(t + q * b, "kick", 0.95)
        for q in (1, 3):
            s.drum(t + q * b, "snare", 0.95, 0, 0.1)
        for q in range(8):
            s.drum(t + (q / 2 + 0.08 * (q % 2)) * b, "hat", 0.6, 0.3)
        for q, d in ((0, 1.2), (1.75, .6), (2.5, 1)):
            s.put("low", t + q * b, bass(low(ch), d * b, 1.0, 400), "bass", 1)
        for m in ch:
            s.put("tune", t, piano(m + 12, 2 * b, 0.35), None, 0, -0.3, 0.2)
        s.events.append([round(t, 4), "piano", 0.5])
        for q in range(16):
            if q % 8 not in (3, 7):
                s.put("tune", t + (q / 4) * b, voice((50, 52, 50, 48)[q // 2 % 4] + (2 if q % 4 == 0 else 0), 0.22 * b, 0.95 if q % 4 == 0 else 0.7, ("ta", "ne", "to", "sa", "ti", "na", "tu")[q % 7], 0.92), "voice", 0.9 if q % 4 == 0 else 0.6, 0, 0.05)
        t += 4 * b
    s.section(a, t, "Hip-hop", "tobă rară, bas, voce spusă repede", 90, 60)
    # a slow swing with a choir
    b, a = 60 / 104, t
    for i in range(8):
        ch = (DM, G, C, AM)[i % 4]
        for q in range(4):
            s.put("low", t + q * b, bass(low(ch) + (0, 4 if ch in (G, C) else 3, 7, 9)[q], 0.85 * b, 0.65, 500), "bass", 0.65)
            s.drum(t + q * b, "open", 0.45, 0.3)
            if q % 2:
                s.drum(t + (q + 0.67) * b, "hat", 0.5, 0.3)
                s.drum(t + q * b, "snare", 0.3)
        for q in (0.67, 2.67):
            for m in ch:
                s.put("tune", t + q * b, piano(m + 12, 0.4, 0.45), None, 0, -0.3, 0.1)
            s.events.append([round(t + q * b, 4), "piano", 0.5])
        for k, m in enumerate(ch):
            s.put("tune", t, voice(m + 12, 3.8 * b, 0.4, "aou"[i % 3], 1.0 + 0.06 * k), "choir" if k == 0 else None, 0.5, (k - 1) * 0.6, 0.3)
        t += 4 * b
    s.section(a, t, "Jazz cu cor", "contrabas care merge, pian, trei voci", 104, 45)
    return t


def compose():
    s = Song(560)
    t = 0.0

    def marks(t):
        for i in range(3):
            n = int(0.06 * SR)
            s.put("drum", t + 0.5 * i, 0.9 * np.sin(2 * np.pi * 1800 * np.arange(n) / SR) * env(n, 0.001, 0.012), "mark", 1)

    marks(1.0)
    t = 4.0
    # 1. hardly anything
    b = 1.0
    a = t
    for i, ch in enumerate((AM, F, C, G)):
        s.put("tune", t, pad(ch, 4 * b + 0.8, 0.75, 1000), "chord", 0.4, 0, 0.5)
        for q, m in ((1.0, ch[2] + 12), (2.5, ch[1] + 12)):
            s.put("tune", t + q, piano(m, 1.5, 0.35), "piano", 0.35, 0.3, 0.6)
        t += 4 * b
    s.section(a, t, "Aproape liniște", "acorduri lungi, câteva note de pian", 60, 10)
    # 2. piano and a voice, no drum
    b = 60 / 72
    tune = [(0, 76, 1.5), (1.5, 74, .5), (2, 72, 2), (4, 72, 1), (5, 69, 1), (6, 72, 2), (8, 67, 1.5), (9.5, 72, .5), (10, 76, 2), (12, 74, 3), (16, 76, 1), (17, 79, 1), (18, 81, 2), (20, 79, 1), (21, 77, 1), (22, 76, 2), (24, 76, 1.5), (25.5, 74, .5), (26, 72, 2), (28, 71, 1.5), (29.5, 74, .5), (30, 69, 2)]

    def ballad(t, bars, drums, v=0.6):
        a = t
        for i in range(bars):
            ch = (AM, F, C, G, AM, F, C, G)[i % 8]
            for q in range(8):
                s.put("tune", t + q * b / 2, piano((ch + (ch[1] + 12,))[(0, 2, 3, 2, 1, 2, 3, 2)[q]], b / 2, 0.42 if q % 4 else 0.6), "piano", 0.4 if q % 4 else 0.6, -0.25, 0.25)
            s.put("low", t, bass(ROOT[ch] + 12, 3.6 * b, 0.45 if drums else 0.28, 350), "bass", 0.45)
            if drums:
                s.put("tune", t, strings([m + 12 for m in ch], 4 * b, 0.6), "chord", 0.5, 0.2, 0.3)
                for q in (0, 2, 2.5):
                    s.drum(t + q * b, "kick", 0.7 if q != 2.5 else 0.5)
                for q in (1, 3):
                    s.drum(t + q * b, "snare", 0.6, 0, 0.25)
                for q in range(8):
                    s.drum(t + q * b / 2, "hat", 0.35 if q % 2 else 0.5, 0.3)
            t += 4 * b
        for q, m, d in tune:
            if a + q * b < t - 0.1:
                s.put("tune", a + q * b, voice(m - 12, d * b * 0.96, v, ("a", "o", "na", "e", "ta", "u")[int(2 * q) % 6]), "voice", v, 0, 0.3)
        return t

    a = t
    t = ballad(t, 8, False)
    s.section(a, t, "Pian și voce", "fără tobe", 72, 25)
    a = t
    s.drum(t, "crash", 0.4)
    t = ballad(t, 8, True, 0.7)
    s.section(a, t, "Baladă", "tobe rare, vioară, voce", 72, 42)
    # 4. a middling rhythm
    b = 0.6
    a = t
    s.drum(t, "crash", 0.6)
    for i in range(8):
        ch = (DM, DM, AM, AM, F, F, G, G)[i]
        for q in (0, 2, 2.75):
            s.drum(t + q * b, "kick", 0.85 if q != 2.75 else 0.6)
        for q in (1, 3):
            s.drum(t + q * b, "clap", 0.75, 0, 0.2)
        for q in range(16):
            s.drum(t + q * b / 4, "hat", 0.6 if q % 4 == 2 else 0.35, 0.3)
        for q, up in ((0, 0), (0.75, 0), (1.5, 12), (2.75, 0), (3.5, 7)):
            s.put("low", t + q * b, bass(ROOT[ch] + (0 if ROOT[ch] > 32 else 12) + up, 0.55 * b, 0.75, 900), "bass", 0.75)
        for q in (0.5, 1.5, 2.25, 3.5):
            for m in ch:
                s.put("tune", t + q * b, pluck(m + 12, 0.2, 0.5), None, 0, -0.4, 0.2)
            s.events.append([round(t + q * b, 4), "pluck", 0.5])
        if i % 2 == 0:
            for q, m, d in ((0, ch[2] + 7, 1), (1.5, ch[2] + 5, .5), (2, ch[1] + 7, 1.5), (4, ch[2] + 5, 1), (5.5, ch[1] + 5, 1.5)):
                s.put("tune", t + q * b, voice(m, d * b * 0.95, 0.7), "voice", 0.7, 0, 0.25)
        t += 4 * b
    s.section(a, t, "Ritm mediu", "bas săltat, palme, chitară, voce", 100, 60)

    def build(t, bars, b, chords):
        """Eight bars that grow: the drum doubles, the noise climbs, and one beat of nothing before the drop."""
        a = t
        end = t + bars * 4 * b
        s.put("tune", t, riser(end - b - t, 0.9), "riser", 1, 0, 0.1)
        for i in range(bars):
            s.put("tune", t + i * 4 * b, pad(chords[i % 4], 4 * b - (b if i == bars - 1 else 0), 0.9, 1000 + 500 * i, 0.05, 0.05), "chord", 0.6, 0, 0.2)
        q = 0.0
        while q < bars * 4 - 1:
            p = q / (bars * 4)
            v = 0.35 + 0.6 * p
            s.drum(t + q * b, "snare", v, 0, 0.1)
            if q % 1 == 0 and p < 0.75:
                s.drum(t + q * b, "kick", 0.5 + 0.3 * p)
            q += 1 if p < 0.5 else 0.5 if p < 0.75 else 0.25
        return a, end

    a, t = build(t, 8, 60 / 126, (AM, F, C, G))
    s.section(a, t, "Crescendo", "toba se îndesește, sunetul urcă, apoi o bătaie de liniște", 126, 65)

    def club(t, bars, b, riff, chords, hard):
        a = t
        for i in range(bars):
            ch = chords[i % 4]
            if i % 8 == 0:
                s.drum(t, "crash", 1.0)
            for q in range(4):
                s.drum(t + q * b, "kick", 1.0)
                s.drum(t + (q + 0.5) * b, "open", 0.8, 0.2)
                if q % 2:
                    s.drum(t + q * b, "clap", 0.9, 0, 0.12)
                for z in (0.5, 0.75) if not hard else (0.25, 0.5, 0.75):
                    s.put("low", t + (q + z) * b, bass(ROOT[ch] + (0 if ROOT[ch] > 32 else 12), 0.23 * b, 0.9, 1100), "bass", 0.9)
            if i % 8 == 7:
                for q in range(8):
                    s.drum(t + (3 + q / 8) * b if q >= 4 else t + (2 + q / 4) * b, "snare", 0.5 + 0.05 * q)
            for q, m, d in riff[i % len(riff)]:
                s.put("tune", t + q * b, lead(m, d * b, 0.95), "lead", 0.9, 0, 0.12)
            s.put("tune", t, pad(ch, 4 * b, 0.8, 2500, 0.02, 0.02), "chord", 0.6)
            t += 4 * b
        return a, t

    r1 = [[(0, 76, .5), (.75, 76, .5), (1.5, 79, .5), (2.25, 76, .5), (3, 74, .75)], [(0, 72, .5), (.75, 72, .5), (1.5, 77, .5), (2.25, 76, .5), (3, 72, .75)], [(0, 79, .5), (.75, 79, .5), (1.5, 84, .5), (2.25, 79, .5), (3, 76, .75)], [(0, 74, .5), (.75, 74, .5), (1.5, 79, .5), (2.25, 78, .5), (3, 74, .75)]]
    a, t = club(t, 16, 60 / 126, r1, (AM, F, C, G), False)
    s.section(a, t, "Primul drop", "tobă pe fiecare bătaie, bas între ele", 126, 88)
    # 7. the floor breathes
    b = 60 / 136
    a = t
    s.drum(t, "crash", 0.7)
    for i, ch in enumerate((AM, F, C, G) * 2):
        s.put("tune", t, pad(ch, 4 * b + 0.3, 0.9, 1600, 0.2, 0.3), "chord", 0.5, 0, 0.4)
        for q, m, d in ((0, ch[2] + 7, 2), (2, ch[1] + 7, 1.8)):
            s.put("tune", t + q * b, voice(m, d * b, 0.75), "voice", 0.75, 0, 0.4)
        t += 4 * b
    s.section(a, t, "Pauză", "voce și acorduri, fără tobe", 136, 30)
    a, t = build(t, 8, b, (AM, F, DM, EM))
    s.section(a, t, "Crescendo mare", "ca primul, mai repede", 136, 70)
    up = lambda ms: [(q / 4, ms[q % len(ms)], 0.24) for q in range(16)]
    r2 = [up((81, 81, 81, 81, 81, 84, 81, 79)), up((77, 77, 77, 77, 77, 81, 77, 76)), up((79, 79, 79, 79, 84, 84, 83, 79)), up((74, 74, 76, 76, 79, 79, 83, 86))]
    a, t = club(t, 16, b, r2, (AM, F, C, G), True)
    s.section(a, t, "Dropul mare", "totul deodată, șaisprezecimi", 136, 100)
    # 10. broken drums
    b = 60 / 174
    a = t
    s.drum(t, "crash", 0.9)
    for i in range(8):
        for q in (0, 2.5):
            s.drum(t + q * b, "kick", 1.0)
        for q in (1, 3):
            s.drum(t + q * b, "snare", 1.0)
        for q in range(8):
            s.drum(t + q * b / 2, "hat", 0.7 if q % 2 else 0.45, 0.3)
        if i % 2 == 0:
            s.put("low", t, bass((33, 29, 36, 31)[i // 2] + (0 if i // 2 != 1 else 12), 7.6 * b, 0.9, 400), "bass", 0.9)
            s.put("tune", t, pad((AM, F, C, G)[i // 2], 8 * b, 0.8, 2200, 0.1, 0.1), "chord", 0.5, 0, 0.2)
        t += 4 * b
    s.section(a, t, "Tobe frânte", "foarte repede, bas lung", 174, 90)
    t = styles(s, t)
    # 11. and home
    b = 60 / 72
    a = t
    for i, ch in enumerate((AM, F, C, G, F, AM)):
        s.put("tune", t, pad(ch, 4 * b + 0.8, 0.8, 900), "chord", 0.4, 0, 0.5)
        for q in range(4 if i < 5 else 1):
            s.put("tune", t + q * b, piano((ch + (ch[1] + 12,))[q], b * 1.5, 0.5 - 0.05 * i), "piano", 0.5 - 0.05 * i, 0, 0.5)
        t += 4 * b
    s.section(a, t, "Încheierea", "se stinge încet", 72, 10)
    a = t + 1.0
    t += 4.0
    s.section(a, t, "Liniște", "nimic", 0, 0)
    # 13. every instrument alone
    b = 0.6
    for name, ro in (("kick", "Toba mare"), ("bass", "Basul"), ("snare", "Toba mică"), ("hat", "Cinelul mic"), ("crash", "Cinelul mare"), ("piano", "Pianul"), ("voice", "Vocea"), ("choir", "Corul"), ("chord", "Vioara"), ("lead", "Sintetizatorul")):
        a = t
        for q in range(8):
            v = 0.9 if q % 4 == 0 else 0.7
            if name in ("kick", "snare", "hat") or name == "crash" and q % 4 == 0:
                s.drum(t + q * b, name, v)
            m = (57, 60, 64, 69, 67, 64, 60, 57)[q]
            if name == "bass":
                s.put("low", t + q * b, bass(m - 24, 0.8 * b, v, 700), "bass", v)
            if name == "piano":
                s.put("tune", t + q * b, piano(m, b, v), "piano", v, 0, 0.1)
            if name == "lead":
                s.put("tune", t + q * b, lead(m + 12, 0.7 * b, v), "lead", v, 0, 0.1)
            if name == "voice" and q % 2 == 0:
                s.put("tune", t + q * b, voice(m + 3, 1.7 * b, 0.9), "voice", 0.9, 0, 0.1)
            if name == "choir" and q % 4 == 0:
                for k, w in enumerate((AM, F)[q // 4]):
                    s.put("tune", t + q * b, voice(w + 12, 3.7 * b, 0.6, "ao"[q // 4], 1 + 0.06 * k), "choir" if k == 0 else None, 0.8, (k - 1) * 0.6, 0.2)
            if name == "chord" and q % 4 == 0:
                s.put("tune", t + q * b, strings((AM, F)[q // 4] + (76,), 3.6 * b, 1.1), "chord", 0.8, 0, 0.1)
        s.section(a, a + 8 * b, ro, "singur", 100, 40)
        t += 10 * b if name != "crash" else 11 * b
    # 14. from the lowest to the highest
    a = t
    n = int(1.0 * SR)
    for i in range(12):
        lo = 40 * (12000 / 40) ** (i / 12)
        x = filt(rng.normal(size=n + 4000), "band", [lo, lo * (12000 / 40) ** (1 / 12)], 3)[4000:]
        s.put("tune", t, 0.22 * x / x.std() * env(n, 0.01, 9, 1, 0.05), "step", 0.7)
        t += 1.25
    s.section(a, t, "Scara sunetelor", "douăsprezece trepte, de la bas la cinele", 0, 40)
    t += 1
    marks(t)
    s.n = int((t + 3) * SR)
    for k in s.bus:
        s.bus[k] = s.bus[k][: s.n]
    return s


if __name__ == "__main__":
    out = sys.argv[1]
    song = compose()
    y = song.master()
    with wave.open(out + "/piesa.wav", "wb") as w:
        w.setnchannels(2)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes((np.clip(y, -1, 1) * 32767).astype("<i2").tobytes())
    song.events.sort()
    json.dump(dict(seconds=round(song.n / SR, 3), sections=song.sections, events=song.events), open(out + "/piesa.json", "w"), ensure_ascii=False)
    for q in song.sections:
        i, j = int(q["start"] * SR), int(q["end"] * SR)
        z = y[i:j]
        print("%6.1f-%6.1f %-18s %3d BPM  %6.1f dBFS, varf %.2f" % (q["start"], q["end"], q["name"], q["bpm"], 20 * np.log10(np.sqrt((z ** 2).mean()) + 1e-9), abs(z).max()))
