// SPDX-License-Identifier: MIT
// Stand-in written for this repo. An in-memory pretend back end for the Demi page.
// Memory only: nothing is written to disk and nothing touches the network.
import type { DemiAction, DemiActionResult, DemiMessage, DemiState } from "../ui/demi-types";
import { CANNED_REPLIES, SYSTEM_ALLOWED, SYSTEM_DENIED, TAP_ANSWER, startApproval, startMessages } from "./fakeData.ts";

const MAX_CHARS = 4000;
const NOT_IN_DEMO = "not in this demo";

export interface FakeGateway {
  state(): DemiState;
  send(text: string): DemiActionResult;
  approve(id: string, decision: string): DemiActionResult;
  stop(): DemiActionResult;
  act(body: DemiAction): DemiActionResult;
}

export function createFakeGateway(opts: { replyDelayMs?: number; now?: () => number } = {}): FakeGateway {
  const delay = opts.replyDelayMs ?? 1500;
  const now = opts.now ?? (() => Date.now());
  const t0 = now();
  let messages: DemiMessage[] = startMessages(t0);
  let approvals = [startApproval(t0)];
  let replying = false;
  let timer: ReturnType<typeof setTimeout> | null = null;
  let nextId = 100;
  let nextReply = 0;
  const offered = new Set<string>(["Yes, please", "Not now"]);

  const add = (m: Omit<DemiMessage, "id" | "at">) => {
    messages.push({ ...m, id: `m${nextId++}`, at: now() });
  };

  const clearTimer = () => {
    if (timer !== null) clearTimeout(timer);
    timer = null;
  };

  const chipsOf = (text: string): string[] => {
    const last = text.trim().split("\n").pop() ?? "";
    return last.startsWith("Reply: ") ? last.slice("Reply: ".length).split(" · ") : [];
  };

  const send = (text: string): DemiActionResult => {
    const clean = typeof text === "string" ? text.trim() : "";
    if (!clean) return { ok: false, error: "Type a message first." };
    if (clean.length > MAX_CHARS) return { ok: false, error: `Messages can be up to ${MAX_CHARS} characters.` };
    add({ role: "user", text: clean, tag: "app" });
    const isTap = offered.has(clean);
    clearTimer();
    replying = true;
    timer = setTimeout(() => {
      timer = null;
      let reply = TAP_ANSWER;
      if (!isTap) {
        reply = CANNED_REPLIES[nextReply % CANNED_REPLIES.length];
        nextReply += 1;
        for (const c of chipsOf(reply)) offered.add(c);
      }
      add({ role: "assistant", text: reply });
      replying = false;
    }, delay);
    // A pending reply must not keep a test run or a server process alive.
    if (typeof timer === "object" && timer !== null && "unref" in timer) (timer as { unref(): void }).unref();
    return { ok: true };
  };

  const approve = (id: string, decision: string): DemiActionResult => {
    const a = approvals.find((x) => x.id === id);
    if (!a) return { ok: false, error: "That approval is no longer pending." };
    if (!a.decisions.includes(decision)) return { ok: false, error: "That choice is not available." };
    approvals = approvals.filter((x) => x.id !== id);
    const allowed = decision !== "deny";
    add({ role: "system", text: allowed ? SYSTEM_ALLOWED : SYSTEM_DENIED });
    return { ok: true, message: allowed ? "Allowed." : "Denied." };
  };

  const stop = (): DemiActionResult => {
    clearTimer();
    replying = false;
    return { ok: true, message: "Stopped." };
  };

  const act = (body: DemiAction): DemiActionResult => {
    if (!body || typeof body !== "object") return { ok: false, error: "Bad request." };
    switch (body.action) {
      case "send":
        return send(body.text);
      case "stop":
        return stop();
      case "approval":
        return approve(body.id, body.decision);
      default:
        return { ok: false, error: NOT_IN_DEMO };
    }
  };

  const state = (): DemiState => ({
    at: now(),
    connected: true,
    replying,
    busy: replying,
    messages: messages.map((m) => ({ ...m })),
    approvals: approvals.map((a) => ({ ...a, decisions: [...a.decisions] })),
    jobs: [],
    activity: [],
    browser: { up: false, tabs: 0, title: null, url: null },
    errors: [],
  });

  return { state, send, approve, stop, act };
}

// One per process, kept on globalThis so the page and the route share it in Next's dev server.
const KEY = "__fakeDemiGateway";
const g = globalThis as unknown as Record<string, FakeGateway | undefined>;
export const fakeGateway: FakeGateway = g[KEY] ?? (g[KEY] = createFakeGateway());
