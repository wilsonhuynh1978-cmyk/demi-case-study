# SPDX-License-Identifier: MIT
# Stand-in written for this repo.
"""A call you can run: the pretend phone calls a small stand-in relay on this computer.

The stub relay starts in a thread, listening on this computer only, with no login (it is a stand-in).
The pretend phone says a made-up line (silence, tone, silence), hears her first sentence, says "stop"
while she is still talking, and checks that she was cut off and that no old audio arrived afterwards.
Needs two small Python libraries: numpy and wsproto.

  python app/relay/call_demo.py [--host HOST] [--path PATH]

Last line: CALL: OK or CALL: FAIL (<why>). Exit 0, 1 (failed check) or 2 (missing libraries).
"""
import importlib
import os
import sys
import time

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

FIRST_LINE = "what should we cook tonight"
LIMIT_S = 30.0
GRACE_S = 0.3


def say(text):
    print(text, flush=True)


def missing_libraries():
    names = []
    for name in ("numpy", "wsproto"):
        try:
            importlib.import_module(name)
        except ImportError:
            names.append(name)
    return names


def fail(why, code=1):
    say(f"CALL: FAIL ({why})")
    return code


def parse_args(argv):
    opts = {"host": "127.0.0.1", "path": "/call"}
    i = 0
    while i < len(argv):
        key = argv[i]
        if key in ("--host", "--path") and i + 1 < len(argv):
            opts[key[2:]] = argv[i + 1]
            i += 2
        else:
            return None
    return opts


def run(opts):
    import numpy as np
    from core import brain
    from stub.call_client import SynthPhone, silence, tone
    from stub.relay import HostRefused, StubRelay

    full = list(brain.sentences_from_deltas(
        brain.SlowMockBrain(sleep=lambda s: None).stream(FIRST_LINE, "talk", {"transcript": FIRST_LINE})))
    try:
        relay = StubRelay([FIRST_LINE, "stop"], host=opts["host"], port=0, say=say)
    except HostRefused:
        return fail("the stub relay listens on this computer only; that host is refused")
    port = relay.start()
    phone = SynthPhone(opts["host"], port, hello={"voice": "demo"})
    started = time.monotonic()
    try:
        try:
            ack = phone.connect(path=opts["path"])
        except (ConnectionError, OSError) as e:
            return fail(f"the call could not be set up: {e}")
        say(f"phone: connected, call {ack['call']}, proto {ack['proto']}")

        say(f"you: {FIRST_LINE}")
        phone.listen()
        phone.stream(np.concatenate([silence(0.3), tone(0.8), silence(1.0)]))
        transcript = phone.wait("transcript", timeout=10)["transcript"]
        say(f"phone: the relay heard: {transcript}")
        if not transcript:
            return fail("no transcript came back")
        phone.wait("audio", timeout=10)
        old_gen = phone.wait("turn_start")["gen"]

        say("you: stop")
        mark = len(phone.events)
        phone.listen()
        phone.stream(np.concatenate([silence(0.2), tone(0.6), silence(1.0)]))
        ack_cut = phone.wait("cut_ack", timeout=10, since=mark, pred=lambda j: j.get("gen", 0) > old_gen)
        cut_at = next(t for t, j in phone.events[mark:] if j is ack_cut)
        say(f"phone: she was cut off (gen {old_gen} -> {ack_cut['gen']})")
        time.sleep(GRACE_S + 0.3)

        heard = [j for _, j in phone.events if j.get("type") == "audio"]
        late = [1 for t, g, _, _ in phone.pcm if g <= old_gen and t > cut_at + GRACE_S]
        if time.monotonic() - started > LIMIT_S:
            return fail("the call ran past its time limit")
        if len(heard) < 1:
            return fail("no sentence arrived before the cut")
        if len(heard) >= len(full):
            return fail("the stop did not land mid-answer")
        if late:
            return fail("audio of the old turn arrived after the cut")
        say(f"phone: {len(heard)} of {len(full)} sentences arrived before the cut, none after it")
        return 0
    except (TimeoutError, OSError) as e:
        return fail(f"the call broke: {e}")
    finally:
        phone.close()
        relay.stop()


def main(argv):
    names = missing_libraries()
    if names:
        say("This demo needs two small Python libraries. Install them with:  pip install numpy wsproto")
        return fail("missing Python libraries: " + ", ".join(names), 2)
    opts = parse_args(argv)
    if opts is None:
        return fail("usage: call_demo.py [--host HOST] [--path PATH]", 2)
    try:
        code = run(opts)
    except Exception as e:  # any other failure ends with one line, never a traceback
        return fail(f"unexpected error: {type(e).__name__}")
    if code == 0:
        say("CALL: OK")
    return code


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
