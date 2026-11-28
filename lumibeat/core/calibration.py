"""Calibration session shared by the desktop wizard and the phone remote.

The session addresses the *physical* DATA chain of every port (independent of the current
profile configuration) and asks two simple questions per segment: which profile lit up and
whether its green end (start of the data) is at the bottom or at the top.
"""
from __future__ import annotations

import math
import threading

from .mapping import TestPattern

SEGMENTS_PER_PORT = 3
STEPS = ("idle", "count", "segments", "summary", "verify")


class CalibrationSession:
    def __init__(self, ctrl):
        self.ctrl = ctrl
        self.lock = threading.RLock()
        self.step = "idle"
        self.n = 20
        self.si = 0
        self.assign: dict[tuple[int, int], tuple[int, bool]] = {}
        self.skip_ports: set[int] = set()
        self.sel_profile: int | None = None
        self.sel_up: bool | None = None
        self.need_universes: int | None = None
        self.message = ""
        self.steps = [(p, k) for p in range(4) for k in range(SEGMENTS_PER_PORT)]

    # ----------------------------------------------------------------- helpers
    def _changed(self):
        self.ctrl.emit("calib", self.to_dict())

    def _test(self, tp: TestPattern | None):
        self.ctrl.set_test(tp)

    @property
    def active(self) -> bool:
        return self.step != "idle"

    def current(self):
        while self.si < len(self.steps) and self.steps[self.si][0] in self.skip_ports:
            self.si += 1
        return self.steps[self.si] if self.si < len(self.steps) else None

    def used_profiles(self, exclude=None) -> set[int]:
        return {a[0] for s, a in self.assign.items() if s != exclude}

    # ------------------------------------------------------------------- flow
    def start(self):
        with self.lock:
            self.ctrl.engine.scan_universe = None
            if not self.ctrl.cfg.network.output_enabled:
                self.ctrl.set_output_enabled(True)
            p0 = self.ctrl.cfg.profiles[0].pixels
            self.n = p0 if p0 != 84 else 20
            self.assign.clear()
            self.skip_ports.clear()
            self.si = 0
            self.message = ""
            self.step = "count"
            self._show_count()
        self._changed()

    def _show_count(self):
        self._test(TestPattern(kind="chaincount", port=0, index=self.n))

    def change_n(self, d: int):
        self.set_n(self.n + int(d))

    def set_n(self, v: int):
        with self.lock:
            self.n = max(1, min(400, int(v)))
            self._show_count()
        self._changed()

    def nothing_lit(self):
        c = self.ctrl.cfg
        self.message = ("Verifică: «Transmisie LED» pornită, aplicația BanlanX închisă pe telefon, iar universul de "
                        f"start al portului 1 în LumiBeat (acum {c.ports[0].universe}) identic cu cel din BanlanX. "
                        "Poți folosi «Scanare universuri» din pagina Rețea.")
        self._changed()

    def count_done(self):
        with self.lock:
            self.step = "segments"
            self.si = 0
            self.message = ""
            self._show_segment()
        self._changed()

    def _show_segment(self):
        st = self.current()
        if st is None:
            self._to_summary()
            return
        p, k = st
        prev = self.assign.get(st)
        self.sel_profile = prev[0] if prev else None
        self.sel_up = prev[1] if prev else None
        self._test(TestPattern(kind="chain", port=p, index=k * self.n, length=self.n))

    def pick(self, profile: int | None = None, up: bool | None = None):
        """Answer for the current segment; advances when both answers are known."""
        advanced = False
        with self.lock:
            if self.step != "segments":
                return
            if profile is not None:
                self.sel_profile = max(0, min(11, int(profile)))
            if up is not None:
                self.sel_up = bool(up)
            st = self.current()
            if st is not None and self.sel_profile is not None and self.sel_up is not None:
                for s in [s for s, a in self.assign.items() if a[0] == self.sel_profile and s != st]:
                    del self.assign[s]
                self.assign[st] = (self.sel_profile, self.sel_up)
                self.si += 1
                self._show_segment()
                advanced = True
        self._changed()
        return advanced

    def back(self):
        with self.lock:
            if self.step == "segments" and self.si == 0:
                self.step = "count"
                self._show_count()
            elif self.step == "segments":
                self.si -= 1
                while self.si > 0 and self.steps[self.si][0] in self.skip_ports:
                    self.si -= 1
                self.skip_ports.discard(self.steps[self.si][0])
                self._show_segment()
            elif self.step == "summary":
                self.step = "segments"
                self.si = max(0, len(self.steps) - 1)
                while self.si > 0 and self.steps[self.si][0] in self.skip_ports:
                    self.si -= 1
                self._show_segment()
        self._changed()

    def none_lit(self):
        with self.lock:
            st = self.current()
            if st is None:
                return
            p, k = st
            for kk in range(k, SEGMENTS_PER_PORT):
                self.assign.pop((p, kk), None)
            self.skip_ports.add(p)
            self._show_segment()
        self._changed()

    def _to_summary(self):
        self.step = "summary"
        self._test(None)
        per_port = [sum(1 for (p, _k) in self.assign if p == port) * self.n for port in range(4)]
        mx = max(per_port) if per_port else 0
        need = max(1, math.ceil(mx / 170)) if mx else 1
        starts = [pc.universe for pc in self.ctrl.cfg.ports]
        gaps = [starts[i + 1] - starts[i] for i in range(3)]
        have = min(gaps) if all(g > 0 for g in gaps) else need
        self.need_universes = need if need > have else None

    def summary(self) -> dict:
        by_profile = {a[0]: (s, a[1]) for s, a in self.assign.items()}
        rows = []
        for i in range(12):
            if i in by_profile:
                (p, k), up = by_profile[i]
                rows.append({"profile": i + 1, "port": p + 1, "pos": k + 1, "up": up})
            else:
                rows.append({"profile": i + 1, "port": None})
        gaps = []
        for port in range(4):
            ks = sorted(kk for (pp, kk) in self.assign if pp == port)
            if ks:
                missing = [kk + 1 for kk in range(ks[-1]) if kk not in ks]
                if missing:
                    gaps.append({"port": port + 1, "segments": missing})
        base = self.ctrl.cfg.ports[0].universe
        return {"n": self.n, "identified": len(self.assign), "rows": rows, "gaps": gaps,
                "need_universes": self.need_universes,
                "new_starts": [base + (self.need_universes or 0) * i for i in range(4)] if self.need_universes else None}

    def apply(self, universes_confirmed: bool = False) -> str:
        """Returns "ok", or "confirm" if the controller's Uni Count must be changed first."""
        with self.lock:
            if self.need_universes and not universes_confirmed:
                return "confirm"
            cfg = self.ctrl.cfg.copy()
            by_profile = {a[0]: (s, a[1]) for s, a in self.assign.items()}
            for i, pr in enumerate(cfg.profiles):
                pr.pixels = self.n
                pr.skip_pixels = 0
                if i in by_profile:
                    (p, k), up = by_profile[i]
                    pr.port, pr.chain_pos, pr.data_up, pr.enabled = p + 1, k, up, True
                    earlier = sorted(kk for (pp, kk) in self.assign if pp == p and kk < k)
                    prev = earlier[-1] if earlier else -1
                    pr.skip_pixels = (k - prev - 1) * self.n      # keep unidentified segments in the chain
                else:
                    pr.enabled = False
                    pr.chain_pos = 50 + i
            cfg.wall.matrix_rows = int(max(8, min(512, self.n)))
            if self.need_universes:
                base = cfg.ports[0].universe
                for i, pc in enumerate(cfg.ports):
                    pc.universe = base + self.need_universes * i
                cfg.network.universes_per_port = self.need_universes
            self.ctrl.apply_config(cfg, restart_audio=False)
            self.step = "verify"
            self._test(TestPattern(kind="direction", profile=-1))
        self._changed()
        return "ok"

    def close(self):
        with self.lock:
            self.step = "idle"
            self._test(None)
        self._changed()

    # ------------------------------------------------------------------ export
    def to_dict(self) -> dict:
        st = self.current() if self.step == "segments" else None
        d = {"step": self.step, "n": self.n, "message": self.message, "identified": len(self.assign),
             "sel_profile": self.sel_profile, "sel_up": self.sel_up,
             "port": st[0] + 1 if st else None, "segment": st[1] + 1 if st else None,
             "segments_per_port": SEGMENTS_PER_PORT,
             "used": sorted(self.used_profiles(exclude=st))}
        if self.step == "summary":
            d["summary"] = self.summary()
        return d
