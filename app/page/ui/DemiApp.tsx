// SPDX-License-Identifier: MIT
// Real code from the Demi page, cleaned for this repo.
"use client";

import { useCallback, useEffect, useMemo, useRef, useState, type KeyboardEvent } from "react";
import { ArrowDown, Check, Clock, Send, ShieldAlert, Square, X } from "lucide-react";
import type { DemiAction, DemiActionResult, DemiApproval, DemiMessage, DemiState } from "./demi-types";
import { hm, until } from "./format";
import { useNow } from "./useNow";
import RichText from "./RichText";
import { parseReplyChips } from "./demi-chips";
import { agentName, emptyState, label } from "./words";
import { useKeyboardViewport } from "./useKeyboardViewport";
import { DemiFace } from "./DemiFace";
import s from "./demi.module.css";

type Act = (body: DemiAction) => Promise<boolean>;
type Pending = { id: string; text: string; at: number };
type Toast = { kind: "ok" | "err"; text: string } | null;

const MAX_CHARS = 4000;
const PENDING_TTL_MS = 120_000;
// The reader's own time zone and locale (no fixed region).
const dayKeyFmt = new Intl.DateTimeFormat("en-CA", { year: "numeric", month: "2-digit", day: "2-digit" });
const dayLabelFmt = new Intl.DateTimeFormat(undefined, { weekday: "short", day: "numeric", month: "short" });

function dayLabel(at: number, now: number): string {
  const k = dayKeyFmt.format(at);
  if (k === dayKeyFmt.format(now)) return label("shell.day.today");
  if (k === dayKeyFmt.format(now - 86_400_000)) return label("shell.day.yesterday");
  return dayLabelFmt.format(at);
}

const norm = (s: string) => s.replace(/\s+/g, " ").trim().slice(0, 80);

/** Optimistic bubbles that haven't shown up in the transcript yet (and aren't older than 2 minutes). */
function stillPending(list: Pending[], messages: DemiMessage[]): Pending[] {
  if (!list.length) return list;
  const t = Date.now();
  const next = list.filter(
    (p) =>
      t - p.at <= PENDING_TTL_MS &&
      !messages.some((m) => m.role === "user" && m.at >= p.at - PENDING_TTL_MS && norm(m.text) === norm(p.text))
  );
  return next.length === list.length ? list : next;
}

export function SystemNote({ text }: { text: string }) {
  const [open, setOpen] = useState(false);
  return (
    <div className={s.note}>
      <button
        type="button"
        onClick={() => setOpen((o) => !o)}
        data-private
        className={`${s.noteBtn} ${open ? "whitespace-pre-wrap" : "line-clamp-2"}`}
        title={open ? label("shell.note.collapse") : label("shell.note.expand")}
      >
        {text}
      </button>
    </div>
  );
}

export function Bubble({ m, pending }: { m: DemiMessage; pending?: boolean }) {
  const mine = m.role === "user" && m.tag !== "relay";
  const chip =
    m.tag === "scheduled"
      ? label("shell.chip.scheduled")
      : m.tag === "relay"
        ? m.label || label("shell.chip.forwarded")
        : m.tag === "app"
          ? label("shell.chip.app")
          : null;
  return (
    <div className={`${s.row} ${mine ? s.rowMine : ""}`}>
      <div className={`${s.bubble} cc-pop ${mine ? s.bubbleMine : ""} ${pending ? s.bubbleWait : ""}`}>
        {chip && (
          <div className={s.tag}>
            {m.tag === "scheduled" ? "⏰ " : m.tag === "relay" ? "↪ " : ""}
            {chip}
          </div>
        )}
        <div className="whitespace-pre-wrap break-words" data-private>
          <RichText text={m.text} />
        </div>
        <div className={s.meta}>
          {m.at ? hm(m.at) : ""}
          {pending ? <Clock className="h-3 w-3" /> : mine ? <Check className="h-3 w-3" /> : null}
        </div>
      </div>
    </div>
  );
}

const DECISION_LABEL: Record<string, string> = { "allow-once": label("shell.approval.allowOnce"), deny: label("shell.approval.deny") };

