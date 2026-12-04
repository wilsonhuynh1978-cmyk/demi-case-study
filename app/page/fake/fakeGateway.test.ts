// SPDX-License-Identifier: MIT
// Stand-in written for this repo. Tests of the fake gateway (fakeGateway.ts) and its route.
import { test } from "node:test";
import assert from "node:assert";
import { createFakeGateway } from "./fakeGateway.ts";
import { GET, POST } from "../site/app/api/fake-demi/route.ts";

const wait = (ms: number) => new Promise((r) => setTimeout(r, ms));
const fast = () => createFakeGateway({ replyDelayMs: 15 });

function lastReplyLine(text: string): string {
  const lines = text.split("\n").filter((l) => l.trim() !== "");
  return lines[lines.length - 1] ?? "";
}

test("a sent message appears with the app tag", () => {
  const g = fast();
  const r = g.send("hello there");
  assert.ok(r.ok === true, "send should be ok");
  const mine = g.state().messages.filter((m) => m.role === "user" && m.text === "hello there");
  assert.ok(mine.length === 1, "the sent message should appear once");
  assert.ok(mine[0].tag === "app", "the sent message should carry the app tag");
});

test("typing shows right after send", () => {
  const g = fast();
  g.send("hi");
  const s = g.state();
  assert.ok(s.replying === true, "replying should be true right after send");
  assert.ok(s.busy === true, "busy should be true right after send");
});

test("the start state has one pending approval and is connected", () => {
  const s = fast().state();
  assert.ok(s.connected === true, "should be connected");
  assert.ok(s.approvals.length === 1, "exactly one approval at the start");
  assert.ok(s.approvals[0].decisions.join(",") === "allow-once,deny", "decisions are allow-once and deny");
  assert.ok(s.messages.length >= 2, "a few starting messages");
  assert.ok(s.jobs.length === 0 && s.activity.length === 0 && s.errors.length === 0, "jobs, activity and errors start empty");
  assert.ok(s.browser.up === false, "browser starts down");
  assert.ok(s.replying === false && s.busy === false, "not typing at the start");
});

test("the reply arrives with a final Reply line of two or three choices", async () => {
  const g = fast();
  g.send("what is on today?");
  await wait(120);
  const s = g.state();
  assert.ok(s.replying === false && s.busy === false, "typing should end after the reply");
  const replies = s.messages.filter((m) => m.role === "assistant" && m.at >= 0);
  const last = replies[replies.length - 1];
  const line = lastReplyLine(last.text);
  assert.ok(line.startsWith("Reply: "), "the last line should be a Reply line");
  const n = line.slice("Reply: ".length).split(" · ").length;
  assert.ok(n === 2 || n === 3, "the Reply line should offer two or three choices");
});

test("a tap reply gets a short canned answer", async () => {
  const g = fast();
  g.send("start");
  await wait(120);
  const msgs = g.state().messages;
  const last = msgs[msgs.length - 1];
  const choice = lastReplyLine(last.text).slice("Reply: ".length).split(" · ")[0];
  const before = g.state().messages.length;
  g.send(choice);
  await wait(120);
  const after = g.state().messages;
  assert.ok(after.length === before + 2, "the tap and one answer should be added");
  const answer = after[after.length - 1];
  assert.ok(answer.role === "assistant", "the answer should be from the assistant");
  assert.ok(!lastReplyLine(answer.text).startsWith("Reply: "), "the answer to a tap has no Reply line");
});

test("the approval can be allowed", () => {
  const g = fast();
  const a = g.state().approvals[0];
  const r = g.approve(a.id, "allow-once");
  assert.ok(r.ok === true, "approve should be ok");
  const s = g.state();
  assert.ok(s.approvals.length === 0, "the card should be removed");
  const sys = s.messages.filter((m) => m.role === "system");
  assert.ok(sys.length >= 1 && /allowed/i.test(sys[sys.length - 1].text), "a system line should say allowed");
});

