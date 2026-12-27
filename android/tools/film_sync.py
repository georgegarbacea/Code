#!/usr/bin/env python3
"""Cât întârzie lumina? Măsoară dintr-un film făcut cu alt telefon.

  python3 film_sync.py film.mp4                       proba «clic și lumină» (Super Sync 2.0 → Probe)
  python3 film_sync.py film.mp4 sesiune.jsonl         proba de sincron, cu jurnalul exportat din aplicație
  python3 film_sync.py --proba                        se verifică singur, pe un film fabricat cu întârzieri știute

  --perete x0,y0,x1,y1   unde sunt panourile în imagine, în părți din lățime și înălțime (0..1)
  --capete x0,y0,x1,y1   unde bate lumina capetelor
  --metri 3              distanța dintre telefonul care face clic (sau boxă) și camera care filmează; sunetul pierde 2,9 ms pe metru

Are nevoie de ffmpeg și de numpy. Filmul nu pleacă nicăieri. Precizia e de circa o jumătate de cadru: 17 ms la 30 de cadre
pe secundă, 8 ms la 60, 2 ms la 240 (slow motion).
"""
import argparse, json, os, subprocess, sys, tempfile
import numpy as np

RATE = 16000
W, H = 64, 36
EVERY = 1.2            # secunde între clicuri, ca în ClickTrack.kt
# Un cadru adună lumina cât e deschis obturatorul (seara aproape tot cadrul), iar ora lui e a începutului: clipirea pare mai
# devreme decât a fost, cu un sfert de cadru până la jumătate. Atât se adaugă înapoi:
SHUTTER = 0.4


# ---------------------------------------------------------------- filmul

def run(*a, **k):
    r = subprocess.run(a, stdout=subprocess.PIPE, stderr=subprocess.PIPE, **k)
    if r.returncode: sys.exit("ffmpeg nu poate citi filmul:\n" + r.stderr.decode(errors="replace")[-600:])
    return r.stdout


