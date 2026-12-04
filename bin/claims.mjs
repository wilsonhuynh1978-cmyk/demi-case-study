#!/usr/bin/env node
// Claim checker front door: node bin/claims.mjs <check|table> [--data <file>] [--readme <file>]
// Reads the comparison data, prints the README table, or checks every Claim and the README table.
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = path.join(path.dirname(fileURLToPath(import.meta.url)), '..');
const USAGE = 'usage: claims.mjs check|table [--data <file>] [--readme <file>]';
const START = '<!-- claims:start -->';
const END = '<!-- claims:end -->';
const MAX_STALE_DAYS = 60;
const MAX_SHOWN = 5;

function finish(lines, ok, why) {
  const out = [...lines, ok ? 'CLAIMS: OK' : `CLAIMS: FAIL (${why})`];
  process.stdout.write(out.join('\n') + '\n');
  process.exitCode = ok ? 0 : 1;
}

function parseArgs(argv) {
  const [cmd, ...rest] = argv;
  const opts = { cmd, data: path.join(ROOT, 'data', 'comparison.json'), readme: path.join(ROOT, 'README.md') };
  for (let i = 0; i < rest.length; i += 1) {
    if ((rest[i] === '--data' || rest[i] === '--readme') && i + 1 < rest.length) {
      opts[rest[i].slice(2)] = path.resolve(rest[i + 1]);
      i += 1;
    } else {
      return null;
    }
  }
  return opts;
}

// Returns { data } or { error } where error is a short file-level reason.
function loadData(file) {
  let raw;
  try {
    raw = fs.readFileSync(file, 'utf8');
  } catch {
    return { error: 'data file missing' };
  }
  let data;
  try {
    data = JSON.parse(raw);
  } catch {
    return { error: 'data file is not JSON' };
  }
  if (!data || !Array.isArray(data.rows) || !Array.isArray(data.products)) {
    return { error: 'data file has no rows and products' };
  }
  return { data };
}

const esc = (s) => String(s ?? '').replaceAll('|', '\\|');

function buildTable(data) {
  const lines = [];
  lines.push('| | ' + data.products.map((p) => `${esc(p.name)} (${esc(p.maker)})`).join(' | ') + ' |');
  lines.push('|' + '---|'.repeat(data.products.length + 1));
  for (const row of data.rows) {
    const cells = data.products.map((p) => {
      const c = (p.cells || {})[row.id] || {};
      const text = esc(c.text);
      if (p.homeBuilt) return text;
      return `${text} ([source](${c.source ?? ''}), checked ${c.checked ?? ''})`;
    });
    lines.push(`| ${esc(row.label)} | ${cells.join(' | ')} |`);
  }
  return lines.join('\n');
}

function dayNumber(y, m, d) {
  return Date.UTC(y, m - 1, d) / 86400000;
}

function parseDay(s) {
  const m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(typeof s === 'string' ? s : '');
  if (!m) return null;
  const [y, mo, d] = [Number(m[1]), Number(m[2]), Number(m[3])];
  const dt = new Date(Date.UTC(y, mo - 1, d));
  if (dt.getUTCFullYear() !== y || dt.getUTCMonth() !== mo - 1 || dt.getUTCDate() !== d) return null;
  return dayNumber(y, mo, d);
}

function onOfficialSite(source, sites) {
  let url;
  try {
    url = new URL(source);
  } catch {
    return false;
  }
  if (url.protocol !== 'https:') return false;
  const host = url.hostname.toLowerCase();
  return (sites || []).some((s) => {
    const site = String(s).toLowerCase();
    return host === site || host.endsWith('.' + site);
  });
}

function cellReasons(data, today) {
  const reasons = [];
  for (const p of data.products) {
    for (const row of data.rows) {
      const c = (p.cells || {})[row.id];
      const key = `${p.id}/${row.id}`;
      if (!c || typeof c.text !== 'string' || c.text.trim() === '') {
        reasons.push(`${key}: no text`);
        continue;
      }
      if (p.homeBuilt) continue;
      if (typeof c.source !== 'string' || c.source === '') {
        reasons.push(`${key}: no source`);
      } else if (!onOfficialSite(c.source, p.officialSites)) {
        reasons.push(`${key}: source not on maker's site`);
      }
      const day = parseDay(c.checked);
      if (day === null) reasons.push(`${key}: no date`);
      else if (day > today) reasons.push(`${key}: date in the future`);
      else if (today - day > MAX_STALE_DAYS) reasons.push(`${key}: stale date`);
    }
  }
  return reasons;
}

function normalise(text) {
  const lines = text.replace(/\r\n/g, '\n').split('\n').map((l) => l.replace(/[ \t]+$/, ''));
  while (lines.length && lines[0] === '') lines.shift();
  while (lines.length && lines[lines.length - 1] === '') lines.pop();
  return lines.join('\n');
}

// Returns the text between the marker lines, or null when a marker line is missing.
function readmeBlock(text) {
  const lines = text.replace(/\r\n/g, '\n').split('\n');
  const a = lines.findIndex((l) => l.trim() === START);
  if (a === -1) return null;
  const b = lines.findIndex((l, i) => i > a && l.trim() === END);
  if (b === -1) return null;
  return lines.slice(a + 1, b).join('\n');
}

function runCheck(opts) {
  const reasons = [];
  const loaded = loadData(opts.data);
  const today = (() => {
    const n = new Date();
    return dayNumber(n.getFullYear(), n.getMonth() + 1, n.getDate());
  })();
  if (loaded.error) reasons.push(loaded.error);
  else reasons.push(...cellReasons(loaded.data, today));

  let readme = null;
  try {
    readme = fs.readFileSync(opts.readme, 'utf8');
  } catch {
    reasons.push('README missing');
  }
  if (readme !== null) {
    const block = readmeBlock(readme);
    if (block === null) reasons.push('README has no claims table');
    else if (loaded.data && normalise(block) !== normalise(buildTable(loaded.data))) {
      reasons.push('README table differs from data');
    }
  }

  if (reasons.length === 0) return finish([], true);
  const shown = reasons.slice(0, MAX_SHOWN);
  if (reasons.length > MAX_SHOWN) shown.push(`and ${reasons.length - MAX_SHOWN} more`);
  return finish([], false, shown.join('; '));
}

function main() {
  const opts = parseArgs(process.argv.slice(2));
  if (!opts || (opts.cmd !== 'check' && opts.cmd !== 'table')) return finish([], false, USAGE);
  if (opts.cmd === 'check') return runCheck(opts);
  const loaded = loadData(opts.data);
  if (loaded.error) return finish([], false, loaded.error);
  process.stdout.write(buildTable(loaded.data) + '\n');
  process.exitCode = 0;
  return undefined;
}

main();
