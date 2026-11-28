"""In-app updates from the project's GitHub Releases (public, no account needed)."""
from __future__ import annotations

import json
import logging
import os
import re
import subprocess
import sys
import tempfile
import urllib.request

from .config import APP_VERSION

log = logging.getLogger("lumibeat.updater")
REPO = "georgegarbacea/Code"
API = f"https://api.github.com/repos/{REPO}/releases/latest"
UA = "LumiBeat-Studio-Updater"


def parse_version(v: str) -> tuple[int, ...]:
    nums = re.findall(r"\d+", v or "")
    return tuple(int(x) for x in nums[:3]) or (0,)


def check_latest(timeout: float = 8.0) -> dict:
    """{'available': bool, 'version', 'notes', 'url', 'size', 'page'}"""
    req = urllib.request.Request(API, headers={"User-Agent": UA, "Accept": "application/vnd.github+json"})
    with urllib.request.urlopen(req, timeout=timeout) as r:
        data = json.loads(r.read().decode("utf-8"))
    tag = data.get("tag_name", "")
    asset = next((a for a in data.get("assets", []) if a.get("name", "").lower().startswith("lumibeat-studio-setup")
                  and a.get("name", "").lower().endswith(".exe")), None)
    return {
        "available": parse_version(tag) > parse_version(APP_VERSION) and asset is not None,
        "version": tag.lstrip("v"),
        "notes": (data.get("body") or "").strip(),
        "url": asset.get("browser_download_url") if asset else "",
        "size": asset.get("size", 0) if asset else 0,
        "page": data.get("html_url", ""),
    }


def download(url: str, progress=None) -> str:
    dest = os.path.join(tempfile.gettempdir(), os.path.basename(url.split("?")[0]) or "LumiBeat-Studio-Setup.exe")
    req = urllib.request.Request(url, headers={"User-Agent": UA})
    with urllib.request.urlopen(req, timeout=30) as r, open(dest + ".part", "wb") as fh:
        total = int(r.headers.get("Content-Length") or 0)
        got = 0
        while True:
            chunk = r.read(256 * 1024)
            if not chunk:
                break
            fh.write(chunk)
            got += len(chunk)
            if progress and total:
                progress(got / total)
    os.replace(dest + ".part", dest)
    return dest


def run_installer(path: str) -> None:
    """Start the installer silently; it closes this app, updates and starts it again."""
    if sys.platform != "win32":
        raise RuntimeError("Actualizarea automată funcționează doar pe Windows.")
    log.info("starting installer %s", path)
    subprocess.Popen([path, "/SILENT", "/SUPPRESSMSGBOXES", "/NORESTART", "/CLOSEAPPLICATIONS", "/SP-"],
                     close_fds=True, creationflags=0x00000008)  # DETACHED_PROCESS
