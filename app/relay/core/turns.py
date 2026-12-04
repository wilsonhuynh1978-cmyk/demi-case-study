# SPDX-License-Identifier: MIT
# Real code from the Demi relay, cleaned for this repo.
"""Turn-taking helper: does the transcript look cut off mid-phrase?"""

import re

DANGLING = {"and", "or", "but", "so", "because", "the", "a", "an", "to", "of", "for", "with", "in", "on", "at", "if", "that",
            "which", "my", "your", "is", "are", "was", "um", "uh", "like", "then", "than", "about", "from", "into", "by", "as",
            "what", "when", "where", "who", "whether", "also", "can", "could", "would", "should", "will", "i", "me", "it"}


def mid_phrase(text: str) -> bool:
    """True when the transcript so far looks cut off ("and", "the", a trailing comma): the endpoint waits a little longer."""
    t = (text or "").strip()
    if not t or t[-1] in ".?!":
        return False
    if t[-1] in ",;:-\u2026":
        return True
    w = re.findall(r"[A-Za-z']+", t.lower())
    return bool(w) and w[-1] in DANGLING
