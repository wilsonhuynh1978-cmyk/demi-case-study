// SPDX-License-Identifier: MIT
// Stand-in written for this repo. Plain English labels for the words the page shows.

const WORDS: Record<string, string> = {
  "shell.day.today": "Today",
  "shell.day.yesterday": "Yesterday",
  "shell.note.collapse": "Show less",
  "shell.note.expand": "Show more",
  "shell.chip.scheduled": "Scheduled",
  "shell.chip.forwarded": "Forwarded",
  "shell.chip.app": "From this page",
  "shell.approval.allowOnce": "Allow once",
  "shell.approval.deny": "Deny",
  "shell.approval.other": "{name} asks to",
  "shell.approval.demi": "Demi asks to",
  "shell.approval.expires": "expires {when}",
  "shell.thinking.label": "Demi is typing",
  "shell.toast.httpError": "The page answered with an error ({code}).",
  "shell.toast.failed": "That did not work.",
  "shell.toast.unreachable": "Could not reach the pretend back end.",
  "shell.status.reconnecting": "Reconnecting",
  "shell.status.offline": "Offline",
  "shell.status.typing": "Typing",
  "shell.status.working": "Working",
  "shell.status.online": "Online",
  "shell.name": "Demi",
  "shell.stop": "Stop",
  "shell.stop.hint": "Stop what Demi is doing",
  "shell.errors.prefix": "Problems:",
  "shell.chips.group": "Tap replies",
  "shell.chips.reply": "Reply: {choice}",
  "shell.jump": "Jump to the latest message",
  "shell.composer.placeholder": "Write to Demi",
  "shell.composer.send": "Send",
  "shell.composer.hint": "Enter sends, Shift+Enter adds a line",
};

const EMPTY: Record<string, string> = {
  chat: "No messages yet. Say hello to Demi.",
};

const AGENTS: Record<string, string> = {
  main: "Demi",
};

/** Looks up a label; `{name}` style slots are filled from `vars`. An unknown key shows itself. */
export function label(key: string, vars: Record<string, string | number> = {}): string {
  const text = WORDS[key] ?? key;
  return text.replace(/\{(\w+)\}/g, (_m, k: string) => String(vars[k] ?? ""));
}

export function emptyState(kind: string): string {
  return EMPTY[kind] ?? "Nothing here yet.";
}

/** A helper agent's plain name; an unknown id reads as "A helper". */
export function agentName(id: string): string {
  return AGENTS[id] ?? "A helper";
}
