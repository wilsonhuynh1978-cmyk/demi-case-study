# SPDX-License-Identifier: MIT
# Stand-in written for this repo.
"""Talk to a pretend Demi in text, using the relay's real core pieces.

Your lines go in, a stub model "writes" an answer, and the answer comes out one sentence at a time.
You can interrupt her: only the word "stop" cuts her off (the relay's stop-only rule), or any line
does if the settings file says "voice". Standard library only. No arguments runs a demo that checks itself.

  python app/relay/talk.py [--say TEXT]... [--interrupt TEXT --after N] [--settings FILE]
                           [--names a,b] [--pace WORDS_PER_S] [--chat]
"""
import argparse
import os
import sys
import time

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

from core import brain, callcfg, coord_scrub, stopword, turns  # noqa: E402

DEFAULT_PACE = 25.0   # words per second for the stub model


class Usage(Exception):
    pass


class Parser(argparse.ArgumentParser):
    def error(self, message):
        raise Usage(message)


def make_parser():
    p = Parser(prog="talk.py", add_help=False, allow_abbrev=False)
    p.add_argument("--say", action="append", default=[])
    p.add_argument("--interrupt", default=None)
    p.add_argument("--after", type=int, default=1)
    p.add_argument("--settings", default=None)
    p.add_argument("--names", default=None)
    p.add_argument("--pace", type=float, default=DEFAULT_PACE)
    p.add_argument("--chat", action="store_true")
    return p


def make_brain(pace):
    """The stub model. Its sleep is injected: pace 0 means no sleeping at all."""
    if pace <= 0:
        return brain.SlowMockBrain(tps=1.0, first_s=0.0, sleep=lambda s: None)
    return brain.SlowMockBrain(tps=pace, first_s=0.3, sleep=time.sleep)


def join_turns(lines):
    """Lines that stop mid-phrase wait for the next line, and they join into one turn."""
    out, held = [], ""
    for line in lines:
        text = (held + " " + line).strip() if held else line.strip()
        if not text:
            continue
        if turns.mid_phrase(text):
            held = text
        else:
            out.append(text)
            held = ""
    if held:
        out.append(held)
    return out


def answer(text, mdl, mode, names, interrupt=None, after=1, emit=print):
    """She answers one turn. Returns {"sentences": [...], "cut": bool}."""
    said = []
    cut = False
    deltas = mdl.stream(text, "talk", {"transcript": text})
    for sentence in brain.sentences_from_deltas(deltas):
        said.append(sentence)
        emit("demi: " + sentence)
        if interrupt is not None and len(said) == after:
            emit("you: " + interrupt)
            is_stop = stopword.parse(interrupt, names)[0]
            if mode == "voice" or is_stop:
                cut = True
                emit("(cut off after %d sentence%s)" % (len(said), "" if len(said) == 1 else "s"))
                break
            emit("(not a stop: she keeps talking)")
    return {"sentences": said, "cut": cut}


def run(lines, mdl, mode, names, interrupt=None, after=1, emit=print):
    """Runs every turn. The interrupt, if any, lands on the last turn. Returns the answers."""
    turn_texts = join_turns(lines)
    results = []
    for i, text in enumerate(turn_texts):
        emit("you: " + text)
        last = i == len(turn_texts) - 1
        results.append(answer(text, mdl, mode, names, interrupt if last else None, after, emit))
    return turn_texts, results


def note_line(lines):
    """One note of what you said, scrubbed the way the relay scrubs call notes."""
    return "note: " + coord_scrub.scrub_coords(" / ".join(l.strip() for l in lines if l.strip()))


def demo(mdl, names):
    """Made-up lines that check themselves. Returns a reason when a check fails, otherwise None."""
    mode = "stop-only"
    _, r = run(["what is the weather like today"], mdl, mode, names)
    if len(r[0]["sentences"]) < 2 or r[0]["cut"]:
        return "the first answer was not two or more whole sentences"
    _, r = run(["tell me something else"], mdl, mode, names, interrupt="stop", after=1)
    if not r[0]["cut"] or len(r[0]["sentences"]) != 1:
        return "stop did not cut her answer after its first sentence"
    _, r = run(["one more thing"], mdl, mode, names, interrupt="can you stop", after=1)
    if r[0]["cut"] or len(r[0]["sentences"]) < 2:
        return "a question with the word stop in it cut her off"
    print(note_line(["what is the weather like today", "tell me something else", "one more thing"]))
    return None


def main(argv):
    try:
        sys.stdout.reconfigure(encoding="utf-8")
    except Exception:  # noqa: BLE001
        pass
    try:
        args = make_parser().parse_args(argv)
    except Usage as e:
        print("TALK: FAIL (usage: %s)" % e)
        return 1
    names = tuple(n.strip() for n in args.names.split(",") if n.strip()) if args.names is not None else stopword.DEFAULT_NAMES
    mdl = make_brain(args.pace)
    if not argv:
        why = demo(make_brain(0), names)
        if why:
            print("TALK: FAIL (%s)" % why)
            return 1
        print("TALK: OK")
        return 0
    lines = list(args.say)
    if args.chat:
        lines += [l.rstrip("\r\n") for l in sys.stdin]
    lines = [l for l in lines if l.strip()]
    if not lines:
        print("TALK: FAIL (nothing to say)")
        return 1
    # an empty path is never a file, so callcfg gives its defaults (stop-only), not the old rule
    mode = callcfg.load(args.settings or "")["interrupt"]
    run(lines, mdl, mode, names, args.interrupt, max(1, args.after))
    print(note_line(lines))
    print("TALK: OK")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
