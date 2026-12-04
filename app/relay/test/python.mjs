// SPDX-License-Identifier: MIT
// Stand-in written for this repo.
// Finds a Python 3.10+ and runs a script with it. A child that cannot start is reported, never thrown.
import { spawnSync } from 'node:child_process';

export const PYTHON_MISSING = 'Python 3.10 or later not found';

// Each candidate is { cmd, pre } where pre are leading arguments (for "py -3").
function candidates() {
  const list = [];
  const fromEnv = (process.env.PYTHON || '').trim();
  if (fromEnv) list.push({ cmd: fromEnv, pre: [] });
  list.push({ cmd: 'python3', pre: [] });
  list.push({ cmd: 'python', pre: [] });
  list.push({ cmd: 'py', pre: ['-3'] });
  return list;
}

// True when the candidate answers --version with Python 3.10 or later
// (the Windows store stub answers with something else, so it does not count).
function works(c) {
  const r = spawnSync(c.cmd, [...c.pre, '--version'], { encoding: 'utf8', timeout: 15000 });
  if (r.error || r.status !== 0) return false;
  const m = /Python (\d+)\.(\d+)/.exec(`${r.stdout || ''}${r.stderr || ''}`);
  return Boolean(m) && (Number(m[1]) > 3 || (Number(m[1]) === 3 && Number(m[2]) >= 10));
}

let cached;
// Returns { cmd, pre } or null. Looked up once per process.
export function findPython() {
  if (cached === undefined) cached = candidates().find(works) || null;
  return cached;
}

// Runs `python -B [pyFlags] script [args]`.
// opts: input (stdin text), env (extra variables), timeoutMs (default 60000),
//       python (a program to use instead of the one found), pyFlags (for example ['-S']).
// Returns { ok, code, lines, last, error }:
//   ok    = the child started, finished in time and exited 0
//   error = undefined when the child started and finished; otherwise a short text
//   lines = standard output split into lines, last = the last non-empty line
export function runPython(script, args = [], opts = {}) {
  const found = opts.python ? { cmd: opts.python, pre: [] } : findPython();
  if (!found) return { ok: false, code: null, lines: [], last: '', error: PYTHON_MISSING };
  const r = spawnSync(found.cmd, [...found.pre, '-B', ...(opts.pyFlags || []), script, ...args], {
    encoding: 'utf8',
    input: opts.input,
    timeout: opts.timeoutMs || 60000,
    env: { ...process.env, PYTHONDONTWRITEBYTECODE: '1', PYTHONIOENCODING: 'utf-8', ...(opts.env || {}) },
  });
  const lines = String(r.stdout || '').split(/\r?\n/);
  while (lines.length && lines[lines.length - 1] === '') lines.pop();
  const last = lines.length ? lines[lines.length - 1] : '';
  if (r.error) {
    const why = r.error.code === 'ETIMEDOUT' ? 'the script ran past its time limit' : 'the program could not be started';
    return { ok: false, code: null, lines, last, error: why };
  }
  return { ok: r.status === 0, code: r.status, lines, last, error: undefined };
}
