// SPDX-License-Identifier: MIT
// Stand-in written for this repo.
// Tests for the call demo front door (app/relay/call_demo.py): the pretend phone calls the stub relay on this computer.
// The demo needs two small Python libraries; when they are missing the tests skip with a named reason.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { findPython, runPython, PYTHON_MISSING } from './python.mjs';

const here = path.dirname(fileURLToPath(import.meta.url));
const DEMO = path.join(here, '..', 'call_demo.py');
const STUB_DIR = path.join(here, '..', 'stub');

const NEED_LIBS = 'numpy and wsproto are not installed';

// Probe once: is there a Python, and does it have both libraries? The skip reason names what is missing.
function probe() {
  if (findPython() === null) return PYTHON_MISSING;
  const r = runPython('-c', ['import numpy, wsproto'], { timeoutMs: 60000 });
  if (r.error !== undefined) return `the Python probe did not run: ${r.error}`;
  return r.ok ? false : NEED_LIBS;
}
const skip = probe();
const skipNoPython = findPython() === null ? PYTHON_MISSING : false;

// The demo takes a few seconds; run it once and let several tests look at the same output.
let cached;
function demo() {
  if (cached === undefined) {
    cached = runPython(DEMO, [], { timeoutMs: 60000 });
    assert.ok(cached.error === undefined, `call_demo.py did not run: ${cached.error}`);
  }
  return cached;
}

test('the call demo ends CALL: OK', { skip }, () => {
  const r = demo();
  assert.ok(r.code === 0, 'the demo should exit 0');
  assert.ok(r.last === 'CALL: OK', 'the demo last line should be CALL: OK');
});

test('the demo says the stub relay listens on this computer only and has no login', { skip }, () => {
  const text = demo().lines.join('\n').toLowerCase();
  assert.ok(text.includes('this computer only'), 'the output should say the relay listens on this computer only');
  assert.ok(text.includes('no login'), 'the output should say the stand-in has no login');
});

test('the demo shows her sentences without a voice and a stop line', { skip }, () => {
  const lines = demo().lines;
  assert.ok(lines.some((l) => l.includes('Demi would say:')), 'at least one "Demi would say:" line');
  assert.ok(lines.some((l) => l.toLowerCase().includes('stop heard')), 'a line saying the stop was heard');
  assert.ok(lines.some((l) => l.startsWith('phone:') && l.toLowerCase().includes('cut')), 'the phone should report the cut');
});

test('the demo shows fewer sentences than her whole answer', { skip }, () => {
  const said = demo().lines.filter((l) => l.includes('Demi would say:')).length;
  assert.ok(said >= 1 && said < 3, 'the stop should land before her third sentence');
});

test('--host 0.0.0.0 is refused and the failure names this computer only', { skip }, () => {
  const r = runPython(DEMO, ['--host', '0.0.0.0']);
  assert.ok(r.error === undefined, `call_demo.py did not run: ${r.error}`);
  assert.ok(r.last.startsWith('CALL: FAIL ('), 'a refused host should end CALL: FAIL');
  assert.ok(r.last.toLowerCase().includes('this computer only'), 'the failure should name this computer only');
  assert.ok(r.code !== 0, 'a refused host should not exit 0');
});

test('--path /other is rejected by the stub relay', { skip }, () => {
  const r = runPython(DEMO, ['--path', '/other']);
  assert.ok(r.error === undefined, `call_demo.py did not run: ${r.error}`);
  assert.ok(r.last.startsWith('CALL: FAIL ('), 'a wrong path should end CALL: FAIL');
  assert.ok(r.last.toLowerCase().includes('rejected'), 'the failure should say the upgrade was rejected');
});

test('without site packages the demo names the missing libraries', { skip: skipNoPython }, () => {
  const r = runPython(DEMO, [], { pyFlags: ['-S'] });
  assert.ok(r.error === undefined, `call_demo.py did not run: ${r.error}`);
  assert.ok(r.code === 2, 'missing libraries should exit 2');
  assert.ok(r.last.startsWith('CALL: FAIL (missing Python libraries:'), 'the last line should name the missing libraries');
  assert.ok(r.last.includes('numpy') && r.last.includes('wsproto'), 'both library names should be in the last line');
  assert.ok(r.lines.some((l) => l.includes('pip install')), 'the install line should be shown');
});

test('a missing interpreter path is a clean failure through the helper', () => {
  const r = runPython(DEMO, [], { python: path.join(here, 'no-such-python-program') });
  assert.ok(r.error !== undefined, 'a program that cannot start should be reported, not thrown');
  assert.ok(r.ok === false, 'a program that cannot start is not ok');
});

test('no file under app/relay/stub names a login header', () => {
  const files = fs.readdirSync(STUB_DIR).filter((f) => f.endsWith('.py'));
  assert.ok(files.length >= 3, 'the stub folder should hold its three Python files');
  for (const f of files) {
    const text = fs.readFileSync(path.join(STUB_DIR, f), 'utf8').toLowerCase();
    assert.ok(!text.includes('authorization'), `${f} should not contain the word authorization`);
    assert.ok(!text.includes('bearer'), `${f} should not contain the word bearer`);
  }
});
