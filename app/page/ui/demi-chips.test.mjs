// SPDX-License-Identifier: MIT
// Real code from the Demi page, cleaned for this repo.
import { test } from "node:test";
import assert from "node:assert/strict";
import { parseReplyChips } from "./demi-chips.ts";

const q = "Book it?";
const r = (t) => parseReplyChips(t);
const same = (got, want) => JSON.stringify(got) === JSON.stringify(want);

test("one option", () => {
  assert.ok(same(r(`${q}\nReply: Yes`), { body: q, chips: ["Yes"] }), "one option should give one chip");
});
test("two options", () => {
  assert.ok(same(r(`${q}\nReply: Yes, book it · Not now`), { body: q, chips: ["Yes, book it", "Not now"] }), "two options should give two chips");
});
test("three options", () => {
  assert.ok(same(r(`${q}\nReply: A · B · C`), { body: q, chips: ["A", "B", "C"] }), "three options should give three chips");
});
test("trailing blank lines", () => {
  assert.ok(same(r(`${q}\n\nReply: A · B\n\n  \n`), { body: q, chips: ["A", "B"] }), "blank lines after the Reply line should be ignored");
});
test("surrounding whitespace", () => {
  assert.ok(same(r(`${q}\nReply:   A  ·  B  `), { body: q, chips: ["A", "B"] }), "spaces around options should be trimmed");
});
test("duplicates are removed", () => {
  assert.ok(same(r(`${q}\nReply: A · A · B`), { body: q, chips: ["A", "B"] }), "a repeated option should show once");
});
test("four options stay as text", () => {
  const four = `${q}\nReply: A · B · C · D`;
  assert.ok(same(r(four), { body: four, chips: [] }), "four options should not become chips");
});
test("forty-one characters stay as text", () => {
  const long = `${q}\nReply: ${"x".repeat(41)}`;
  assert.ok(same(r(long), { body: long, chips: [] }), "an option over 40 characters should not become a chip");
});
test("forty characters are fine", () => {
  assert.ok(r(`${q}\nReply: ${"x".repeat(40)}`).chips.length === 1, "an option of 40 characters should become a chip");
});
test("an empty option stays as text", () => {
  const empty = `${q}\nReply: A ·  · B`;
  assert.ok(same(r(empty), { body: empty, chips: [] }), "an empty option should break the format");
});
test("the Reply line must be last", () => {
  const notLast = `${q}\nReply: A · B\nThanks!`;
  assert.ok(same(r(notLast), { body: notLast, chips: [] }), "a Reply line that is not last should stay text");
});
test("markup and links stay as text", () => {
  for (const bad of ["*A*", "`A`", "see http://x", "<b>", "a>b"]) {
    const t = `${q}\nReply: ${bad} · B`;
    assert.ok(same(r(t), { body: t, chips: [] }), "an option with markup or a link should not become a chip");
  }
});
test("no Reply line", () => {
  const plain = "Hello there.\nNothing here.";
  assert.ok(same(r(plain), { body: plain, chips: [] }), "text with no Reply line should have no chips");
});
test("the word Reply is case-sensitive", () => {
  const lower = `${q}\nreply: A`;
  assert.ok(same(r(lower), { body: lower, chips: [] }), "a lower-case reply line should stay text");
});
test("empty text", () => {
  assert.ok(same(r(""), { body: "", chips: [] }), "empty text should give no chips");
});
