// SPDX-License-Identifier: MIT
// Real code from the Demi page, cleaned for this repo.
import { Fragment, type ReactNode } from "react";

/**
 * Tiny, safe renderer for chat text: **bold** / *bold*, `code`, links and
 * "# heading" lines. Builds React elements only — no HTML strings, no dangerouslySetInnerHTML.
 */
const TOKEN = /(\*\*[^*\n]+\*\*|\*[^*\s][^*\n]*\*|`[^`\n]+`|https?:\/\/[^\s<>()]+[^\s<>().,;:!?'"])/g;

function inline(line: string, keyBase: string): ReactNode[] {
  const out: ReactNode[] = [];
  let last = 0;
  let i = 0;
  for (const m of line.matchAll(TOKEN)) {
    const tok = m[0];
    const at = m.index ?? 0;
    if (at > last) out.push(line.slice(last, at));
    const key = `${keyBase}-${i++}`;
    if (tok.startsWith("http")) {
      out.push(
        <a key={key} href={tok} target="_blank" rel="noopener noreferrer" className="break-all font-semibold text-cc-text underline decoration-cc-demi-rim decoration-2 underline-offset-2">
          {tok}
        </a>
      );
    } else if (tok.startsWith("`")) {
      out.push(
        <code key={key} className="rounded-md border border-cc-line/30 bg-cc-bg2 px-1 py-px font-mono text-[0.85em]">
          {tok.slice(1, -1)}
        </code>
      );
    } else {
      const inner = tok.startsWith("**") ? tok.slice(2, -2) : tok.slice(1, -1);
      out.push(
        <strong key={key} className="font-semibold">
          {inner}
        </strong>
      );
    }
    last = at + tok.length;
  }
  if (last < line.length) out.push(line.slice(last));
  return out;
}

export default function RichText({ text }: { text: string }) {
  const lines = text.split("\n");
  return (
    <>
      {lines.map((line, n) => {
        const heading = /^#{1,4}\s+(.*)$/.exec(line);
        return (
          <Fragment key={n}>
            {heading ? <strong className="font-semibold">{inline(heading[1], `h${n}`)}</strong> : inline(line, `l${n}`)}
            {n < lines.length - 1 ? "\n" : null}
          </Fragment>
        );
      })}
    </>
  );
}
