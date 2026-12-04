// SPDX-License-Identifier: MIT
// Stand-in written for this repo. Made-up starting data and canned replies for the fake gateway.
import type { DemiApproval, DemiMessage } from "../ui/demi-types";

/** Starting messages, all made up. `t` is "now" in milliseconds. */
export function startMessages(t: number): DemiMessage[] {
  return [
    { id: "m1", role: "user", text: "What is on today?", at: t - 300_000, tag: "app" },
    {
      id: "m2",
      role: "assistant",
      text: "Two things: a check-in at 10 and the **weekly review**. Want a short summary of each?\nReply: Yes, please · Not now",
      at: t - 280_000,
    },
    { id: "m3", role: "assistant", text: "Morning summary is ready.", at: t - 200_000, tag: "scheduled" },
  ];
}

/** The one pending approval at the start. */
export function startApproval(t: number): DemiApproval {
  return {
    id: "ap1",
    title: "Run a command",
    description: "A helper wants to run a script.",
    detail: "echo hello",
    severity: "normal",
    toolName: "exec",
    agentId: null,
    createdAtMs: t,
    expiresAtMs: t + 600_000,
    decisions: ["allow-once", "deny"],
  };
}

/** Canned replies to a typed message. Each ends with a Reply line of two or three choices. */
export const CANNED_REPLIES: string[] = [
  "Happy to help with that. I can start now, or wait until you are ready.\nReply: Start now · Wait · Tell me more",
  "Got it. I made a short plan with three steps. Shall I go ahead?\nReply: Yes, go ahead · Not now",
  "That sounds good to me. Do you want a reminder later?\nReply: Remind me · No thanks",
];

/** Short answer to a tap on a Reply choice. No Reply line, so the chat settles. */
export const TAP_ANSWER = "Okay, done. Tell me if you want anything else.";

export const SYSTEM_ALLOWED = "Approval allowed.";
export const SYSTEM_DENIED = "Approval denied.";
