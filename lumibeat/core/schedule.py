"""Schedules (fixed time, sunset, sunrise) and the automatic Party switch."""
from __future__ import annotations

import datetime as dt
import logging
import math

log = logging.getLogger("lumibeat.schedule")

DAYS = ["Lu", "Ma", "Mi", "Jo", "Vi", "Sâ", "Du"]


def sun_times(day: dt.date, lat: float, lon: float) -> tuple[dt.datetime | None, dt.datetime | None]:
    """Local sunrise / sunset (NOAA algorithm, ~1 min accuracy). None in polar day/night."""
    n = day.timetuple().tm_yday
    gamma = 2 * math.pi / 365 * (n - 1)
    eqtime = 229.18 * (0.000075 + 0.001868 * math.cos(gamma) - 0.032077 * math.sin(gamma)
                       - 0.014615 * math.cos(2 * gamma) - 0.040849 * math.sin(2 * gamma))
    decl = (0.006918 - 0.399912 * math.cos(gamma) + 0.070257 * math.sin(gamma) - 0.006758 * math.cos(2 * gamma)
            + 0.000907 * math.sin(2 * gamma) - 0.002697 * math.cos(3 * gamma) + 0.00148 * math.sin(3 * gamma))
    zen = math.radians(90.833)
    latr = math.radians(lat)
    c = math.cos(zen) / (math.cos(latr) * math.cos(decl)) - math.tan(latr) * math.tan(decl)
    if c < -1 or c > 1:
        return None, None
    ha = math.degrees(math.acos(c))
    utc_mid = dt.datetime(day.year, day.month, day.day, tzinfo=dt.timezone.utc)

    def at(minutes):
        t = utc_mid + dt.timedelta(minutes=minutes)
        return t.astimezone().replace(tzinfo=None)

    return at(720 - 4 * (lon + ha) - eqtime), at(720 - 4 * (lon - ha) - eqtime)


def trigger_time(entry: dict, day: dt.date, lat: float, lon: float) -> dt.datetime | None:
    kind = entry.get("kind", "time")
    off = dt.timedelta(minutes=int(entry.get("offset_min", 0)))
    if kind in ("sunset", "sunrise"):
        rise, sset = sun_times(day, lat, lon)
        base = sset if kind == "sunset" else rise
        return base + off if base else None
    try:
        hh, mm = (int(x) for x in str(entry.get("time", "20:00")).split(":"))
    except ValueError:
        return None
    return dt.datetime(day.year, day.month, day.day, hh, mm) + off


def describe(entry: dict) -> str:
    kind = entry.get("kind", "time")
    off = int(entry.get("offset_min", 0))
    when = {"sunset": "la apus", "sunrise": "la răsărit"}.get(kind, f"la {entry.get('time', '20:00')}")
    if kind != "time" and off:
        when += f" {'+' if off > 0 else '−'}{abs(off)} min"
    days = entry.get("days", list(range(7)))
    d = "zilnic" if len(days) == 7 else ", ".join(DAYS[i] for i in sorted(days))
    return f"{when}, {d}"


class Scheduler:
    def __init__(self, ctrl):
        self.ctrl = ctrl
        self.done: set[str] = set()       # "index|date" already executed
        self.music_since: float | None = None
        self.silence_since: float | None = None
        self.auto_on = False

    def tick(self, now: dt.datetime | None = None, mono: float | None = None) -> None:
        import time
        now = now or dt.datetime.now()
        mono = time.monotonic() if mono is None else mono
        cfg = self.ctrl.cfg
        lat, lon = cfg.app.latitude, cfg.app.longitude
        for i, e in enumerate(cfg.schedules):
            if not e.get("enabled", True):
                continue
            if now.weekday() not in e.get("days", list(range(7))):
                continue
            t = trigger_time(e, now.date(), lat, lon)
            key = f"{i}|{now.date()}|{e.get('action')}"
            if t is None or key in self.done:
                continue
            if t <= now < t + dt.timedelta(minutes=5):
                self.done.add(key)
                self.run(e.get("action", ""))
        self.auto_party(mono)

    def run(self, action: str) -> None:
        log.info("schedule action %s", action)
        c = self.ctrl
        if action == "off":
            c.set_state(led_on=False)
        elif action == "on":
            c.set_state(led_on=True)
        elif action.startswith("scene:"):
            c.apply_scene(action[6:])
        elif action.startswith("ambient:"):
            c.set_state(led_on=True, mode="ambient", ambient_scene=action[8:])
        elif action.startswith("party:"):
            c.set_state(led_on=True, mode="party", party_preset=action[6:])
        elif action.startswith("preset:"):
            c.apply_preset(action[7:])
            c.set_state(led_on=True)

    def auto_party(self, mono: float) -> None:
        st = self.ctrl.store.snapshot()
        if not st.auto_party or not st.led_on:
            self.music_since = self.silence_since = None
            self.auto_on = False
            return
        f = self.ctrl.analyzer.snapshot()
        playing = not f.silent and f.level > 0.05
        if playing:
            self.silence_since = None
            self.music_since = self.music_since or mono
            if st.mode != "party" and mono - self.music_since > 5.0:
                self.ctrl.set_state(mode="party")
                self.auto_on = True
        else:
            self.music_since = None
            self.silence_since = self.silence_since or mono
            if self.auto_on and st.mode == "party" and mono - self.silence_since > st.auto_party_off_min * 60:
                self.ctrl.set_state(mode="ambient", ambient_scene=st.auto_party_scene)
                self.auto_on = False
