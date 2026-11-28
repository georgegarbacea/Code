"""Desktop front-end of the calibration session (the phone remote drives the same session)."""
from __future__ import annotations

from PySide6.QtCore import Qt
from PySide6.QtWidgets import (QButtonGroup, QDialog, QFrame, QHBoxLayout, QLabel, QMessageBox, QPushButton,
                               QStackedWidget, QVBoxLayout, QWidget)

from . import theme as T
from .widgets import button, label


def big(text: str, size: int = 22, color: str = T.TEXT) -> QLabel:
    l = QLabel(text)
    l.setWordWrap(True)
    l.setStyleSheet(f"font-size: {size}px; font-weight: 700; color: {color};")
    return l


def para(text: str) -> QLabel:
    l = QLabel(text)
    l.setWordWrap(True)
    l.setTextFormat(Qt.RichText)
    l.setStyleSheet(f"font-size: 14px; color: {T.TEXT};")
    return l


class WallPicker(QWidget):
    """12 buttons laid out like the wall: 6 | fireplace | 6."""

    def __init__(self, on_pick):
        super().__init__()
        h = QHBoxLayout(self)
        h.setContentsMargins(0, 0, 0, 0)
        h.setSpacing(6)
        self.group = QButtonGroup(self)
        self.buttons = []
        for i in range(12):
            if i == 6:
                fp = QLabel("🔥\nșemineu")
                fp.setAlignment(Qt.AlignCenter)
                fp.setStyleSheet(f"color: {T.WARN}; font-size: 11px; padding: 0 8px;")
                h.addWidget(fp)
            b = QPushButton(str(i + 1))
            b.setCheckable(True)
            b.setCursor(Qt.PointingHandCursor)
            b.setMinimumSize(34, 70)
            b.setStyleSheet("font-size: 16px; font-weight: 700;")
            b.clicked.connect(lambda _=False, k=i: on_pick(k))
            self.group.addButton(b, i)
            self.buttons.append(b)
            h.addWidget(b, 1)

    def set_state(self, selected, used):
        self.group.setExclusive(False)
        for i, b in enumerate(self.buttons):
            b.setChecked(i == selected)
            b.setText(f"{i + 1}\n✓" if i in used and i != selected else str(i + 1))
        self.group.setExclusive(True)


PAGES = {"idle": 0, "count": 1, "segments": 2, "summary": 3, "verify": 4}
TITLES = {"idle": "Început", "count": "Pasul 1 din 3 · numărul de pixeli",
          "segments": "Pasul 2 din 3 · ordinea și direcția", "summary": "Pasul 3 din 3 · aplicare",
          "verify": "Verificare"}


