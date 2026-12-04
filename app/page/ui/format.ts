// SPDX-License-Identifier: MIT
// Real code from the Demi page, cleaned for this repo.

/** "in 12m", "in 3h 5m", "due" */
export function until(at: number | null | undefined, now: number): string {
  if (!at) return "—";
  const s = Math.round((at - now) / 1000);
  if (s <= 0) return "due";
  if (s < 60) return `in ${s}s`;
  const m = Math.floor(s / 60);
  if (m < 60) return `in ${m}m`;
  const h = Math.floor(m / 60);
  if (h < 24) return `in ${h}h ${m % 60}m`;
  return `in ${Math.round(h / 24)}d`;
}

// The reader's own time zone and locale.
const hmFmt = new Intl.DateTimeFormat(undefined, { hour: "2-digit", minute: "2-digit", hour12: false });

export const hm = (t: number) => hmFmt.format(t);