test("in a fresh gateway the approval can be denied", () => {
  const g = fast();
  const a = g.state().approvals[0];
  const r = g.approve(a.id, "deny");
  assert.ok(r.ok === true, "deny should be ok");
  const s = g.state();
  assert.ok(s.approvals.length === 0, "the card should be removed");
  const sys = s.messages.filter((m) => m.role === "system");
  assert.ok(/denied/i.test(sys[sys.length - 1].text), "a system line should say denied");
});

test("an unknown approval id or decision is refused", () => {
  const g = fast();
  const a = g.state().approvals[0];
  assert.ok(g.approve("no-such-id", "deny").ok === false, "unknown id refused");
  assert.ok(g.approve(a.id, "maybe").ok === false, "unknown decision refused");
  assert.ok(g.state().approvals.length === 1, "the card stays after a refusal");
});

test("empty and oversized text are refused", () => {
  const g = fast();
  const before = g.state().messages.length;
  assert.ok(g.send("").ok === false, "empty refused");
  assert.ok(g.send("   ").ok === false, "blank refused");
  assert.ok(g.send("x".repeat(4001)).ok === false, "over 4000 refused");
  assert.ok(g.send("x".repeat(4000)).ok === true, "exactly 4000 allowed");
  assert.ok(g.state().messages.length === before + 1, "only the allowed message was added");
});

test("stop clears typing and no reply comes", async () => {
  const g = fast();
  g.send("tell me something");
  const count = g.state().messages.length;
  const r = g.stop();
  assert.ok(r.ok === true, "stop should be ok");
  assert.ok(g.state().replying === false && g.state().busy === false, "typing ends at once");
  await wait(100);
  assert.ok(g.state().messages.length === count, "no reply should arrive after stop");
});

test("state returns a copy", () => {
  const g = fast();
  const s = g.state();
  s.messages.length = 0;
  s.approvals.length = 0;
  s.connected = false;
  const t = g.state();
  assert.ok(t.messages.length >= 2 && t.approvals.length === 1 && t.connected === true, "changing a copy changes nothing");
});

test("act handles send, stop, approval and refuses job", () => {
  const g = fast();
  assert.ok(g.act({ action: "send", text: "hey" }).ok === true, "act send");
  assert.ok(g.act({ action: "stop" }).ok === true, "act stop");
  const id = g.state().approvals[0].id;
  assert.ok(g.act({ action: "approval", id, decision: "deny" }).ok === true, "act approval");
  const j = g.act({ action: "job", jobId: "x", op: "approve" });
  assert.ok(j.ok === false && j.error === "not in this demo", "act job is not in this demo");
});

test("GET returns the state shape", async () => {
  const res = await GET();
  assert.ok(res.status === 200, "GET should be 200");
  const body = await res.json();
  assert.ok(Array.isArray(body.messages) && Array.isArray(body.approvals), "messages and approvals are lists");
  assert.ok(Array.isArray(body.jobs) && Array.isArray(body.activity) && Array.isArray(body.errors), "other lists present");
  assert.ok(typeof body.connected === "boolean" && typeof body.replying === "boolean" && typeof body.busy === "boolean", "flags present");
  assert.ok(typeof body.browser === "object" && body.browser.up === false, "browser is down");
});

test("POST send is ok and POST job is a 400 with the not-in-this-demo error", async () => {
  const post = (b: unknown) =>
    POST(new Request("http://example.invalid/api/fake-demi", { method: "POST", body: JSON.stringify(b) }));
  const ok = await post({ action: "send", text: "from the route" });
  assert.ok(ok.status === 200, "POST send should be 200");
  assert.ok((await ok.json()).ok === true, "POST send body ok");
  await post({ action: "stop" });
  const job = await post({ action: "job", jobId: "j", op: "cancel" });
  assert.ok(job.status === 400, "POST job should be 400");
  const jb = await job.json();
  assert.ok(jb.ok === false && jb.error === "not in this demo", "POST job error text");
  const bad = await POST(new Request("http://example.invalid/api/fake-demi", { method: "POST", body: "not json" }));
  assert.ok(bad.status === 400, "a bad body is a 400");
});
