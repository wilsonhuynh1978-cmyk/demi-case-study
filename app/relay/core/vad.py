# SPDX-License-Identifier: MIT
# Real code from the Demi relay, cleaned for this repo.
"""A simple loudness-based speech detector (no model): loud means speech."""

import numpy as np

VAD_ROW = 512                # 512 new samples (32 ms) per row


class EnergyVad:
    """Test / no-model fallback: loud = speech."""

    def __init__(self, thr: float = 0.02):
        self.thr, self.rem = thr, np.zeros(0, np.float32)

    def feed(self, x: np.ndarray) -> list[float]:
        self.rem = np.concatenate([self.rem, x.astype(np.float32)])
        n = len(self.rem) // VAD_ROW
        out = []
        for i in range(n):
            seg = self.rem[i * VAD_ROW:(i + 1) * VAD_ROW]
            out.append(1.0 if float(np.sqrt(np.mean(seg * seg))) > self.thr else 0.0)
        self.rem = self.rem[n * VAD_ROW:]
        return out