export function ApprovalCard({ a, act, now }: { a: DemiApproval; act: Act; now: number }) {
  const [busy, setBusy] = useState<string | null>(null);
  const high = /high|critical|danger/i.test(a.severity);
  return (
    <div className={s.row}>
      <div className={`${s.approval} cc-pop ${high ? s.approvalHigh : ""}`}>
        <div className={s.approvalHead}>
          <ShieldAlert className="h-3.5 w-3.5" />{" "}
          {a.agentId && a.agentId !== "main" ? label("shell.approval.other", { name: agentName(a.agentId) }) : label("shell.approval.demi")}
          <small>{label("shell.approval.expires", { when: until(a.expiresAtMs, now) })}</small>
        </div>
        <div data-private>
          <div className="mt-1.5 text-sm font-bold">{a.title}</div>
          {a.description && <div className="mt-0.5 whitespace-pre-wrap break-words text-[13px]">{a.description}</div>}
          {a.detail && <pre className={s.pre}>{a.detail}</pre>}
        </div>
        <div className={s.btnRow}>
          {a.decisions.map((d) => (
            <button
              key={d}
              type="button"
              disabled={busy !== null}
              onClick={async () => {
                setBusy(d);
                await act({ action: "approval", id: a.id, decision: d });
                setBusy(null);
              }}
              className={`${s.btn} ${d === "deny" ? s.btnDeny : ""}`}
            >
              {d === "deny" ? <X className="h-4 w-4" /> : <Check className="h-4 w-4" />}
              {busy === d ? "…" : DECISION_LABEL[d] ?? d}
            </button>
          ))}
        </div>
      </div>
    </div>
  );
}

/** Demi thinks: her face shows while she writes a reply. */
export function ThinkingRow() {
  return (
    <div className={s.thinking} role="status" aria-label={label("shell.thinking.label")}>
      <DemiFace size={56} className={s.thinkingMascot} />
    </div>
  );
}

