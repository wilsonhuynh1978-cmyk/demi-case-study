// SPDX-License-Identifier: MIT
// Stand-in written for this repo. A clock that ticks every `everyMs`.
"use client";

import { useEffect, useState } from "react";

/** Milliseconds "now", starting from `start` (so the first paint matches the server) and refreshed on a timer. */
export function useNow(start: number, everyMs = 1000): number {
  const [now, setNow] = useState(start);
  useEffect(() => {
    const t = window.setInterval(() => setNow(Date.now()), everyMs);
    return () => window.clearInterval(t);
  }, [everyMs]);
  return now;
}
