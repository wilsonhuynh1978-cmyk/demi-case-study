# SPDX-License-Identifier: MIT
# Real code from the Demi relay, cleaned for this repo.
"""2.15a: the phrase test for the "stop only" interrupt rule. parse(text) -> (is_stop, rest).
A stop is: up to 2 leading filler words, then exactly the word `stop`. `rest` is what follows (case and punctuation kept),
minus leading "please / it / now / demi / that". "stopped", "bus stop", "don't stop", "can you stop" are not stops."""
from __future__ import annotations

import re

# The names she answers to in front of "stop". The caller can pass its own.
DEFAULT_NAMES = ("demi",)
_FILLER = {"hey", "ok", "okay", "oh", "um", "uh", "please", "no", "wait"}
_DROP_FIXED = {"please", "it", "now", "that"}
_WORD = re.compile(r"[\s,.!?;:\-…\"']*([A-Za-z]+(?:'[A-Za-z]+)?)")
_SKIP = re.compile(r"[\s,.!?;:\-…\"']*")


def parse(text, names=DEFAULT_NAMES) -> tuple[bool, str]:
    lead_words = _FILLER | {str(n).strip().lower() for n in names if str(n).strip()}
    drop_words = _DROP_FIXED | {str(n).strip().lower() for n in names if str(n).strip()}
    s = str(text or "")
    pos, lead = 0, 0
    while True:
        m = _WORD.match(s, pos)
        if m is None:
            return False, ""
        w = m.group(1).lower()
        if w == "stop":
            pos = m.end()
            break
        if w in lead_words and lead < 2:
            lead += 1
            pos = m.end()
            continue
        return False, ""
    rest = s[pos:]
    while True:
        m = _WORD.match(rest)
        if m is None or m.group(1).lower() not in drop_words:
            break
        rest = rest[m.end():]
    return True, _SKIP.sub("", rest, count=1).strip()
