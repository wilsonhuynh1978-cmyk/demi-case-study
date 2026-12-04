// SPDX-License-Identifier: MIT
// Real code from the Demi page, cleaned for this repo.
/** Shapes shared by the page's route and the Demi chat page. No session keys or phone numbers in here. */

export interface DemiMessage {
  id: string;
  role: "user" | "assistant" | "system";
  text: string;
  at: number;
  /** scheduled = a scheduled post, relay = forwarded from another agent, app = typed in this page. */
  tag?: "scheduled" | "relay" | "app";
  label?: string;
}

export interface DemiApproval {
  id: string;
  title: string;
  description: string;
  detail: string;
  severity: string;
  toolName: string | null;
  agentId: string | null;
  createdAtMs: number;
  expiresAtMs: number;
  decisions: string[];
}

export interface DemiJobStep {
  title: string;
  status: string;
  note?: string;
}

export interface DemiJob {
  id: string;
  short: string;
  goal: string;
  /** queued | waiting | succeeded | failed | cancelled */
  status: string;
  /** For waiting jobs: approval | owner | until. */
  waitKind: string | null;
  waitText: string | null;
  needsApproval: boolean;
  steps: DemiJobStep[];
  currentStep: string | null;
  createdAt: number;
  updatedAt: number;
  endedAt: number | null;
  log: { at: number; text: string }[];
}

export type DemiActivityStatus = "running" | "ok" | "failed" | "blocked" | "asked" | "approved" | "denied";

export interface DemiActivity {
  id: string;
  at: number;
  kind: "run" | "tool" | "guard";
  status: DemiActivityStatus;
  label: string;
  detail?: string;
}

export interface DemiBrowser {
  up: boolean;
  tabs: number;
  title: string | null;
  url: string | null;
}

export interface DemiState {
  at: number;
  connected: boolean;
  /** Demi is answering in the chat right now. */
  replying: boolean;
  /** Anything of Demi's is running: STOP is useful. */
  busy: boolean;
  messages: DemiMessage[];
  approvals: DemiApproval[];
  jobs: DemiJob[];
  activity: DemiActivity[];
  browser: DemiBrowser;
  errors: string[];
}

export type DemiAction =
  | { action: "send"; text: string }
  | { action: "stop" }
  | { action: "approval"; id: string; decision: string }
  | { action: "job"; jobId: string; op: "approve" | "cancel" };

export interface DemiActionResult {
  ok: boolean;
  message?: string;
  error?: string;
}