def load(path):
    """(timpul fiecărui cadru, cadrele 64x36 în alb-negru, sunetul mono), toate pe același ceas."""
    if not os.path.isfile(path): sys.exit("Nu găsesc filmul: " + path)
    t = run("ffprobe", "-v", "error", "-select_streams", "v:0", "-show_entries", "packet=pts_time", "-of", "csv=p=0", path).decode()
    t = np.array(sorted(float(x.strip(",")) for x in t.split() if x.strip(",") not in ("", "N/A")))
    v = np.frombuffer(run("ffmpeg", "-v", "error", "-i", path, "-map", "0:v:0", "-fps_mode", "passthrough", "-vf", f"scale={W}:{H}:flags=area,format=gray", "-f", "rawvideo", "-"), np.uint8)
    n = min(len(t), len(v) // (W * H)); v = v[:n * W * H].reshape(n, H, W).astype(np.float32) / 255
    a = np.frombuffer(run("ffmpeg", "-v", "error", "-i", path, "-map", "0:a:0", "-ac", "1", "-ar", str(RATE), "-af", "aresample=async=1:first_pts=0", "-f", "f32le", "-"), np.float32)
    if n < 30 or len(a) < RATE: sys.exit("Filmul e prea scurt sau nu are sunet.")
    return t[:n], v ** 2.2, a            # lumină adevărată, nu trepte de ecran


def box(text):
    if not text: return None
    x0, y0, x1, y1 = (float(x) for x in text.split(","))
    m = np.zeros((H, W), bool); m[int(y0 * H):max(int(y0 * H) + 1, int(np.ceil(y1 * H))), int(x0 * W):max(int(x0 * W) + 1, int(np.ceil(x1 * W)))] = True
    return m


# ---------------------------------------------------------------- sunetul

def band(a, lo, hi, step=0.002):
    """Tăria unei benzi, la fiecare 2 ms."""
    n = len(a); f = np.fft.rfftfreq(n, 1 / RATE); s = np.fft.rfft(a); s[(f < lo) | (f > hi)] = 0
    x = np.abs(np.fft.irfft(s, n)); k = int(RATE * step); m = n // k
    return x[:m * k].reshape(m, k).mean(1)


def clicks(a):
    """Clicurile de 1800 Hz ale aplicației: scurte, la 1,2 secunde unul de altul."""
    e = band(a, 1500, 2100); base = np.maximum(np.convolve(e, np.ones(150) / 150, "same"), 1e-7); r = e / base
    before = np.concatenate([np.zeros(10), np.convolve(e, np.ones(8) / 8, "full")[:len(e)]])[:len(e)]
    up = e / np.maximum(before, 1e-7 + 0.02 * e.max()); peak = [i for i in np.argsort(-e)[:4000] if r[i] > 4 and up[i] > 3]
    out = []
    for i in peak:
        if all(abs(i - j) > 200 for j in out): out.append(int(i))
    c = np.array(sorted(out)) * 0.002
    # începutul clicului, nu vârful lui
    fine = []
    for x in c:
        i = int(x / 0.002); top = e[max(0, i - 8):i + 8].max(); j = i
        while j > 0 and i - j < 12 and e[j - 1] > 0.25 * top: j -= 1
        fine.append(j * 0.002)
    c = np.array(fine)
    # rămân cele care au un vecin la distanța potrivită
    return np.array([x for x in c if np.any(np.abs(np.abs(c - x) - EVERY) < 0.02)])


def kicks(a):
    """Loviturile tobei mari, după creșterea bruscă a basului."""
    e = np.sqrt(np.convolve(band(a, 40, 150) ** 2, np.ones(5) / 5, "same")); lag = 8
    up = np.concatenate([np.zeros(lag), np.maximum(0, e[lag:] - e[:-lag])]); lim = np.percentile(up, 97) * 0.6; out = []
    for i in range(1, len(up) - 1):
        if up[i] > lim and up[i] >= up[i - 1] and up[i] > up[i + 1] and (not out or i - out[-1] > 110): out.append(i)
    # începutul loviturii, nu mijlocul ei
    at = []
    for i in out:
        top = e[i:i + 15].max(); lo = e[max(0, i - 40):i].min() if i else 0; j = min(len(e) - 1, i + 8)
        while j > 0 and i - j < 30 and e[j - 1] > lo + 0.12 * (top - lo): j -= 1
        at.append(j * 0.002)
    return np.array(at)


# ---------------------------------------------------------------- lumina

def rises(t, y, least):
    """Momentele în care lumina urcă: (când e la jumătate, cu cât a urcat)."""
    d = np.diff(y); out = []; i = 0
    while i < len(d):
        if d[i] <= 0: i += 1; continue
        j = i
        while j < len(d) and d[j] > 0: j += 1
        lo, hi = y[i], y[j]; frame = np.median(np.diff(t[max(0, i - 5):j + 6]))
        if hi - lo > least:
            half = lo + (hi - lo) / 2; k = i
            while y[k + 1] < half: k += 1
            part = (half - y[k]) / max(1e-9, y[k + 1] - y[k])
            out.append((t[k] + part * (t[k + 1] - t[k]) + SHUTTER * frame, hi - lo))
        i = j
    return out


def flash_delay(t, y, at, most=0.45):
    """Pentru fiecare clic: după cât timp se aprinde lumina."""
    out = []; frame = np.median(np.diff(t))
    for c in at:
        m = (t > c - 0.12) & (t < c + most)
        if m.sum() < 5: continue
        tt, yy = t[m], y[m]; lo = np.median(yy[tt < c + 0.01]) if np.any(tt < c + 0.01) else yy.min(); hi = yy.max()
        if hi - lo < 0.15 * max(1e-6, np.percentile(y, 99) - np.percentile(y, 5)): continue
        k = int(np.argmax(yy > lo + (hi - lo) / 2))
        if k == 0: continue
        part = (lo + (hi - lo) / 2 - yy[k - 1]) / max(1e-9, yy[k] - yy[k - 1]); out.append(tt[k - 1] + part * (tt[k] - tt[k - 1]) + SHUTTER * frame - c)
    return np.array(out)


def say(name, d, frame):
    if len(d) < 2: print(f"  {name}: nu se vede destul de clar în film."); return None
    m = np.median(d) * 1000; print(f"  {name}: {m:4.0f} ms după clic   (din {len(d)} clipiri, între {np.percentile(d, 10) * 1000:.0f} și {np.percentile(d, 90) * 1000:.0f} ms, precizie ± {frame * 500:.0f} ms)"); return m


def places(t, v, at):
    """Fără zone date: întârzierea fiecărui loc din imagine; ce se aprinde devreme și ce se aprinde târziu."""
    B = 4; g = v.reshape(len(v), H // B, B, W // B, B).mean((2, 4)); out = []
    for r in range(g.shape[1]):
        for c in range(g.shape[2]):
            y = g[:, r, c]; amp = np.percentile(y, 97) - np.percentile(y, 20)
            if amp < 0.02: continue
            d = flash_delay(t, y, at)
            if len(d) >= max(2, len(at) // 2) and np.percentile(d, 80) - np.percentile(d, 20) < 0.06: out.append((np.median(d), r, c))
    return out


# ---------------------------------------------------------------- probele

def calibrate(t, v, a, args, only=None):
    at = clicks(a) - args.metri * 0.0029; frame = np.median(np.diff(t)); res = {}
    if only is not None: at = at[:only]
    if len(at) < 3: print("Nu aud clicurile. Telefonul care face clic trebuie să fie aproape de camera care filmează, cu volumul mare, fără muzică."); return None
    print(f"Am găsit {len(at)} clicuri; filmul are {1 / frame:.0f} cadre pe secundă.")
    zones = [("panourile", box(args.perete)), ("capetele", box(args.capete))]
    if any(z is not None for _, z in zones):
        for n, z in zones:
            if z is not None: res[n] = say(n, flash_delay(t, v[:, z].mean(1), at), frame)
    else:
        res["tot"] = say("toată camera", flash_delay(t, v.mean((1, 2)), at), frame); p = places(t, v, at)
        if p:
            d = np.array([x[0] for x in p]); print(f"  cel mai devreme se aprinde ceva la {np.percentile(d, 5) * 1000:.0f} ms, cel mai târziu la {np.percentile(d, 95) * 1000:.0f} ms ({len(p)} locuri din imagine)")
            print("  Ca să văd separat panourile și capetele, spune-mi unde sunt: --perete x0,y0,x1,y1 --capete x0,y0,x1,y1")
    w, h = res.get("panourile"), res.get("capetele")
    if w is not None and h is not None:
        x = h - w; print("\nÎn aplicație, Super Sync 2.0 → Avansat → Timpii:")
        if abs(x) < max(12, frame * 500): print("  panourile și capetele se aprind împreună (diferența e sub precizia filmului); lasă-le așa.")
        elif x > 0: print(f"  «Panourile așteaptă»: cu {x:.0f} ms mai mult decât acum.")
        else: print(f"  «Capetele așteaptă»: cu {-x:.0f} ms mai mult decât acum.")
    return res


def best_lag(a, b, step, lo=-0.1, hi=0.45):
    """Cu cât vine b după a (două șiruri pe același pas)."""
    a = a - a.mean(); b = b - b.mean(); lags = range(int(lo / step), int(hi / step) + 1); n = min(len(a), len(b))
    r = [np.dot(a[max(0, -k):n - max(0, k)], b[max(0, k):n - max(0, -k)]) for k in lags]; k = int(np.argmax(r)); s = r[k] / max(1e-9, np.sqrt(np.dot(a, a) * np.dot(b, b)))
    return (k + lags[0]) * step, s


def comb(times, weights, n, step):
    x = np.zeros(n)
    for t, w in zip(times, weights):
        i = int(round(t / step))
        for k in range(-6, 7):
            if 0 <= i + k < n: x[i + k] += w * np.exp(-0.5 * (k / 2.5) ** 2)
    return x


def session(t, v, a, path, args):
    log = []
    for n, l in enumerate(open(path, encoding="utf-8"), 1):
        try: log.append(json.loads(l))
        except ValueError: print(f"  rândul {n} din jurnal e tăiat; îl sar.")
    marks = [x["t"] for x in log if x["k"] == "mark"]; frame = np.median(np.diff(t)); step = 0.004; res = {}
    if not marks: sys.exit("Jurnalul nu are semnele de la început.")
    c = clicks(a) - args.metri * 0.0029; best = None
    # aceleași patru clicuri în film și în jurnal
    for x in c:
        for m in marks:
            off = x - m; hit = [abs(c - (k + off)).min() for k in marks]; good = sum(h < 0.05 for h in hit)
            if best is None or (good, -sum(min(h, 0.05) for h in hit)) > best[0]: best = ((good, -sum(min(h, 0.05) for h in hit)), off)
    if best is None or best[0][0] < min(3, len(marks)): sys.exit("Nu găsesc în film clicurile de la începutul probei. Pornește filmarea înainte de «Începe proba».")
    off = float(np.median([c[np.argmin(abs(c - (m + best[1])))] - m for m in marks])); print(f"Jurnalul începe la secunda {off:.2f} din film ({best[0][0]} din {len(marks)} clicuri găsite).")
    first = np.array([m + off for m in marks]); wall = box(args.perete); head = box(args.capete); all_ = v.mean((1, 2))
    res["semne"] = say("clipirile de la început", flash_delay(t, all_, first), frame)

    end = off + max(x["t"] for x in log); music = (t > first[-1] + 1.5) & (t < end)
    if music.sum() < 100: print("După semne e prea puțină muzică în film."); return res
    grid = np.arange(first[-1] + 1.5, min(end, t[-1]), step)
    def light(mask): return np.interp(grid, t, v[:, mask].mean(1) if mask is not None else all_)
    def up(y): k = max(1, int(round(frame / step))); return np.concatenate([np.zeros(k), np.maximum(0, y[k:] - y[:-k])])
    print("\nDe la comandă la lumină, pe toată piesa:")
    for name, who, mask in (("panourile", ("wall",), wall), ("capetele", ("head1", "head2"), head)):
        r = [x for x in log if x["k"] == "rise" and x["who"] in who]
        if len(r) < 10: print(f"  {name}: prea puține aprinderi în jurnal."); continue
        x = comb([q["at"] + off - grid[0] for q in r], [q["by"] for q in r], len(grid), step); y = up(light(mask)); lag, s = best_lag(x, y, step)
        lag -= (0.5 - SHUTTER) * frame            # creșterea se vede abia la cadrul următor
        if s < 0.08: print(f"  {name}: legătura cu filmul e prea slabă ca să dau un număr ({s:.2f})."); continue
        third = len(grid) // 3; l0, l2 = best_lag(x[:third], y[:third], step)[0], best_lag(x[-third:], y[-third:], step)[0]
        print(f"  {name}: {lag * 1000:4.0f} ms   (potrivire {s:.2f}; la sfârșit față de început {1000 * (l2 - l0):+.0f} ms)" + ("" if mask is not None else "   – din toată imaginea; mai exact cu --perete și --capete")); res[name] = lag * 1000

    k = kicks(a) - args.metri * 0.0029; k = k[(k > grid[0]) & (k < grid[-1])]; tt = t[music]
    print("\nCe se vede față de toba mare auzită în film:")
    for name, mask in (("panourile", wall), ("capetele", head)) if wall is not None or head is not None else (("lumina", None),):
        if name != "lumina" and mask is None: continue
        y = (v[:, mask].mean(1) if mask is not None else all_)[music]; r = [q for q, _ in rises(tt, y, 0.12 * (np.percentile(y, 98) - np.percentile(y, 10)))]
        if len(k) < 8 or len(r) < 8: print(f"  {name}: prea puține lovituri clare."); continue
        d = np.array([min((q - x for q in r), key=abs) for x in k]); near = d[abs(d) < 0.16]
        if len(near) < 8: print(f"  {name}: lumina nu urmează toba ({len(near)} din {len(k)} lovituri)."); continue
        print(f"  {name}: lumina vine la {np.median(near) * 1000:+4.0f} ms față de tobă; eroarea mediană {np.median(abs(near)) * 1000:.0f} ms (ținta: sub 50 ms), {100 * np.mean(abs(near) < 0.05):.0f} % sub 50 ms; au primit lumină {len(near)} din {len(k)} lovituri")
        res["toba " + name] = np.median(near) * 1000
    b = [x["bpm"] for x in log if x["k"] == "beat"]; print(f"\nÎn jurnal: {len(b)} bătăi" + (f", {np.median(b):.0f} BPM" if b else "") + f", {sum(x['k'] == 'decision' for x in log)} decizii, {sum(x['k'] == 'error' for x in log)} erori de rețea.")
    e = [v for q, v in res.items() if q.startswith("toba ")]
    if e and abs(np.mean(e)) > max(15, frame * 500): print(f"În aplicație, Super Sync 2.0 → Avansat → «Lumina pornește înaintea bătăii»: cu {abs(np.mean(e)):.0f} ms {'mai mult' if np.mean(e) > 0 else 'mai puțin'} decât acum.")
    elif e: print("Lumina și toba sunt împreună, în limita preciziei filmului.")
    return res


# ---------------------------------------------------------------- proba uneltei

def fake(path, wall_ms, head_ms, fps, log=None, seconds=22.0, noise=0.01, lead_ms=0, shutter=1.0):
    """Un film fabricat: clicuri, panouri în stânga, capete în dreapta, fiecare cu întârzierea lui."""
    rng = np.random.default_rng(4); big = 48000; n = int(seconds * big); s = rng.normal(0, 0.004, n); at = [2.0 + EVERY * i for i in range(4 if log else int((seconds - 3) / EVERY))]
    def put(t0, y):
        i = int(t0 * big); m = min(len(y), n - i)
        if m > 0: s[i:i + m] += y[:m]
    u = np.arange(int(0.04 * big)) / big
    for x in at: put(x, 0.7 * np.sin(2 * np.pi * 1800 * u) * np.exp(-u / 0.006))
    on = [(x, 0.12, 1.0, 1.0) for x in at]; lines = []
    if log:
        beat = 60 / 126; b0 = at[-1] + 2.2; u = np.arange(int(0.25 * big)) / big; beats = [b0 + i * beat for i in range(int((seconds - b0 - 0.6) / beat))]; zero = at[0] - 1.3
        lines = [dict(k="start", t=0.0)] + [dict(k="mark", t=x - zero, n=i + 1, click=True) for i, x in enumerate(at)]
        for i, x in enumerate(beats):
            put(x, 0.5 * np.sin(2 * np.pi * (55 * u + 6 * (1 - np.exp(-u / 0.02)))) * np.exp(-u / 0.08)); q = x - lead_ms / 1000; w = 0.4 + 0.5 * rng.random(); on.append((q, 0.16, w, w if i % 2 else 0)); lines.append(dict(k="beat", t=x - zero, bpm=126.0)); lines.append(dict(k="rise", t=q - zero, who="wall", at=q - zero, by=round(w, 2)))
            if i % 2: lines.append(dict(k="rise", t=q - zero, who="head1", at=q - zero, by=round(w, 2)))
        lines.sort(key=lambda x: x["t"]); open(log, "w").write("\n".join(json.dumps(x) for x in lines) + "\n")
    fine = 8; F = int(seconds * fps); tt = np.arange(F * fine) / (fps * fine); wl = np.full(len(tt), 0.02); hl = np.full(len(tt), 0.02)
    for x, l, w, h in on: wl[(tt >= x + wall_ms / 1000) & (tt < x + wall_ms / 1000 + l)] = w; hl[(tt >= x + head_ms / 1000) & (tt < x + head_ms / 1000 + l)] = max(h, 0.02)
    k = int(fine * shutter); wl = wl.reshape(F, fine)[:, :k].mean(1); hl = hl.reshape(F, fine)[:, :k].mean(1); fr = np.zeros((F, 180, 320), np.float32); fr[:, 40:140, 20:170] = wl[:, None, None]; fr[:, 20:120, 210:300] = hl[:, None, None]
    fr = np.clip(fr + rng.normal(0, noise, (1, 180, 320)), 0, 1) ** (1 / 2.2); d = os.path.dirname(path)
    (s.clip(-1, 1) * 32000).astype(np.int16).tofile(os.path.join(d, "a.pcm")); (fr * 255).astype(np.uint8).tofile(os.path.join(d, "v.raw"))
    run("ffmpeg", "-y", "-v", "error", "-f", "rawvideo", "-pix_fmt", "gray", "-s", "320x180", "-r", str(fps), "-i", os.path.join(d, "v.raw"), "-f", "s16le", "-ar", str(big), "-ac", "1", "-i", os.path.join(d, "a.pcm"), "-pix_fmt", "yuv420p", "-c:v", "libx264", "-preset", "veryfast", "-crf", "20", "-c:a", "aac", path)


def selftest():
    bad = 0
    def check(what, got, want, tol):
        nonlocal bad; ok = got is not None and abs(got - want) <= tol; bad += not ok; print(f"  -> {what}: măsurat {'nimic' if got is None else round(got)} ms, adevărat {want} ms  {'BINE' if ok else 'GREȘIT'}\n")
    with tempfile.TemporaryDirectory() as d:
        f = os.path.join(d, "f.mp4"); j = os.path.join(d, "s.jsonl"); a = argparse.Namespace(perete="0.08,0.25,0.5,0.75", capete="0.68,0.15,0.9,0.6", metri=0.0)
        for fps, w, h, sh in ((30, 70, 130, 1.0), (60, 95, 60, 0.5), (30, 40, 40, 0.5), (60, 180, 240, 1.0)):
            print(f"== clic și lumină, {fps} cadre pe secundă"); fake(f, w, h, fps, shutter=sh); r = calibrate(*load(f), a) or {}; tol = 500 / fps + 1; check("panourile", r.get("panourile"), w, tol); check("capetele", r.get("capetele"), h, tol)
        for fps, w, h, lead in ((30, 90, 140, 30), (60, 60, 60, 60)):
            print(f"== cu muzică și jurnal, {fps} cadre pe secundă"); fake(f, w, h, fps, j, 40.0, lead_ms=lead); r = session(*load(f), j, a); tol = 500 / fps + 3; check("panourile, de la comandă", r.get("panourile"), w, tol); check("capetele, de la comandă", r.get("capetele"), h, tol); check("panourile, față de tobă", r.get("toba panourile"), w - lead, tol + 5)
    print("Toate probele sunt bune." if not bad else f"{bad} probe greșite."); return bad


if __name__ == "__main__":
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter); p.add_argument("film", nargs="?"); p.add_argument("jurnal", nargs="?"); p.add_argument("--perete"); p.add_argument("--capete"); p.add_argument("--metri", type=float, default=0.0); p.add_argument("--proba", action="store_true"); q = p.parse_args()
    if q.proba: sys.exit(1 if selftest() else 0)
    if not q.film: p.print_help(); sys.exit(2)
    data = load(q.film)
    if q.jurnal: session(*data, q.jurnal, q)
    else: calibrate(*data, q)
