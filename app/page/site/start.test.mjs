// SPDX-License-Identifier: MIT
// Stand-in written for this repo.
// Tests for the page starter (app/page/site/start.mjs): when next is not installed it says so and stops.
import { test, after } from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { spawnSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';

const here = path.dirname(fileURLToPath(import.meta.url));
const START = path.join(here, 'start.mjs');

const made = [];
after(() => {
  for (const dir of made) fs.rmSync(dir, { recursive: true, force: true, maxRetries: 5, retryDelay: 200 });
});

test('start.mjs in a folder without next ends with PAGE: FAIL (next is not installed', () => {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'start-test-'));
  made.push(dir);
  const copy = path.join(dir, 'start.mjs');
  fs.copyFileSync(START, copy);
  const r = spawnSync(process.execPath, [copy], { encoding: 'utf8', timeout: 30000 });
  assert.ok(r.error === undefined, `start.mjs did not run: ${r.error && r.error.code}`);
  const lines = `${r.stdout || ''}`.split(/\r?\n/).filter((l) => l.trim() !== '');
  const last = lines.length ? lines[lines.length - 1] : '';
  assert.ok(last.startsWith('PAGE: FAIL (next is not installed'), 'the last line did not say that next is not installed');
  assert.ok(r.status !== 0, 'start.mjs should exit with an error when next is missing');
});
