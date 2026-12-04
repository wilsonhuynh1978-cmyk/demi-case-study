// Tests for the claim checker front door (bin/claims.mjs), run as a child process on invented fixture data.
import { test, after } from 'node:test';
import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const here = path.dirname(fileURLToPath(import.meta.url));
const BIN = path.join(here, '..', 'bin', 'claims.mjs');

const START = '<!-- claims:start -->';
const END = '<!-- claims:end -->';
const SECRET_TEXT = 'Zorblax quietly widgets the gizmos';

const made = [];
after(() => {
  for (const dir of made) fs.rmSync(dir, { recursive: true, force: true, maxRetries: 5, retryDelay: 200 });
});

function makeDir() {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'claims-test-'));
  made.push(dir);
  return dir;
}

// Local date as YYYY-MM-DD, offset by whole days from today.
function dayOffset(days) {
  const d = new Date();
  d.setDate(d.getDate() + days);
  const pad = (n) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
}

function goodData() {
  const ok = (id) => ({
    text: `${SECRET_TEXT} ${id}`,
    source: 'https://www.example.com/help/' + id,
    checked: dayOffset(-3),
  });
  return {
    v: 1,
    rows: [
      { id: 'what', label: 'What it is' },
      { id: 'price', label: 'Price' },
    ],
    products: [
      {
        id: 'alpha', name: 'Alpha', maker: 'ExampleCo', homeBuilt: false,
        officialSites: ['example.com'],
        cells: { what: ok('what'), price: ok('price') },
      },
      {
        id: 'home', name: 'Homer', maker: 'home-built', homeBuilt: true, officialSites: [],
        cells: { what: { text: 'Lives in a chat app' }, price: { text: 'Costs time' } },
      },
    ],
  };
}

function run(args, cwd) {
  const env = { ...process.env };
  delete env.NODE_TEST_CONTEXT;
  const r = spawnSync(process.execPath, [BIN, ...args], { cwd, env, encoding: 'utf8' });
  assert.ok(r.error === undefined, 'the claims script could not be started');
  const out = r.stdout || '';
  const lines = out.split('\n').filter((l) => l.length > 0);
  return { code: r.status, out, err: r.stderr || '', last: lines[lines.length - 1] || '' };
}

function writeData(dir, data, name = 'data.json') {
  const file = path.join(dir, name);
  fs.writeFileSync(file, JSON.stringify(data, null, 2));
  return file;
}

function writeReadme(dir, tableText, name = 'README.md') {
  const file = path.join(dir, name);
  fs.writeFileSync(file, `# Title\n\nSome text.\n\n${START}\n${tableText}\n${END}\n\nMore text.\n`);
  return file;
}

// Builds a folder with data and a README whose table is the checker's own table output.
function setup(mutate) {
  const dir = makeDir();
  const data = goodData();
  if (mutate) mutate(data);
  const dataFile = writeData(dir, data);
  const t = run(['table', '--data', dataFile], dir);
  assert.ok(t.code === 0, 'table did not exit 0 on fixture data');
  const readmeFile = writeReadme(dir, t.out.replace(/\n+$/, ''));
  return { dir, data, dataFile, readmeFile };
}

function check(s) {
  return run(['check', '--data', s.dataFile, '--readme', s.readmeFile], s.dir);
}

// Data is changed AFTER the README table was built from good data, or the other way round.
function failsWith(r, reason) {
  assert.ok(r.code === 1, 'expected exit code 1');
  assert.ok(r.last.startsWith('CLAIMS: FAIL ('), 'last line is not a CLAIMS: FAIL line');
  assert.ok(r.last.includes(reason), `last line does not mention: ${reason}`);
}

function failsOnData(mutate, reason) {
  const dir = makeDir();
  const data = goodData();
  mutate(data);
  const dataFile = writeData(dir, data);
  const t = run(['table', '--data', dataFile], dir);
  // Table may fail itself on broken data; the README then holds the good table, which is fine.
  const good = goodData();
  const goodFile = writeData(dir, good, 'good.json');
  const gt = run(['table', '--data', goodFile], dir);
  const readmeFile = writeReadme(dir, gt.out.replace(/\n+$/, ''));
  void t;
  return failsWith(run(['check', '--data', dataFile, '--readme', readmeFile], dir), reason);
}

test('good data and a matching README is CLAIMS: OK, exit 0', () => {
  const r = check(setup());
  assert.ok(r.code === 0, 'expected exit code 0');
  assert.ok(r.last === 'CLAIMS: OK', 'last line is not CLAIMS: OK');
});

