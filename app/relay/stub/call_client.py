# SPDX-License-Identifier: MIT
# Real code from the Demi relay, cleaned for this repo.
"""A pretend phone: a Python client for the call route (/call), used by the call demo and the relay's own tests.
It speaks the same wire protocol as the app: 20 ms PCM frames in real time, with optional added delay
(in-order, uniform min..max), frame loss, abrupt socket drop + resume. It records timestamps so a latency table can be made."""
from __future__ import annotations

import json
import random
import socket
import struct
import threading
import time

import numpy as np
from wsproto import ConnectionType, WSConnection
from wsproto.events import (AcceptConnection, BytesMessage, CloseConnection, Ping, Pong, RejectConnection, Request, TextMessage)

FRAME = 320                    # samples per 20 ms at 16 kHz


class SynthPhone:
    def __init__(self, host: str, port: int, hello: dict | None = None, jitter=(0.0, 0.0), loss: float = 0.0,
                 seed: int = 1, timeout: float = 5.0):
        self.host, self.port, self.timeout = host, port, timeout
        self.hello = dict(hello or {})
        self.jitter, self.loss, self.rnd = jitter, loss, random.Random(seed)
        self.events: list[tuple[float, dict]] = []          # (monotonic, json)
        self.pcm: list[tuple[float, int, int, int]] = []    # (monotonic, gen, seq, nbytes)
        self.cv = threading.Condition()
        self.sock = None
        self.ws = None
        self.wl = threading.Lock()
        self.alive = False
        self.call_id = None
        self.up_seq = 0
        self.sent_frames = self.dropped = 0
        self.last_deliver = 0.0
        self.pending: list = []                              # (deliver_at, bytes) in order
        self.sender_thread = None
        self.gen_seen = 0
        self.pcm_total = 0
        self.read_error = None

    # -- connection
    def connect(self, resume: str | None = None, path: str = "/call") -> dict:
        t0 = time.monotonic()
        s = socket.create_connection((self.host, self.port), timeout=self.timeout)
        s.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
        ws = WSConnection(ConnectionType.CLIENT)
        s.sendall(ws.send(Request(host=f"{self.host}:{self.port}", target=path)))
        s.settimeout(self.timeout)
        ok = False
        while not ok:
            d = s.recv(65536)
            if not d:
                raise ConnectionError("closed during upgrade")
            ws.receive_data(d)
            for ev in ws.events():
                if isinstance(ev, AcceptConnection):
                    ok = True
                elif isinstance(ev, RejectConnection):
                    raise ConnectionError(f"upgrade rejected {ev.status_code}")
        self.sock, self.ws, self.alive = s, ws, True
        s.settimeout(None)
        threading.Thread(target=self._read, args=(s, ws), daemon=True).start()
        h = {"type": "hello", **self.hello}
        if resume:
            h["resume"] = resume
        self.send_json(h)
        ack = self.wait("hello_ack", timeout=self.timeout, since=len(self.events) - 0)
        self.call_id = ack["call"]
        ack["connect_ms"] = int((time.monotonic() - t0) * 1000)
        return ack

    def _read(self, s, ws):
        tb, bb = [], bytearray()
        try:
            while True:
                d = s.recv(65536)
                if not d:
                    break
                ws.receive_data(d)
                for ev in ws.events():
                    now = time.monotonic()
                    if isinstance(ev, TextMessage):
                        tb.append(ev.data)
                        if ev.message_finished:
                            j = json.loads("".join(tb)); tb = []
                            with self.cv:
                                self.events.append((now, j)); self.cv.notify_all()
                    elif isinstance(ev, BytesMessage):
                        bb += ev.data
                        if ev.message_finished:
                            b = bytes(bb); bb = bytearray()
                            if b and b[0] == 1 and len(b) >= 5:
                                gen, seq = struct.unpack(">HH", b[1:5])
                                with self.cv:
                                    self.pcm.append((now, gen, seq, len(b) - 5)); self.pcm_total += len(b) - 5
                                    self.cv.notify_all()
                    elif isinstance(ev, Ping):
                        with self.wl:
                            s.sendall(ws.send(ev.response()))
                    elif isinstance(ev, CloseConnection):
                        with self.wl:
                            try:
                                s.sendall(ws.send(ev.response()))
                            except OSError:
                                pass
                        raise EOFError
        except (EOFError, OSError) as e:
            self.read_error = type(e).__name__
        except Exception as e:  # noqa: BLE001
            self.read_error = f"{type(e).__name__}: {e}"
        finally:
            if self.sock is s:
                self.alive = False
            with self.cv:
                self.cv.notify_all()

    def send_json(self, obj: dict):
        with self.wl:
            self.sock.sendall(self.ws.send(TextMessage(data=json.dumps(obj))))

    def send_bin(self, b: bytes):
        with self.wl:
            self.sock.sendall(self.ws.send(BytesMessage(data=b)))

    def drop(self):
        """A network switch: the TCP connection just vanishes (no close frame)."""
        s, self.sock, self.alive = self.sock, None, False
        try:
            s.shutdown(socket.SHUT_RDWR)
        except OSError:
            pass
        s.close()

    def close(self):
        try:
            if self.alive:
                self.send_json({"type": "bye"})
                time.sleep(0.05)
        except OSError:
            pass
        if self.sock is not None:
            self.drop()

    # -- waiting
    def wait(self, typ: str, timeout: float = 10.0, since: int = 0, pred=None):
        end = time.monotonic() + timeout
        with self.cv:
            while True:
                for i in range(since, len(self.events)):
                    t, j = self.events[i]
                    if j.get("type") == typ and (pred is None or pred(j)):
                        return j
                left = end - time.monotonic()
                if left <= 0:
                    raise TimeoutError(f"no {typ} within {timeout}s")
                self.cv.wait(left)

    def wait_t(self, typ: str, timeout: float = 10.0, since: int = 0):
        j = self.wait(typ, timeout, since)
        for t, e in self.events[since:]:
            if e is j:
                return t, j

    # -- audio up
    def listen(self, **kw):
        self.up_seq = 0
        self.send_json({"type": "listen", **kw})

    def _frame_bytes(self, pcm16: bytes) -> bytes:
        b = struct.pack(">BI", 1, self.up_seq) + pcm16
        self.up_seq += 1
        return b

    def stream(self, pcm: np.ndarray, realtime: bool = True, start_seq_continue: bool = False) -> float:
        """Send int16 mono 16 kHz audio as 20 ms frames. Returns monotonic time of the LAST frame's scheduled send."""
        pcm = np.asarray(pcm, "<i2")
        t0 = time.monotonic()
        last = t0
        for k in range(0, len(pcm), FRAME):
            fr = pcm[k:k + FRAME]
            if len(fr) < FRAME:
                fr = np.concatenate([fr, np.zeros(FRAME - len(fr), "<i2")])
            at = t0 + (k // FRAME) * 0.02
            if realtime:
                d = at - time.monotonic()
                if d > 0:
                    time.sleep(d)
            b = self._frame_bytes(fr.tobytes())
            if self.loss and self.rnd.random() < self.loss:
                self.dropped += 1
                continue
            j = self.rnd.uniform(*self.jitter) if self.jitter[1] else 0.0
            self.sent_frames += 1
            if j and realtime:
                self._delayed(b, time.monotonic() + j)
            else:
                self.send_bin(b)
            last = time.monotonic()
        self.flush_delayed()
        return last

    def _delayed(self, b: bytes, at: float):
        """In-order delay line (TCP never reorders): each frame is delivered at max(previous delivery, at)."""
        at = max(at, self.last_deliver)
        self.last_deliver = at
        self.pending.append((at, b))
        if self.sender_thread is None or not self.sender_thread.is_alive():
            self.sender_thread = threading.Thread(target=self._drain, daemon=True)
            self.sender_thread.start()

    def _drain(self):
        while True:
            if not self.pending:
                time.sleep(0.002)
                if not self.pending:
                    return
                continue
            at, b = self.pending[0]
            d = at - time.monotonic()
            if d > 0:
                time.sleep(d)
            self.pending.pop(0)
            try:
                self.send_bin(b)
            except OSError:
                self.pending.clear()
                return

    def flush_delayed(self, timeout: float = 2.0):
        end = time.monotonic() + timeout
        while self.pending and time.monotonic() < end:
            time.sleep(0.005)

    def send_frame(self, fid: str, jpeg: bytes):
        self.send_bin(bytes([2, len(fid)]) + fid.encode() + jpeg)


def silence(seconds: float) -> np.ndarray:
    return np.zeros(int(16000 * seconds), "<i2")


def tone(seconds: float, hz: float = 220.0, amp: float = 0.3) -> np.ndarray:
    t = np.arange(int(16000 * seconds)) / 16000
    return (np.sin(2 * np.pi * hz * t) * amp * 32767).astype("<i2")
