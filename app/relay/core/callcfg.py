# SPDX-License-Identifier: MIT
# Real code from the Demi relay, cleaned for this repo.
"""2.15a: a call settings file (JSON), read with an mtime cache. load() never raises.
path None (tests, any Relay not built by main()) -> LEGACY (today's behaviour). Path set but file missing/bad -> DEFAULTS per key."""
from __future__ import annotations

import json
import os
import threading

LEGACY = {"greeting": "off", "interrupt": "voice"}
DEFAULTS = {"greeting": "daily", "interrupt": "stop-only"}
ALLOWED = {"greeting": ("daily", "always", "new", "off"), "interrupt": ("stop-only", "voice")}

_lock = threading.Lock()
_cache: dict = {}     # path -> (mtime_ns, size, dict)


def load(path) -> dict:
    if path is None:
        return dict(LEGACY)
    p = str(path)
    try:
        st = os.stat(p)
        key = (st.st_mtime_ns, st.st_size)
    except Exception:  # noqa: BLE001
        return dict(DEFAULTS)
    with _lock:
        hit = _cache.get(p)
        if hit is not None and hit[0] == key:
            return dict(hit[1])
    raw = None
    try:
        with open(p, "r", encoding="utf-8-sig") as f:
            raw = json.load(f)
    except Exception:  # noqa: BLE001
        raw = None
    out = dict(DEFAULTS)
    if isinstance(raw, dict):
        for k, ok in ALLOWED.items():
            v = raw.get(k)
            if isinstance(v, str) and v.strip().lower() in ok:
                out[k] = v.strip().lower()
    with _lock:
        _cache[p] = (key, out)
        if len(_cache) > 16:
            _cache.pop(next(iter(_cache)))
    return dict(out)


# ----------------------------------------------------------------------------- 2.15b: watch / codes blocks
# Additive. Each reader returns defaults when the file, the block or a key is missing or bad, clamps numbers, never raises,
# and is re-read when the file changes (own mtime cache). Nothing here runs at import time.
WATCH_DEFAULTS = {"every_s": 2.0, "max_s": 300, "max_frames": 150, "daily_frames": 600}
CODES_DEFAULTS = {"speak": "on"}
_raw_cache: dict = {}     # path -> ((mtime_ns, size), parsed top-level dict)


def _raw(path) -> dict:
    """The whole settings file as a dict, or {} (None path, missing, bad JSON, not an object)."""
    if path is None:
        return {}
    p = str(path)
    try:
        st = os.stat(p)
        key = (st.st_mtime_ns, st.st_size)
    except Exception:  # noqa: BLE001
        return {}
    with _lock:
        hit = _raw_cache.get(p)
        if hit is not None and hit[0] == key:
            return hit[1]
    data: dict = {}
    try:
        with open(p, "r", encoding="utf-8-sig") as f:
            v = json.load(f)
        if isinstance(v, dict):
            data = v
    except Exception:  # noqa: BLE001
        data = {}
    with _lock:
        _raw_cache[p] = (key, data)
        if len(_raw_cache) > 16:
            _raw_cache.pop(next(iter(_raw_cache)))
    return data


def _block(path, name: str) -> dict:
    b = _raw(path).get(name)
    return b if isinstance(b, dict) else {}


def _num(v, lo, hi, default, as_int: bool):
    if isinstance(v, bool) or not isinstance(v, (int, float)):
        return default
    try:
        f = float(v)
    except Exception:  # noqa: BLE001
        return default
    if f != f or f in (float("inf"), float("-inf")):
        return default
    f = min(float(hi), max(float(lo), f))
    return int(round(f)) if as_int else f


def watch(path) -> dict:
    """The `watch` block: every_s 1.5..5, max_s 30..300, max_frames 10..150, daily_frames 0..3000. Never raises."""
    try:
        b = _block(path, "watch")
        return {"every_s": _num(b.get("every_s"), 1.5, 5.0, WATCH_DEFAULTS["every_s"], False),
                "max_s": _num(b.get("max_s"), 30, 300, WATCH_DEFAULTS["max_s"], True),
                "max_frames": _num(b.get("max_frames"), 10, 150, WATCH_DEFAULTS["max_frames"], True),
                "daily_frames": _num(b.get("daily_frames"), 0, 3000, WATCH_DEFAULTS["daily_frames"], True)}
    except Exception:  # noqa: BLE001
        return dict(WATCH_DEFAULTS)


def codes(path) -> dict:
    """The `codes` block: speak on|off (on = she says one short line about a new QR code or barcode). Never raises."""
    out = dict(CODES_DEFAULTS)
    try:
        s = _block(path, "codes").get("speak")
        if isinstance(s, str) and s.strip().lower() in ("on", "off"):
            out["speak"] = s.strip().lower()
    except Exception:  # noqa: BLE001
        return dict(CODES_DEFAULTS)
    return out


def commands(path) -> str:
    """2.15f: top-level `commands` on|off (on = "copy that" / "send it to me" / "stop watching" cut in while she talks). Never raises."""
    try:
        v = _raw(path).get("commands")
        if isinstance(v, str) and v.strip().lower() in ("on", "off"):
            return v.strip().lower()
    except Exception:  # noqa: BLE001
        pass
    return "on"