class CalibrationWizard(QDialog):
    def __init__(self, ctrl, win):
        super().__init__(win)
        self.ctrl = ctrl
        self.s = ctrl.calib
        self.win = win
        self.setWindowTitle("Asistent calibrare – LumiBeat Studio")
        self.setMinimumSize(720, 600)
        lay = QVBoxLayout(self)
        lay.setContentsMargins(26, 22, 26, 22)
        lay.setSpacing(14)
        lay.addWidget(big("Asistent calibrare", 24))
        self.progress = label("", "muted")
        lay.addWidget(self.progress)
        line = QFrame()
        line.setFixedHeight(1)
        line.setStyleSheet(f"background: {T.BORDER};")
        lay.addWidget(line)
        self.stack = QStackedWidget()
        lay.addWidget(self.stack, 1)
        self._intro()
        self._count()
        self._segments()
        self._summary()
        self._verify()
        win.bridge.event.connect(self._on_event)
        self.render()

    def _page(self):
        w = QWidget()
        v = QVBoxLayout(w)
        v.setContentsMargins(0, 0, 0, 0)
        v.setSpacing(14)
        self.stack.addWidget(w)
        return v

    def _intro(self):
        v = self._page()
        v.addWidget(big("Facem peretele să se aprindă exact ca în simulator", 18))
        v.addWidget(para(
            "Asistentul aprinde pe rând bucăți din banda LED. Te uiți la perete și apeși <b>pe ce profil</b> s-a "
            "aprins și <b>unde e capătul verde</b> (jos sau sus). La final aplicația setează singură portul, "
            "ordinea, direcția și numărul de pixeli pentru toate cele 12 profile.<br><br>"
            "Profilele se numără <b>de la stânga la dreapta, 1 → 12</b>, privind peretele.<br><br>"
            "📱 Mai comod: același asistent e și pe telefon (tabul <b>Calibrare</b> din interfața web), "
            "ca să stai în fața peretelui."))
        v.addStretch(1)
        b = button("Începe", "primary")
        b.setMinimumHeight(48)
        b.clicked.connect(self.s.start)
        v.addWidget(b)

    def _count(self):
        v = self._page()
        v.addWidget(big("Pasul 1 · Câți pixeli are un profil?", 18))
        v.addWidget(para(
            "S-a aprins <b>începutul lanțului de pe portul 1</b> (alb, cu ultimul punct <b style='color:#ff5c6c'>roșu</b>).<br>"
            "Apasă <b>+</b> până când lumina umple <b>exact un profil</b>, cu punctul roșu chiar în capăt. "
            "Dacă trece pe profilul următor, apasă <b>−</b>."))
        row = QHBoxLayout()
        row.addStretch(1)
        for d in (-10, -1, None, 1, 10):
            if d is None:
                self.n_lbl = big("20", 46, T.A2)
                self.n_lbl.setAlignment(Qt.AlignCenter)
                self.n_lbl.setMinimumWidth(140)
                row.addWidget(self.n_lbl)
                continue
            b = button(f"{d:+d}")
            b.setMinimumSize(70, 56)
            b.setStyleSheet("font-size: 18px; font-weight: 700;")
            b.clicked.connect(lambda _=False, dd=d: self.s.change_n(dd))
            row.addWidget(b)
        row.addStretch(1)
        v.addLayout(row)
        v.addWidget(label("pixeli", "muted"), 0, Qt.AlignHCenter)
        v.addStretch(1)
        self.count_msg = para("")
        v.addWidget(self.count_msg)
        nothing = button("Nu se aprinde nimic pe perete")
        nothing.clicked.connect(self.s.nothing_lit)
        v.addWidget(nothing)
        ok = button("Gata – lumina umple exact un profil", "primary")
        ok.setMinimumHeight(48)
        ok.clicked.connect(self.s.count_done)
        v.addWidget(ok)

    def _segments(self):
        v = self._page()
        self.seg_title = big("", 18)
        v.addWidget(self.seg_title)
        v.addWidget(para("Pe perete s-a aprins un profil: capătul <b style='color:#3ddc97'>VERDE</b> e începutul, "
                         "capătul <b style='color:#ff5c6c'>ROȘU</b> e sfârșitul."))
        v.addWidget(label("1. PE CE PROFIL S-A APRINS?", "section"))
        self.picker = WallPicker(lambda i: self.s.pick(profile=i))
        v.addWidget(self.picker)
        v.addWidget(label("2. UNDE E CAPĂTUL VERDE?", "section"))
        r = QHBoxLayout()
        self.b_down = button("⬇  Jos")
        self.b_up = button("⬆  Sus")
        for b, up in ((self.b_down, True), (self.b_up, False)):
            b.setCheckable(True)
            b.setMinimumHeight(54)
            b.setStyleSheet("font-size: 17px; font-weight: 700;")
            b.clicked.connect(lambda _=False, u=up: self.s.pick(up=u))
            r.addWidget(b)
        v.addLayout(r)
        v.addStretch(1)
        r2 = QHBoxLayout()
        back = button("← Înapoi")
        back.clicked.connect(self.s.back)
        none = button("Nu s-a aprins nimic")
        none.setToolTip("Portul are mai puține profile – trece la portul următor")
        none.clicked.connect(self.s.none_lit)
        r2.addWidget(back)
        r2.addWidget(none)
        v.addLayout(r2)

    def _summary(self):
        v = self._page()
        v.addWidget(big("Verifică și aplică", 18))
        self.sum_lbl = para("")
        v.addWidget(self.sum_lbl, 1)
        r = QHBoxLayout()
        back = button("← Înapoi")
        back.clicked.connect(self.s.back)
        again = button("Reia de la început")
        again.clicked.connect(self.s.start)
        ap = button("Aplică setările", "primary")
        ap.setMinimumHeight(48)
        ap.clicked.connect(self.apply)
        r.addWidget(back)
        r.addWidget(again)
        r.addWidget(ap, 1)
        v.addLayout(r)

    def _verify(self):
        v = self._page()
        v.addWidget(big("Verificare finală", 18))
        v.addWidget(para(
            "Pe perete rulează testul de direcție. Pe <b>fiecare</b> profil trebuie să vezi "
            "<b style='color:#ff5c6c'>roșu jos</b>, <b style='color:#4f8bff'>albastru sus</b> și un "
            "<b>punct alb care urcă</b>.<br><br>Dacă e așa, efectele vor arăta pe perete ca în simulator."))
        v.addStretch(1)
        r = QHBoxLayout()
        no = button("Nu – reiau")
        no.clicked.connect(self.s.start)
        yes = button("Da, arată corect ✓", "primary")
        yes.setMinimumHeight(48)
        yes.clicked.connect(self.finish)
        r.addWidget(no)
        r.addWidget(yes, 1)
        v.addLayout(r)

    # ------------------------------------------------------------------ render
    def _on_event(self, what, data):
        if what == "calib":
            self.render()

    def render(self):
        s = self.s
        self.stack.setCurrentIndex(PAGES.get(s.step, 0))
        self.progress.setText(TITLES.get(s.step, ""))
        self.n_lbl.setText(str(s.n))
        self.count_msg.setText(f"<span style='color:{T.WARN}'>{s.message}</span>" if s.message else "")
        if s.step == "segments":
            st = s.current()
            if st:
                self.seg_title.setText(f"Portul {st[0] + 1} · bucata {st[1] + 1} din 3")
                self.picker.set_state(s.sel_profile, s.used_profiles(exclude=st))
                self.b_down.setChecked(s.sel_up is True)
                self.b_up.setChecked(s.sel_up is False)
                self.progress.setText(TITLES["segments"] + f"  ({len(s.assign)} din 12 profile identificate)")
        if s.step == "summary":
            sm = s.summary()
            rows = []
            for r in sm["rows"]:
                if r["port"]:
                    rows.append(f"<tr><td><b>Profil {r['profile']}</b></td><td>Port {r['port']}</td>"
                                f"<td>poziția {r['pos']}</td><td>{'↑ DATA intră jos' if r['up'] else '↓ DATA intră sus'}</td></tr>")
                else:
                    rows.append(f"<tr><td><b>Profil {r['profile']}</b></td><td colspan=3 style='color:{T.WARN}'>"
                                "neidentificat – va fi dezactivat</td></tr>")
            warn = ""
            if sm["need_universes"]:
                warn += (f"<p style='color:{T.WARN}'>⚠ Un port are nevoie de <b>{sm['need_universes']}</b> universuri. "
                         f"Pune în BanlanX <b>Uni Count = {sm['need_universes']}</b> la fiecare port; LumiBeat va folosi "
                         f"universurile {', '.join(map(str, sm['new_starts']))}.</p>")
            if sm["gaps"]:
                g = "; ".join(f"portul {x['port']}: bucata {', '.join(map(str, x['segments']))}" for x in sm["gaps"])
                warn += (f"<p style='color:{T.WARN}'>⚠ Bucăți neidentificate ({g}) – rămân ca spațiu gol în lanț.</p>")
            self.sum_lbl.setText(f"<p>Pixeli pe profil: <b>{sm['n']}</b> · profile identificate: "
                                 f"<b>{sm['identified']} din 12</b></p><table cellpadding=5>{''.join(rows)}</table>{warn}")

    def apply(self):
        res = self.s.apply()
        if res == "confirm":
            n = self.s.need_universes
            q = QMessageBox.question(self, "Universuri",
                                     f"Ai pus deja în BanlanX «Uni Count = {n}» la fiecare port?\n\n"
                                     "Da = aplic și schimb universurile în LumiBeat.\n"
                                     "Nu = fă întâi schimbarea în BanlanX, apoi apasă din nou «Aplică setările».")
            if q == QMessageBox.Yes:
                self.s.apply(universes_confirmed=True)

    def finish(self):
        self.s.close()
        self.win.toast("Calibrare salvată – peretele urmează acum simulatorul")
        self.accept()

    def done(self, r):
        try:
            self.win.bridge.event.disconnect(self._on_event)
        except (RuntimeError, TypeError):
            pass
        if self.s.step != "idle":
            self.s.close()
        super().done(r)
