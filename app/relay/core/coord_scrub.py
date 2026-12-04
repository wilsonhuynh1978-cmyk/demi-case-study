# SPDX-License-Identifier: MIT
# Real code from the Demi relay, cleaned for this repo.
"""Coordinate scrubber for memory and call notes (2.14 leftovers, 2026-11-18).
Replaces map coordinates with "[location]": decimal pairs (comma or space separated, 2+ decimals), and degree formats
(12.34°N 56.78°W, 12°34'56"N). Ordinary numbers (prices, times, versions, phone numbers) are left alone."""
from __future__ import annotations
import re

# the old rule, kept as is: comma pair with 3+ decimals each
_OLD = re.compile(r"-?\d+\.\d{3,}\s*,\s*-?\d+\.\d{3,}")

_N = r"(?<![\w.$£€])(-?\d{1,3}\.\d{2,})(?!\d|\.\d)"
_PAIR = re.compile(_N + r"(\s*[,;]\s*|\s+)" + _N.replace(r"(?<![\w.$£€])", ""))


def _pair_sub(m: re.Match) -> str:
    a, b = m.group(1), m.group(3)
    la, lo = float(a), float(b)
    if abs(la) > 90 or abs(lo) > 180:
        return m.group(0)
    da, db = len(a.split(".")[1]), len(b.split(".")[1])
    # two-decimal pairs need a second hint so "12.50 15.25" (prices) and "10.30 11.45" (times) stay alone
    strong = da >= 3 or db >= 3 or a.startswith("-") or b.startswith("-") or abs(lo) >= 100
    return "[location]" if strong else m.group(0)


_MARK = "°º"
_MIN = r"['′’]"
_SEC = r"(?:\"|″|”|''|’’)"
# one degree token: 12.34°N | 12° 34' 56" N | -12.34°
_DEG = (rf"-?\d{{1,3}}(?:\.\d+)?\s*[{_MARK}]\s*(?:\d{{1,2}}(?:\.\d+)?\s*{_MIN}\s*(?:\d{{1,2}}(?:\.\d+)?\s*{_SEC}\s*)?)?")
_DEG_HEMI = re.compile(rf"(?<![\w.]){_DEG}[NSEW]\b")            # needs a hemisphere letter: "25°C" and "90° turn" stay alone
_DEG_PAIR = re.compile(rf"(?<![\w.])(-?\d{{1,3}}\.\d+\s*[{_MARK}])\s*[,;]?\s*(-?\d{{1,3}}\.\d+\s*[{_MARK}])")   # both with decimals


def scrub_coords(text: str) -> str:
    s = text or ""
    s = _DEG_HEMI.sub("[location]", s)
    s = _DEG_PAIR.sub("[location]", s)
    s = _OLD.sub("[location]", s)
    s = _PAIR.sub(_pair_sub, s)
    # "[location] [location]" or "[location], [location]" from half-matched hemisphere pairs -> one tag
    s = re.sub(r"\[location\](?:\s*[,;]?\s*\[location\])+", "[location]", s)
    return s