test('defaults work from any current folder (files in the folder above bin)', () => {
  const root = makeDir();
  fs.mkdirSync(path.join(root, 'bin'));
  fs.mkdirSync(path.join(root, 'data'));
  fs.mkdirSync(path.join(root, 'lib'), { recursive: true });
  fs.copyFileSync(BIN, path.join(root, 'bin', 'claims.mjs'));
  const libSrc = path.join(here, '..', 'lib');
  if (fs.existsSync(libSrc)) fs.cpSync(libSrc, path.join(root, 'lib'), { recursive: true });
  writeData(path.join(root, 'data'), goodData(), 'comparison.json');
  const copy = path.join(root, 'bin', 'claims.mjs');
  const elsewhere = makeDir();
  const env = { ...process.env };
  delete env.NODE_TEST_CONTEXT;
  const t = spawnSync(process.execPath, [copy, 'table'], { cwd: elsewhere, env, encoding: 'utf8' });
  assert.ok(t.error === undefined, 'the claims copy could not be started');
  assert.ok(t.status === 0, 'table with default data path did not exit 0');
  writeReadme(root, (t.stdout || '').replace(/\n+$/, ''));
  const c = spawnSync(process.execPath, [copy, 'check'], { cwd: elsewhere, env, encoding: 'utf8' });
  assert.ok(c.error === undefined, 'the claims copy could not be started for check');
  const lines = (c.stdout || '').split('\n').filter(Boolean);
  assert.ok(c.status === 0 && lines[lines.length - 1] === 'CLAIMS: OK', 'check with default paths did not pass');
});

test('a cell with no source fails', () => {
  failsOnData((d) => { delete d.products[0].cells.what.source; }, 'alpha/what: no source');
});

test('a cell with no text fails', () => {
  failsOnData((d) => { d.products[0].cells.price.text = ''; }, 'alpha/price: no text');
});

test('a missing cell fails as no text', () => {
  failsOnData((d) => { delete d.products[0].cells.price; }, 'alpha/price: no text');
});

test('a cell with no date fails', () => {
  failsOnData((d) => { delete d.products[0].cells.what.checked; }, 'alpha/what: no date');
});

test('an invalid date fails', () => {
  failsOnData((d) => { d.products[0].cells.what.checked = '2026-13-45'; }, 'alpha/what: no date');
  failsOnData((d) => { d.products[0].cells.what.checked = 'yesterday'; }, 'alpha/what: no date');
});

test('a source on the wrong site fails', () => {
  failsOnData((d) => { d.products[0].cells.what.source = 'https://www.example.org/help'; }, "alpha/what: source not on maker's site");
});

test('a look-alike host fails', () => {
  failsOnData((d) => { d.products[0].cells.what.source = 'https://example.com.evil.example/help'; }, "alpha/what: source not on maker's site");
  failsOnData((d) => { d.products[0].cells.what.source = 'https://notexample.com/help'; }, "alpha/what: source not on maker's site");
});

test('an http: source fails', () => {
  failsOnData((d) => { d.products[0].cells.what.source = 'http://www.example.com/help'; }, "alpha/what: source not on maker's site");
});

test('a subdomain of the listed site passes, the bare site passes', () => {
  const s = setup((d) => {
    d.products[0].cells.what.source = 'https://help.example.com/a';
    d.products[0].cells.price.source = 'https://example.com/b';
  });
  const r = check(s);
  assert.ok(r.code === 0 && r.last === 'CLAIMS: OK', 'subdomain or bare site was refused');
});

test('a date 61 days old is stale; 60 days old passes', () => {
  failsOnData((d) => { d.products[0].cells.what.checked = dayOffset(-61); }, 'alpha/what: stale date');
  const s = setup((d) => { d.products[0].cells.what.checked = dayOffset(-60); });
  const r = check(s);
  assert.ok(r.code === 0 && r.last === 'CLAIMS: OK', 'a 60-day-old date was refused');
});

test('a date in the future fails', () => {
  failsOnData((d) => { d.products[0].cells.what.checked = dayOffset(2); }, 'alpha/what: date in the future');
});

test('a README table out of step with the data fails', () => {
  const s = setup();
  const data = goodData();
  data.products[0].cells.what.text = 'A different sentence entirely';
  writeData(s.dir, data);
  failsWith(check(s), 'README table differs from data');
});

test('a README table with CRLF endings and trailing spaces still matches', () => {
  const s = setup();
  const t = run(['table', '--data', s.dataFile], s.dir);
  const lines = t.out.replace(/\n+$/, '').split('\n').map((l) => l + '  ');
  const body = `\n\n${lines.join('\r\n')}\r\n\r\n`;
  fs.writeFileSync(s.readmeFile, `# T\r\n${START}${body}${END}\r\nend\r\n`);
  const r = check(s);
  assert.ok(r.code === 0 && r.last === 'CLAIMS: OK', 'CRLF or trailing spaces made a matching table fail');
});

test('a README with no markers fails', () => {
  const s = setup();
  fs.writeFileSync(s.readmeFile, '# Title\n\nNo table here.\n');
  failsWith(check(s), 'README has no claims table');
});

test('a missing data file fails', () => {
  const s = setup();
  fs.rmSync(s.dataFile);
  const r = check(s);
  assert.ok(r.code === 1 && r.last.startsWith('CLAIMS: FAIL ('), 'missing data file did not fail cleanly');
  assert.ok(!/at .*\.mjs|Error:/.test(r.out + r.err), 'a stack trace or raw error was printed');
});

