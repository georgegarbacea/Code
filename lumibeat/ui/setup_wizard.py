"""First-run setup: find the controller, show the exact BanlanX settings, test, then calibrate."""
from __future__ import annotations

from PySide6.QtCore import Qt
from PySide6.QtWidgets import (QDialog, QFrame, QHBoxLayout, QLabel, QLineEdit, QListWidget, QListWidgetItem,
                               QSpinBox, QStackedWidget, QVBoxLayout, QWidget)

from ..core.artnet import valid_ipv4
from ..core.mapping import TestPattern
from . import theme as T
from .widgets import button, label
from .wizard import big, para


class SetupWizard(QDialog):
    def __init__(self, ctrl, win):
        super().__init__(win)
        self.ctrl = ctrl
        self.win = win
        self.setWindowTitle("Configurare inițială – LumiBeat Studio")
        self.setMinimumSize(700, 600)
        self.nodes = []
        lay = QVBoxLayout(self)
        lay.setContentsMargins(26, 22, 26, 22)
        lay.setSpacing(12)
        lay.addWidget(big("Configurare inițială", 24))
        self.progress = label("", "muted")
        lay.addWidget(self.progress)
        line = QFrame()
        line.setFixedHeight(1)
        line.setStyleSheet(f"background: {T.BORDER};")
        lay.addWidget(line)
        self.stack = QStackedWidget()
        lay.addWidget(self.stack, 1)
        self._p_welcome()
        self._p_find()
        self._p_banlanx()
        self._p_test()
        self._p_done()
        self.go(0)

    def _page(self):
        w = QWidget()
        v = QVBoxLayout(w)
        v.setContentsMargins(0, 0, 0, 0)
        v.setSpacing(12)
        self.stack.addWidget(w)
        return v

    def go(self, i):
        self.stack.setCurrentIndex(i)
        self.progress.setText(["Bun venit", "Pasul 1 din 3 · controlerul", "Pasul 2 din 3 · aplicația BanlanX",
                               "Pasul 3 din 3 · test", "Gata"][i])

    # ------------------------------------------------------------------ pages
    def _p_welcome(self):
        v = self._page()
        v.addWidget(big("Bun venit în LumiBeat Studio", 18))
        v.addWidget(para(
            "În 3 pași scurți legăm aplicația de controlerul SP801E:<br><br>"
            "1. găsim controlerul în rețea<br>"
            "2. îți arăt exact ce să setezi în aplicația BanlanX de pe telefon<br>"
            "3. testăm că se aprind LED-urile<br><br>"
            "Apoi urmează calibrarea barelor (ordinea și sensul), pe PC sau pe telefon.<br><br>"
            "Înainte: controlerul și sursa LED-urilor sunt pornite, iar telefonul și PC-ul sunt în aceeași rețea WiFi."))
        v.addStretch(1)
        r = QHBoxLayout()
        skip = button("Sari peste")
        skip.clicked.connect(self.skip)
        go = button("Începe", "primary")
        go.setMinimumHeight(46)
        go.clicked.connect(lambda: (self.go(1), self.scan()))
        r.addWidget(skip)
        r.addWidget(go, 1)
        v.addLayout(r)

    def _p_find(self):
        v = self._page()
        v.addWidget(big("Pasul 1 · Găsim controlerul", 18))
        v.addWidget(para("Caut controlere Art-Net în rețea. Selectează-l pe al tău (de obicei apare ca «SP801E…»). "
                         "Dacă nu apare, scrie manual IP-ul din aplicația BanlanX (ecranul Art-Net)."))
        self.list = QListWidget()
        self.list.setMinimumHeight(140)
        v.addWidget(self.list)
        r = QHBoxLayout()
        self.scan_btn = button("↻ Caută din nou")
        self.scan_btn.clicked.connect(self.scan)
        r.addWidget(self.scan_btn)
        r.addWidget(label("IP manual:", "muted"))
        self.ip = QLineEdit(self.ctrl.cfg.network.controller_ip)
        self.ip.setPlaceholderText("ex. 192.168.68.103")
        r.addWidget(self.ip, 1)
        v.addLayout(r)
        self.find_msg = para("")
        v.addWidget(self.find_msg)
        v.addStretch(1)
        nxt = button("Continuă", "primary")
        nxt.setMinimumHeight(46)
        nxt.clicked.connect(self.find_next)
        v.addWidget(nxt)
        self.list.itemSelectionChanged.connect(self._node_selected)

    def _p_banlanx(self):
        v = self._page()
        v.addWidget(big("Pasul 2 · Setează aplicația BanlanX (telefon)", 18))
        r = QHBoxLayout()
        r.addWidget(label("Universuri pe port (Uni Count):", "muted"))
        self.uc = QSpinBox()
        self.uc.setRange(1, 6)
        self.uc.setValue(3)
        self.uc.valueChanged.connect(self._render_banlanx)
        r.addWidget(self.uc)
        r.addWidget(label("Start Universe:", "muted"))
        self.su = QSpinBox()
        self.su.setRange(0, 15)
        self.su.setValue(1)
        self.su.valueChanged.connect(self._render_banlanx)
        r.addWidget(self.su)
        r.addStretch(1)
        v.addLayout(r)
        self.bl_lbl = para("")
        v.addWidget(self.bl_lbl)
        v.addStretch(1)
        nxt = button("Am setat în BanlanX – continuă", "primary")
        nxt.setMinimumHeight(46)
        nxt.clicked.connect(self.banlanx_next)
        v.addWidget(nxt)

    def _p_test(self):
        v = self._page()
        v.addWidget(big("Pasul 3 · Se aprind LED-urile?", 18))
        v.addWidget(para("Am pornit transmisia și un test pe toate porturile: fiecare grup de profile ar trebui să "
                         "aibă o culoare (roșu, verde, albastru, alb). Nu contează încă dacă ordinea sau lungimea sunt "
                         "corecte – asta reglăm la calibrare.<br><br><b>Se aprinde ceva pe perete?</b>"))
        self.test_msg = para("")
        v.addWidget(self.test_msg)
        v.addStretch(1)
        r = QHBoxLayout()
        no = button("Nu se aprinde nimic")
        no.clicked.connect(self.test_no)
        yes = button("Da, se aprind", "primary")
        yes.setMinimumHeight(46)
        yes.clicked.connect(self.test_yes)
        r.addWidget(no)
        r.addWidget(yes, 1)
        v.addLayout(r)

    def _p_done(self):
        v = self._page()
        v.addWidget(big("Legătura funcționează! 🎉", 18))
        v.addWidget(para("Ultimul pas: calibrarea barelor, ca peretele să arate exact ca simulatorul. "
                         "Poți face asta pe PC sau, mai comod, pe telefon (tabul <b>Calibrare</b>, stând în fața peretelui)."))
        v.addStretch(1)
        r = QHBoxLayout()
        later = button("Mai târziu")
        later.clicked.connect(self.finish)
        cal = button("Pornește calibrarea pe PC", "primary")
        cal.setMinimumHeight(46)
        cal.clicked.connect(self.calibrate)
        r.addWidget(later)
        r.addWidget(cal, 1)
        v.addLayout(r)

    # ------------------------------------------------------------------ logic
    def scan(self):
        from .setup_pages import Worker
        self.list.clear()
        self.list.addItem("Caut…")
        self.scan_btn.setEnabled(False)
        self._w = Worker()
        self._w.done.connect(self._scanned)
        self._w.run(lambda: self.ctrl.discover(2.5))

    def _scanned(self, nodes):
        self.scan_btn.setEnabled(True)
        self.list.clear()
        by_ip = {}
        for n in (nodes if isinstance(nodes, list) else []):
            by_ip.setdefault(n.ip, []).append(n)
        self.nodes = by_ip
        if not by_ip:
            self.list.addItem("Niciun controler nu a răspuns – scrie IP-ul manual.")
            return
        for ip, ns in by_ip.items():
            unis = sorted({u for n in ns for u in n.sw_out})
            n0 = ns[0]
            it = QListWidgetItem(f"{'★ ' if n0.looks_like_sp801e else ''}{n0.short_name or 'Nod Art-Net'}  ·  {ip}  ·  "
                                 f"universuri: {', '.join(map(str, unis)) or '-'}")
            it.setData(Qt.UserRole, ip)
            self.list.addItem(it)
        self.list.setCurrentRow(0)

    def _node_selected(self):
        it = self.list.currentItem()
        ip = it.data(Qt.UserRole) if it else None
        if ip:
            self.ip.setText(ip)
            ns = self.nodes.get(ip, [])
            unis = sorted({u for n in ns for u in n.sw_out})
            if unis and len(unis) % 4 == 0:
                self.uc.setValue(max(1, len(unis) // 4))
                self.su.setValue(min(unis))

    def find_next(self):
        ip = self.ip.text().strip()
        if not valid_ipv4(ip):
            self.find_msg.setText(f"<span style='color:{T.WARN}'>Scrie un IP valid (ex. 192.168.68.103).</span>")
            return
        self.find_msg.setText("")
        self.go(2)
        self._render_banlanx()

    def _render_banlanx(self):
        uc, su = self.uc.value(), self.su.value()
        rows = "".join(f"<tr><td><b>Port {i + 1}</b></td><td>Uni Count <b>{uc}</b></td>"
                       f"<td>0:0:{su + i * uc} – 0:0:{su + i * uc + uc - 1}</td></tr>" for i in range(4))
        self.bl_lbl.setText(
            "În BanlanX → modul <b>Art-Net</b> → <b>Modify</b>, pune:<br><br>"
            f"<table cellpadding=6><tr><td><b>Channels per Universe</b></td><td colspan=2><b>510</b></td></tr>"
            f"<tr><td><b>Start Universe</b></td><td colspan=2><b>0 : 0 : {su}</b></td></tr>{rows}</table><br>"
            f"Coloana «Universes» trebuie să arate ca mai sus. Cu {uc} universuri/port încap până la {uc * 170} pixeli "
            "pe port. Apoi <b>închide aplicația BanlanX</b>.")

    def banlanx_next(self):
        cfg = self.ctrl.cfg.copy()
        uc, su = self.uc.value(), self.su.value()
        n = cfg.network
        n.controller_ip = self.ip.text().strip()
        n.output_enabled = True
        n.full_packets = True
        n.universes_per_port = uc
        for i, pc in enumerate(cfg.ports):
            pc.universe = su + i * uc
            pc.start_channel = 1
            pc.pixels_per_universe = 170
        self.ctrl.apply_config(cfg, restart_audio=False)
        self.ctrl.set_test(TestPattern(kind="ports"))
        self.go(3)

    def test_no(self):
        self.test_msg.setText(
            f"<span style='color:{T.WARN}'>Verifică: aplicația BanlanX e închisă; în BanlanX e selectat modul Art-Net "
            "și valorile de la pasul 2; IP-ul e corect. Poți folosi și «Scanare universuri» din pagina Rețea – "
            "aprinde pe rând fiecare univers ca să vezi ce ascultă controlerul.</span>")

    def test_yes(self):
        self.ctrl.set_test(None)
        self.go(4)

    def _mark_done(self):
        cfg = self.ctrl.cfg.copy()
        cfg.app.first_run = False
        self.ctrl.apply_config(cfg, restart_audio=False)

    def skip(self):
        self._mark_done()
        self.accept()

    def finish(self):
        self._mark_done()
        self.win.toast("Configurare salvată")
        self.accept()

    def calibrate(self):
        self._mark_done()
        self.accept()
        from .wizard import CalibrationWizard
        dlg = CalibrationWizard(self.ctrl, self.win)
        dlg.setModal(True)
        dlg.show()

    def done(self, r):
        self.ctrl.set_test(None)
        super().done(r)