export default function DemiApp({ initial }: { initial: DemiState }) {
  const [state, setState] = useState<DemiState>(initial);
  const [pending, setPending] = useState<Pending[]>([]);
  const [draft, setDraft] = useState("");
  const [sending, setSending] = useState(false);
  const [toast, setToast] = useState<Toast>(null);
  const [stale, setStale] = useState(false);
  const [atBottom, setAtBottom] = useState(true);
  const now = useNow(initial.at, 5000);

  const inFlight = useRef(false);
  const sendingRef = useRef(false);
  const scroller = useRef<HTMLDivElement>(null);
  const input = useRef<HTMLTextAreaElement>(null);
  const kb = useKeyboardViewport();
  const toastTimer = useRef<number | undefined>(undefined);

  const showToast = useCallback((t: NonNullable<Toast>) => {
    setToast(t);
    window.clearTimeout(toastTimer.current);
    toastTimer.current = window.setTimeout(() => setToast(null), t.kind === "err" ? 6000 : 3500);
  }, []);

  const refresh = useCallback(async () => {
    if (inFlight.current) return;
    inFlight.current = true;
    try {
      const r = await fetch("/api/fake-demi", { cache: "no-store" });
      if (!r.ok) throw new Error(String(r.status));
      const next = (await r.json()) as DemiState;
      setState(next);
      setPending((list) => stillPending(list, next.messages));
      setStale(false);
    } catch {
      setStale(true);
    } finally {
      inFlight.current = false;
    }
  }, []);

  const act: Act = useCallback(
    async (body: DemiAction) => {
      try {
        const r = await fetch("/api/fake-demi", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify(body),
        });
        const res = (await r.json().catch(() => ({ ok: false, error: label("shell.toast.httpError", { code: r.status }) }))) as DemiActionResult;
        if (!res.ok) showToast({ kind: "err", text: res.error || label("shell.toast.failed") });
        else if (body.action !== "send" && res.message) showToast({ kind: "ok", text: res.message });
        void refresh();
        return res.ok;
      } catch {
        showToast({ kind: "err", text: label("shell.toast.unreachable") });
        return false;
      }
    },
    [refresh, showToast]
  );

  // Poll faster while Demi is working or a sent message hasn't shown up yet; pause in background tabs.
  const fast = state.busy || sending || pending.length > 0;
  useEffect(() => {
    const t = window.setInterval(() => {
      if (!document.hidden) void refresh();
    }, fast ? 2000 : 5000);
    const onVis = () => {
      if (!document.hidden) void refresh();
    };
    document.addEventListener("visibilitychange", onVis);
    return () => {
      window.clearInterval(t);
      document.removeEventListener("visibilitychange", onVis);
    };
  }, [fast, refresh]);

  /** Shared send path for the composer and the reply chips. Returns false if nothing was sent or it failed. */
  const sendText = async (text: string): Promise<boolean> => {
    if (!text || sendingRef.current || text.length > MAX_CHARS) return false;
    sendingRef.current = true;
    // Runs from click handlers only, never during render (the purity rule can't see that through the chips map).
    // eslint-disable-next-line react-hooks/purity
    const stamp = Date.now();
    const p: Pending = { id: `p${stamp}`, text, at: stamp };
    setPending((x) => [...x, p]);
    setSending(true);
    setAtBottom(true);
    try {
      const ok = await act({ action: "send", text });
      if (!ok) setPending((x) => x.filter((y) => y.id !== p.id));
      return ok;
    } finally {
      sendingRef.current = false;
      setSending(false);
    }
  };

  const send = async () => {
    const text = draft.trim();
    if (!text || sending || sendingRef.current || text.length > MAX_CHARS) return;
    setDraft("");
    const ok = await sendText(text);
    if (!ok) setDraft((d) => d || text);
    input.current?.focus();
  };

  const onKey = (e: KeyboardEvent<HTMLTextAreaElement>) => {
    if (e.key !== "Enter" || e.shiftKey || e.nativeEvent.isComposing) return;
    // Phones: Enter is a newline; use the send button.
    if (window.matchMedia("(pointer: coarse)").matches) return;
    e.preventDefault();
    void send();
  };

  // Auto-grow the composer.
  useEffect(() => {
    const el = input.current;
    if (!el) return;
    el.style.height = "auto";
    el.style.height = `${Math.min(el.scrollHeight, 160)}px`;
  }, [draft]);

  const rows = useMemo(() => {
    const all: { m: DemiMessage; pending?: boolean }[] = [
      ...state.messages.map((m) => ({ m })),
      ...pending.map((p) => ({ m: { id: p.id, role: "user" as const, text: p.text, at: p.at, tag: "app" as const }, pending: true })),
    ];
    all.sort((a, b) => a.m.at - b.m.at);
    return all;
  }, [state.messages, pending]);

  // Stick to the bottom when new content arrives, unless the owner scrolled up to read.
  const lastKey = `${rows.at(-1)?.m.id ?? ""}|${state.approvals.length}|${state.replying}`;
  useEffect(() => {
    const el = scroller.current;
    if (el && atBottom) el.scrollTop = el.scrollHeight;
  }, [lastKey, atBottom, kb.open, kb.style?.height]);

  const onScroll = () => {
    const el = scroller.current;
    if (el) setAtBottom(el.scrollHeight - el.scrollTop - el.clientHeight < 80);
  };

  // Reply chips: only under the latest row overall, when it is Demi's settled message.
  const lastRow = rows.at(-1);
  const lastParsed =
    lastRow && lastRow.m.role === "assistant" && lastRow.m.tag !== "relay" && !lastRow.pending && !state.replying
      ? parseReplyChips(lastRow.m.text)
      : null;
  const chipsFor = lastParsed && lastParsed.chips.length ? lastRow!.m.id : null;

  const status = stale
    ? label("shell.status.reconnecting")
    : !state.connected
      ? label("shell.status.offline")
      : state.replying
        ? label("shell.status.typing")
        : state.busy
          ? label("shell.status.working")
          : label("shell.status.online");

  let lastDay = "";

  return (
    <div data-demi-root className={`${s.root} h-[calc(100dvh-3rem)] md:h-dvh`} style={kb.style}>
      {/* ── Chat column ── */}
      <section className={s.chat}>
        <header className={s.header}>
          <DemiFace size={52} className={s.avatar} />
          <div className="min-w-0 flex-1">
            <div className={s.name}>{label("shell.name")}</div>
            <div className={`${s.status} ${!state.connected || stale ? s.statusBad : ""}`}>{status}</div>
          </div>
          {state.busy && (
            <button
              type="button"
              onClick={() => void act({ action: "stop" })}
              className={s.stop}
              title={label("shell.stop.hint")}
            >
              <Square className="h-3 w-3 fill-current" /> {label("shell.stop")}
            </button>
          )}
        </header>

        {state.errors.length > 0 && (
          <div className={s.errors}>
            {label("shell.errors.prefix")} {state.errors.join(" · ")}
          </div>
        )}

        {/* Thread */}
        <div className={s.pane}>
          <div ref={scroller} onScroll={onScroll} className={s.thread}>
            {rows.length === 0 && (
              <div className={s.empty}>
                <DemiFace size={96} className={s.emptyMascot} />
                {emptyState("chat")}
              </div>
            )}
            {rows.map(({ m, pending: p }) => {
              const day = m.at ? dayLabel(m.at, now) : "";
              const sep = day && day !== lastDay;
              lastDay = day || lastDay;
              // Only the bubble that carries chips hides its Reply line; older ones keep it as text.
              const shown = chipsFor === m.id && lastParsed ? { ...m, text: lastParsed.body } : m;
              return (
                <div key={m.id} className="space-y-1.5">
                  {sep && (
                    <div className={s.day}>
                      <span className={s.dayPill}>{day}</span>
                    </div>
                  )}
                  {m.role === "system" ? <SystemNote text={m.text} /> : <Bubble m={shown} pending={p} />}
                  {chipsFor === m.id && lastParsed && (
                    <div className={s.chips} role="group" aria-label={label("shell.chips.group")}>
                      {lastParsed.chips.map((c) => (
                        <button
                          key={c}
                          type="button"
                          disabled={sending}
                          aria-label={label("shell.chips.reply", { choice: c })}
                          className={s.chip}
                          onClick={() => void sendText(c)}
                        >
                          {c}
                        </button>
                      ))}
                    </div>
                  )}
                </div>
              );
            })}
            {state.approvals.map((a) => (
              <ApprovalCard key={a.id} a={a} act={act} now={now} />
            ))}
            {state.replying && <ThinkingRow />}
          </div>

          {!atBottom && (
            <button type="button" onClick={() => setAtBottom(true)} className={s.jump} title={label("shell.jump")} aria-label={label("shell.jump")}>
              <ArrowDown className="h-4 w-4" />
            </button>
          )}

          <form
            className={s.composer}
            onSubmit={(e) => {
              e.preventDefault();
              void send();
            }}
          >
            <div className={s.composerRow}>
              <textarea
                ref={input}
                value={draft}
                onChange={(e) => setDraft(e.target.value)}
                onKeyDown={onKey}
                rows={1}
                placeholder={label("shell.composer.placeholder")}
                aria-label={label("shell.composer.placeholder")}
                className={s.input}
              />
              <button
                type="submit"
                disabled={!draft.trim() || sending || draft.length > MAX_CHARS}
                className={s.send}
                aria-label={label("shell.composer.send")}
              >
                <Send className="h-[18px] w-[18px]" />
              </button>
            </div>
            <div className={s.hint}>
              <span>{label("shell.composer.hint")}</span>
              {draft.length > MAX_CHARS - 500 && (
                <span className={draft.length > MAX_CHARS ? s.over : ""}>
                  {draft.length}/{MAX_CHARS}
                </span>
              )}
            </div>
          </form>
        </div>

        {toast && (
          <div role="status" className={`${s.toast} ${toast.kind === "err" ? s.toastErr : ""}`}>
            {toast.text}
          </div>
        )}
      </section>
    </div>
  );
}
