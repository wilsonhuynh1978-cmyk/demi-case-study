// SPDX-License-Identifier: MIT
// Stand-in written for this repo.
// Tests for the talk loop front door (app/relay/talk.py), run as a child process on made-up lines.
import { test, after } from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { findPython, runPython, PYTHON_MISSING } from './python.mjs';

const here = path.dirname(fileURLToPath(import.meta.url));
const TALK = path.join(here, '..', 'talk.py');
const HAVE_PYTHON = findPython() !== null;
const skip = HAVE_PYTHON ? false : PYTHON_MISSING;

const made = [];
after(() => {
  for (const dir of made) fs.rmSync(dir, { recursive: true, force: true, maxRetries: 5, retryDelay: 200 });
});

function settingsFile(text) {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'talk-test-'));
  made.push(dir);
  const file = path.join(dir, 'settings.json');
  fs.writeFileSync(file, text);
  return file;
}

function talk(args, opts = {}) {
  const r = runPython(TALK, ['--pace', '0', ...args], opts);
  assert.ok(r.error === undefined, `talk.py did not run: ${r.error}`);
  return r;
}

const demiLines = (r) => r.lines.filter((l) => l.startsWith('demi:'));
const cutLines = (r) => r.lines.filter((l) => l.startsWith('(cut off'));

function canned(said) {
  return `You asked: ${said}. I'm a pretend brain, typing at a steady pace like a real model would. `
    + 'When I\'m wired to the real Demi, she will answer properly, with her memory and tools.';
}

test('the built-in demo checks itself and ends TALK: OK', { skip }, () => {
  const r = runPython(TALK, []);
  assert.ok(r.error === undefined, `talk.py did not run: ${r.error}`);
  assert.ok(r.code === 0, 'the demo should exit 0');
  assert.ok(r.last === 'TALK: OK', 'the demo last line should be TALK: OK');
  assert.ok(r.lines.some((l) => l.startsWith('you:')), 'the demo should show a you: line');
  assert.ok(r.lines.some((l) => l.startsWith('(cut off')), 'the demo should show one answer being cut off');
});

test('one --say gives her whole canned answer, sentence by sentence, in order', { skip }, () => {
  const r = talk(['--say', 'what is the time']);
  const said = demiLines(r).map((l) => l.slice('demi:'.length).trim());
  assert.ok(said.length >= 2, 'her answer should be two or more sentences');
  assert.ok(said.join(' ') === canned('what is the time'), 'the sentences together should be the whole canned answer in order');
  assert.ok(r.last === 'TALK: OK' && r.code === 0, 'the run should end TALK: OK');
});

test('"stop" after her first sentence gives one demi line, then the cut', { skip }, () => {
  const r = talk(['--say', 'tell me something', '--interrupt', 'stop', '--after', '1']);
  assert.ok(demiLines(r).length === 1, 'exactly one demi: line before the cut');
  assert.ok(cutLines(r).length === 1, 'one cut-off line');
  const iCut = r.lines.findIndex((l) => l.startsWith('(cut off'));
  const iDemi = r.lines.findIndex((l) => l.startsWith('demi:'));
  assert.ok(iDemi >= 0 && iCut > iDemi, 'the cut comes after her first sentence');
  assert.ok(r.last === 'TALK: OK', 'the run should still end TALK: OK');
});

test('"Demi, stop please" cuts her off', { skip }, () => {
  const r = talk(['--say', 'tell me something', '--interrupt', 'Demi, stop please', '--after', '1']);
  assert.ok(cutLines(r).length === 1, 'a name, then stop, then please should cut her');
  assert.ok(demiLines(r).length === 1, 'she should have said one sentence only');
});

test('with --names zorbel, "Demi, stop" does not cut her', { skip }, () => {
  const r = talk(['--say', 'tell me something', '--interrupt', 'Demi, stop', '--after', '1', '--names', 'zorbel']);
  assert.ok(cutLines(r).length === 0, 'the old name should no longer count as a name');
  assert.ok(demiLines(r).length >= 2, 'she should carry on with her whole answer');
  const r2 = talk(['--say', 'tell me something', '--interrupt', 'zorbel, stop', '--after', '1', '--names', 'zorbel']);
  assert.ok(cutLines(r2).length === 1, 'the new name should work in front of stop');
});

