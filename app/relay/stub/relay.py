# SPDX-License-Identifier: MIT
# Stand-in written for this repo.
"""A small stand-in relay for the pretend phone. It speaks a subset of the call wire format (v1).

It listens on this computer only (127.0.0.1; any other host is refused, the port is picked by the
system) and has NO login of any kind: it is a stand-in, not how the real relay is protected.
There is no listening and no voice: the "ears" return the next scripted line, and the sentences she
would say are printed. The real turn-taking pieces come from core/: the speech detector, the
mid-phrase wait, the stop-only rule, the stub model and the sentence splitter.

  python app/relay/stub/relay.py [--say TEXT]...      runs until you press Ctrl-C
"""
import os
import socket
import struct
import sys
import threading
import time

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))

import json  # noqa: E402

import numpy as np  # noqa: E402
from wsproto import ConnectionType, WSConnection  # noqa: E402
from wsproto.events import (AcceptConnection, BytesMessage, CloseConnection, Ping, RejectConnection,  # noqa: E402
                            Request, TextMessage)

from core import brain, callcfg, stopword, turns  # noqa: E402
from core.vad import EnergyVad, VAD_ROW  # noqa: E402

HOST = "127.0.0.1"
ROUTE = "/call"
PROTO = 1
RATE = 22050                 # the rate she "speaks" at
ENDPOINT_MS = 500            # silence that ends an utterance
MID_PHRASE_EXTRA_MS = 600    # a cut-off looking line waits this much longer
AHEAD_S = 0.4                # audio is sent no more than this far ahead of playing
SECONDS_PER_CHAR = 0.1       # how long her stand-in sound lasts per character
ROW_MS = VAD_ROW * 1000 / 16000


class HostRefused(ValueError):
    pass


def sentence_sound(text: str) -> bytes:
    """A quiet stand-in sound (a soft hum) as long as the sentence would take to say."""
    n = int(RATE * max(0.8, len(text) * SECONDS_PER_CHAR))
    t = np.arange(n) / RATE
    return (np.sin(2 * np.pi * 110.0 * t) * 0.02 * 32767).astype("<i2").tobytes()


class StubRelay:
    def __init__(self, script, host: str = HOST, port: int = 0, settings=None, names=("demi",), tps: float = 25.0,
                 first_s: float = 0.5, say=print):
        if host != HOST:
            raise HostRefused("the stub relay listens on this computer only (127.0.0.1): host refused")
        self.script, self.host, self.port0 = list(script), host, int(port)
        self.settings, self.names, self.tps, self.first_s, self.say = settings, tuple(names), tps, first_s, say
        self.port = None
        self.server = None
        self.thread = None
        self.closing = False

    # -- lifecycle
    def start(self) -> int:
        self.server = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
        self.server.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
        self.server.bind((self.host, self.port0))
        self.server.listen(4)
        self.port = self.server.getsockname()[1]
        self.say(f"relay: stub relay listening on this computer only (host {self.host}), port {self.port}. "
                 "It has no login because it is a stand-in, not how the real relay is protected.")
        self.thread = threading.Thread(target=self._accept_loop, daemon=True)
        self.thread.start()
        return self.port

    def stop(self):
        self.closing = True
        try:
            self.server.close()
        except OSError:
            pass

    def _accept_loop(self):
        while not self.closing:
            try:
                conn, _ = self.server.accept()
            except OSError:
                return
            _Call(self, conn).start()

    def interrupt_mode(self) -> str:
        cfg = callcfg.load(self.settings) if self.settings else dict(callcfg.DEFAULTS)
        return cfg["interrupt"]


