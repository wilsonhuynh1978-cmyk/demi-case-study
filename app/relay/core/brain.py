# SPDX-License-Identifier: MIT
# Real code from the Demi relay, cleaned for this repo.
"""Brain stand-ins and sentence chunking for the talk loop.

MockBrain answers with canned lines; SlowMockBrain "writes" a reply word by word at a fixed rate,
like a slow real model would. SentenceSplitter and sentences_from_deltas group streamed words
into speakable sentences as soon as each one is complete."""
from __future__ import annotations

import re
from typing import Iterator


class BrainError(RuntimeError):
    pass


class MockBrain:
    name = "mock"

    def reply(self, prompt: str, kind: str = "talk", meta: dict | None = None) -> str:
        meta = meta or {}
        if kind == "look":
            desc = (meta.get("description") or "nothing clear").strip()
            return f"Here's what I see. {desc}"
        said = (meta.get("transcript") or prompt).strip()
        if not said:
            return "Sorry, I didn't catch that."
        return f"I heard you say: {said}. I'm in test mode, so that's all for now."

    def stream(self, prompt: str, kind: str = "talk", meta: dict | None = None) -> Iterator[str]:
        for w in re.findall(r"\S+\s*", self.reply(prompt, kind, meta)):
            yield w


class SlowMockBrain(MockBrain):
    """Mock that 'writes' a 3-sentence reply at a fixed token rate, to measure what streaming buys
    when the brain is slow (BRAIN=mock-slow, MOCK_TOKENS_PER_S default 25, MOCK_FIRST_TOKEN_S 1.0)."""
    name = "mock-slow"

    def __init__(self, tps: float = 25.0, first_s: float = 1.0, sleep=None):
        import time as _t
        self.tps, self.first_s, self.sleep = tps, first_s, sleep or _t.sleep

    def reply(self, prompt, kind="talk", meta=None):
        return "".join(self.stream(prompt, kind, meta))

    def stream(self, prompt, kind="talk", meta=None):
        said = ((meta or {}).get("transcript") or "that").strip().rstrip(".?!")
        text = (f"You asked: {said}. I'm a pretend brain, typing at a steady pace like a real model would. "
                f"When I'm wired to the real Demi, she will answer properly, with her memory and tools.")
        self.sleep(self.first_s)
        for w in re.findall(r"\S+\s*", text):
            self.sleep(1.0 / self.tps)
            yield w


# sentence chunking used for streamed speech --------------------------------------------
_END = re.compile(r"[.!?]+[\"')\]]*\s+")


class SentenceSplitter:
    """Incremental version of sentences_from_deltas: feed(delta) -> sentences completed so far; flush() -> the rest."""

    def __init__(self, min_chars: int = 12):
        self.min_chars, self.buf = min_chars, ""

    def feed(self, d: str) -> list[str]:
        self.buf += d
        out, start = [], 0
        for m in _END.finditer(self.buf):
            if m.end() - start >= self.min_chars and len(self.buf[start:m.start()].strip()) + 1 >= self.min_chars:
                out.append(self.buf[start:m.end()].strip())
                start = m.end()
        self.buf = self.buf[start:]
        return out

    def flush(self) -> list[str]:
        out = [self.buf.strip()] if self.buf.strip() else []
        self.buf = ""
        return out


def sentences_from_deltas(deltas, min_chars: int = 12) -> Iterator[str]:
    """Group streamed text deltas into speakable sentences as soon as each one is complete.
    Very short sentences ("Hi.") are merged with the next one so the voice doesn't stutter."""
    sp = SentenceSplitter(min_chars)
    for d in deltas:
        yield from sp.feed(d)
    yield from sp.flush()
