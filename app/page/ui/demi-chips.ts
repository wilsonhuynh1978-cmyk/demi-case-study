// SPDX-License-Identifier: MIT
// Real code from the Demi page, cleaned for this repo.
/** Reply chips: Demi may end a question with one last line `Reply: Yes, book it · Not now`.
 *  Pure and client-safe. A line that breaks the format is left as ordinary text. */

const MAX_OPTIONS = 3;
const MAX_LEN = 40;
const REPLY_LINE = /^Reply:\s*(.+)$/;
const BAD = /[*`<>]|https?:|www\./i;

export function parseReplyChips(text: string): { body: string; chips: string[] } {
  const none = { body: text, chips: [] as string[] };
  if (typeof text !== "string") return none;
  const lines = text.split(/\r?\n/);
  let i = lines.length - 1;
  while (i >= 0 && lines[i].trim() === "") i--;
  if (i < 0) return none;
  const m = REPLY_LINE.exec(lines[i].trim());
  if (!m) return none;
  const opts = m[1].split("·").map((o) => o.trim());
  if (opts.length < 1 || opts.length > MAX_OPTIONS) return none;
  for (const o of opts) {
    if (!o || o.length > MAX_LEN || BAD.test(o)) return none;
  }
  const chips = [...new Set(opts)];
  const body = lines.slice(0, i).join("\n").trimEnd();
  if (!body) return none; // a bare Reply line: keep it as text rather than an empty bubble
  return { body, chips };
}