class _Call:
    """One call: one socket, one reader thread, and at most one answer thread at a time."""

    def __init__(self, relay: StubRelay, conn):
        self.relay, self.conn = relay, conn
        self.ws = WSConnection(ConnectionType.SERVER)
        self.send_lock = threading.Lock()      # the socket writer is shared by the reader and the answer
        self.gen = 0
        self.turn = None                       # (thread, cancel event)
        self.play_until = 0.0
        self.script, self.script_pos = list(relay.script), 0
        self.open = False
        self._reset_ears()

    def start(self):
        threading.Thread(target=self._read_loop, daemon=True).start()

    # -- sending
    def _send_event(self, ev):
        with self.send_lock:
            try:
                self.conn.sendall(self.ws.send(ev))
            except OSError:
                pass

    def _send_json(self, obj: dict):
        self._send_event(TextMessage(data=json.dumps(obj)))

    # -- reading
    def _read_loop(self):
        text = []
        try:
            while True:
                data = self.conn.recv(65536)
                if not data:
                    break
                self.ws.receive_data(data)
                for ev in self.ws.events():
                    if isinstance(ev, Request):
                        if ev.target != ROUTE:
                            self._send_event(RejectConnection(status_code=404, has_body=False))
                            return
                        self._send_event(AcceptConnection())
                        self.open = True
                    elif isinstance(ev, TextMessage):
                        text.append(ev.data)
                        if ev.message_finished:
                            self._on_text("".join(text))
                            text = []
                    elif isinstance(ev, BytesMessage):
                        if ev.message_finished and ev.data[:1] == b"\x01" and len(ev.data) > 5:
                            self._on_audio(ev.data[5:])
                    elif isinstance(ev, Ping):
                        self._send_event(ev.response())
                    elif isinstance(ev, CloseConnection):
                        self._send_event(ev.response())
                        return
        except OSError:
            pass
        finally:
            self._cancel_turn()
            try:
                self.conn.close()
            except OSError:
                pass

    # -- what the phone says
    def _on_text(self, raw: str):
        try:
            msg = json.loads(raw)
        except ValueError:
            return
        kind = msg.get("type") if isinstance(msg, dict) else None
        if kind == "hello":
            self._send_json({"type": "hello_ack", "call": "demo-call-1", "resumed": False, "proto": PROTO, "rate": RATE,
                             "gen": self.gen, "endpoint_ms": ENDPOINT_MS, "vad": False, "open_mic": False,
                             "barge": False})
        elif kind == "listen":
            self._reset_ears()
        elif kind == "cut":
            self._cut("cut")
        elif kind == "bye":
            self._cancel_turn()
            self._send_event(CloseConnection(code=1000))
            try:
                self.conn.shutdown(socket.SHUT_RDWR)
            except OSError:
                pass
        # anything else is ignored

    # -- the stand-in ears: loud means speech, then silence ends the utterance
    def _reset_ears(self):
        self.vad, self.speech_rows, self.quiet_rows = EnergyVad(), 0, 0

    def _on_audio(self, pcm: bytes):
        pcm = pcm[: len(pcm) // 2 * 2]
        x = np.frombuffer(pcm, "<i2").astype(np.float32) / 32768.0
        for loud in self.vad.feed(x):
            if loud:
                self.speech_rows, self.quiet_rows = self.speech_rows + 1, 0
            elif self.speech_rows:
                self.quiet_rows += 1
            else:
                continue
            if self.speech_rows >= 3 and self._silence_ms() >= self._needed_ms():
                self._endpoint()
                return

    def _silence_ms(self) -> float:
        return self.quiet_rows * ROW_MS

    def _next_line(self):
        return self.script[self.script_pos] if self.script_pos < len(self.script) else None

    def _needed_ms(self) -> int:
        line = self._next_line()
        return ENDPOINT_MS + (MID_PHRASE_EXTRA_MS if line and turns.mid_phrase(line) else 0)

    def _endpoint(self):
        ep_ms = int(self._silence_ms())
        self._reset_ears()
        line = self._next_line()
        if line is None:
            return
        self.script_pos += 1
        self._send_json({"type": "endpoint", "ep_ms": ep_ms})
        self._send_json({"type": "transcript", "transcript": line})
        if self._speaking():
            is_stop = stopword.parse(line, self.relay.names)[0]
            if is_stop or self.relay.interrupt_mode() == "voice":
                self.relay.say("relay: stop heard, cutting her off" if is_stop else "relay: voice mode, cutting her off")
                self._cut("stop")
            return                              # other words are ignored while she speaks in stop-only mode
        self._start_turn(line)

    # -- her answer
    def _speaking(self) -> bool:
        return (self.turn is not None and self.turn[0].is_alive()) or time.monotonic() < self.play_until

    def _cancel_turn(self):
        if self.turn is not None:
            self.turn[1].set()

    def _cut(self, why: str):
        with self.send_lock:                    # no sentence of the old gen can be sent after this
            self.gen += 1
            self.play_until = 0.0
        self._cancel_turn()
        self._send_json({"type": "cut_ack", "gen": self.gen})

    def _start_turn(self, line: str):
        with self.send_lock:
            self.gen += 1
            gen = self.gen
        cancel = threading.Event()
        thread = threading.Thread(target=self._answer, args=(line, gen, cancel), daemon=True)
        self.turn = (thread, cancel)
        self._send_json({"type": "turn_start", "gen": gen})
        thread.start()

    def _answer(self, line: str, gen: int, cancel: threading.Event):
        mdl = brain.SlowMockBrain(tps=self.relay.tps, first_s=self.relay.first_s, sleep=cancel.wait)
        said = []
        for seq, sentence in enumerate(brain.sentences_from_deltas(mdl.stream(line, "talk", {"transcript": line}))):
            if cancel.is_set():
                return
            pcm = sentence_sound(sentence)
            # stay no more than AHEAD_S ahead of what has been played
            while time.monotonic() < self.play_until - AHEAD_S:
                if cancel.wait(0.02):
                    return
            with self.send_lock:                # the gen check and the send are one step
                if cancel.is_set() or self.gen != gen:
                    return
                self.relay.say(f"relay: Demi would say: {sentence}")
                try:
                    self.conn.sendall(self.ws.send(TextMessage(data=json.dumps(
                        {"type": "audio", "seq": seq, "text": sentence, "pcm_bytes": len(pcm), "rate": RATE}))))
                    self.conn.sendall(self.ws.send(BytesMessage(data=b"\x01" + struct.pack(">HH", gen, seq) + pcm)))
                except OSError:
                    return
                self.play_until = max(self.play_until, time.monotonic()) + len(pcm) / 2 / RATE
            said.append(sentence)
        if not cancel.is_set() and self.gen == gen:
            self._send_json({"type": "done", "reply_text": " ".join(said), "expects_reply": False})


def main(argv=None):
    import argparse
    p = argparse.ArgumentParser(prog="relay.py", allow_abbrev=False)
    p.add_argument("--say", action="append", default=[])
    p.add_argument("--host", default=HOST)
    args = p.parse_args(argv)
    try:
        r = StubRelay(args.say or ["what should we cook tonight"], host=args.host)
    except HostRefused as e:
        print(e)
        return 2
    r.start()
    try:
        while True:
            time.sleep(1)
    except KeyboardInterrupt:
        r.stop()
    return 0


if __name__ == "__main__":
    sys.exit(main())