test('"can you stop" does not cut her in stop-only mode', { skip }, () => {
  const r = talk(['--say', 'tell me something', '--interrupt', 'can you stop', '--after', '1']);
  assert.ok(cutLines(r).length === 0, 'a question containing stop is not a stop');
  assert.ok(demiLines(r).length >= 2, 'she should finish her answer');
});

test('"bus stop" does not cut her in stop-only mode', { skip }, () => {
  const r = talk(['--say', 'tell me something', '--interrupt', 'bus stop', '--after', '1']);
  assert.ok(cutLines(r).length === 0, 'bus stop is not a stop');
});

test('a settings file with interrupt "voice" lets any line cut her', { skip }, () => {
  const file = settingsFile(JSON.stringify({ interrupt: 'voice' }));
  const r = talk(['--say', 'tell me something', '--interrupt', 'can you stop', '--after', '1', '--settings', file]);
  assert.ok(cutLines(r).length === 1, 'in voice mode any line should cut her');
  assert.ok(r.last === 'TALK: OK', 'the run should end TALK: OK');
});

test('a settings file of bad JSON falls back to stop-only and still ends OK', { skip }, () => {
  const file = settingsFile('{ this is not json');
  const r = talk(['--say', 'tell me something', '--interrupt', 'can you stop', '--after', '1', '--settings', file]);
  assert.ok(cutLines(r).length === 0, 'bad settings should mean stop-only, so "can you stop" does not cut');
  assert.ok(r.last === 'TALK: OK', 'the run should still end TALK: OK');
});

test('a missing settings file also means stop-only', { skip }, () => {
  const r = talk(['--say', 'tell me something', '--interrupt', 'can you stop', '--after', '1', '--settings', 'no-such-settings-file.json']);
  assert.ok(cutLines(r).length === 0, 'a missing file should mean stop-only');
  assert.ok(r.last === 'TALK: OK', 'the run should end TALK: OK');
});

test('"I want to" then "know the time." joins into one turn', { skip }, () => {
  const r = talk(['--say', 'I want to', '--say', 'know the time.']);
  const you = r.lines.filter((l) => l.startsWith('you:'));
  assert.ok(you.length === 1, 'the two lines should be one turn, so one you: line');
  assert.ok(you[0].includes('I want to know the time.'), 'the turn should hold both lines joined');
  assert.ok(demiLines(r).length >= 2, 'she should answer once');
  assert.ok(r.last === 'TALK: OK', 'the run should end TALK: OK');
});

test('made-up coordinates become [location] in the note and their digits do not', { skip }, () => {
  const r = talk(['--say', 'I am at 12.3456, -45.6789 right now']);
  const note = r.lines.find((l) => l.startsWith('note:'));
  assert.ok(note !== undefined, 'there should be a note: line');
  assert.ok(note.includes('[location]'), 'the coordinates should be replaced by [location]');
  assert.ok(!/\d\.\d{3}/.test(note), 'no coordinate digits should remain in the note');
});

test('an empty --say is TALK: FAIL (nothing to say)', { skip }, () => {
  const r = talk(['--say', '']);
  assert.ok(r.code === 1, 'nothing to say should exit 1');
  assert.ok(r.last === 'TALK: FAIL (nothing to say)', 'the last line should name the reason');
});

test('an unknown option is a usage FAIL', { skip }, () => {
  const r = talk(['--no-such-option']);
  assert.ok(r.code === 1, 'a usage error should exit 1');
  assert.ok(r.last.startsWith('TALK: FAIL (') && r.last.includes('usage'), 'the last line should be a usage FAIL');
});

test('--chat with two piped lines ends OK', { skip }, () => {
  const r = talk(['--chat'], { input: 'hello there friend\nwhat is next\n' });
  assert.ok(r.lines.filter((l) => l.startsWith('you:')).length === 2, 'two lines in should be two turns');
  assert.ok(r.last === 'TALK: OK' && r.code === 0, 'the run should end TALK: OK');
});

test('a missing interpreter is reported cleanly through the helper', () => {
  const r = runPython(TALK, [], { python: 'no-such-python-program' });
  assert.ok(r.ok === false, 'a program that cannot start is not ok');
  assert.ok(typeof r.error === 'string' && r.error.length > 0, 'the helper should name the problem in error');
  assert.ok(r.code === null, 'there should be no exit code');
});