test('a missing README fails', () => {
  const s = setup();
  fs.rmSync(s.readmeFile);
  const r = check(s);
  assert.ok(r.code === 1 && r.last.startsWith('CLAIMS: FAIL ('), 'missing README did not fail cleanly');
  assert.ok(!/at .*\.mjs|Error:/.test(r.out + r.err), 'a stack trace or raw error was printed');
});

test('data that is not JSON fails, in check and in table', () => {
  const dir = makeDir();
  const dataFile = path.join(dir, 'data.json');
  fs.writeFileSync(dataFile, '{ this is not json');
  const readmeFile = writeReadme(dir, '| x |');
  const c = run(['check', '--data', dataFile, '--readme', readmeFile], dir);
  assert.ok(c.code === 1 && c.last.startsWith('CLAIMS: FAIL ('), 'check on non-JSON did not fail');
  const t = run(['table', '--data', dataFile], dir);
  assert.ok(t.code === 1 && t.last.startsWith('CLAIMS: FAIL ('), 'table on non-JSON did not fail');
});

test('a home-built cell without source or date passes, but with no text fails', () => {
  const s = setup();
  const r = check(s);
  assert.ok(r.code === 0 && r.last === 'CLAIMS: OK', 'home-built cell without source was refused');
  failsOnData((d) => { d.products[1].cells.what.text = ''; }, 'home/what: no text');
});

test('table prints a header, a rule line and one line per row, LF only', () => {
  const dir = makeDir();
  const dataFile = writeData(dir, goodData());
  const t = run(['table', '--data', dataFile], dir);
  assert.ok(t.code === 0, 'table did not exit 0');
  assert.ok(!t.out.includes('\r'), 'table output holds a carriage return');
  const lines = t.out.split('\n').filter((l) => l.length > 0);
  assert.ok(lines.length === 4, 'table should have header, rule and two row lines');
  assert.ok(lines[0] === '| | Alpha (ExampleCo) | Homer (home-built) |', 'header line is wrong');
  assert.ok(lines[1] === '|---|---|---|', 'rule line is wrong');
  assert.ok(lines[2].startsWith('| What it is | '), 'first row line is wrong');
  assert.ok(lines[3].startsWith('| Price | '), 'second row line is wrong');
  assert.ok(lines[2].includes('([source](https://www.example.com/help/what), checked '), 'maker cell lacks source and date');
  assert.ok(lines[2].endsWith('| Lives in a chat app |'), 'home-built cell should be text only');
});

test('a pipe in cell text is escaped in the table', () => {
  const dir = makeDir();
  const data = goodData();
  data.products[1].cells.what.text = 'one | two';
  const t = run(['table', '--data', writeData(dir, data)], dir);
  assert.ok(t.code === 0 && t.out.includes('one \\| two'), 'pipe was not escaped');
});

test('an unknown or missing command fails with the usage line', () => {
  const dir = makeDir();
  const usage = 'CLAIMS: FAIL (usage: claims.mjs check|table [--data <file>] [--readme <file>])';
  for (const args of [['frobnicate'], []]) {
    const r = run(args, dir);
    assert.ok(r.code === 1, 'unknown command did not exit 1');
    assert.ok(r.last === usage, 'usage line is wrong');
  }
});

test('a FAIL line never contains cell text, URLs or stack traces', () => {
  const dir = makeDir();
  const data = goodData();
  data.products[0].cells.what.source = 'https://www.example.org/secret-path';
  delete data.products[0].cells.price.checked;
  const dataFile = writeData(dir, data);
  const gt = run(['table', '--data', writeData(dir, goodData(), 'good.json')], dir);
  const readmeFile = writeReadme(dir, gt.out.replace(/\n+$/, ''));
  const r = run(['check', '--data', dataFile, '--readme', readmeFile], dir);
  const all = r.out + r.err;
  assert.ok(r.code === 1 && r.last.startsWith('CLAIMS: FAIL ('), 'expected a FAIL line');
  assert.ok(!all.includes(SECRET_TEXT), 'cell text leaked into the output');
  assert.ok(!all.includes('secret-path') && !all.includes('example.org'), 'a URL leaked into the output');
  assert.ok(!/\n\s+at /.test(all), 'a stack trace leaked into the output');
});

test('more than five reasons are cut to five plus "and <n> more"', () => {
  const dir = makeDir();
  const data = goodData();
  data.rows = ['a', 'b', 'c', 'd', 'e', 'f', 'g'].map((id) => ({ id, label: id.toUpperCase() }));
  data.products[0].cells = {};
  data.products[1].cells = {};
  for (const r of data.rows) data.products[1].cells[r.id] = { text: 't' };
  const dataFile = writeData(dir, data);
  const readmeFile = writeReadme(dir, '| x |');
  const r = run(['check', '--data', dataFile, '--readme', readmeFile], dir);
  assert.ok(r.code === 1, 'expected exit 1');
  assert.ok(/and \d+ more\)$/.test(r.last), 'last line lacks the "and <n> more" tail');
  assert.ok(r.last.split('alpha/').length - 1 === 5, 'exactly five reasons should be shown');
});
