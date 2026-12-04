// SPDX-License-Identifier: MIT
// Stand-in written for this repo. Starts the Demi page on this computer only.
import { spawn } from "node:child_process";
import { createRequire } from "node:module";
import { dirname, resolve } from "node:path";
import { fileURLToPath } from "node:url";

const here = dirname(fileURLToPath(import.meta.url));
const root = resolve(here, "..", "..", "..");
const require = createRequire(import.meta.url);

console.log("The Demi page runs on this computer only, on made-up data.");
console.log("It has no login. That is not how the real page is protected.");

let nextBin;
try {
  nextBin = require.resolve("next/dist/bin/next");
} catch {
  console.log("PAGE: FAIL (next is not installed; run npm install first)");
  process.exit(2);
}

// The host is fixed to this computer's loopback address; the port is Next's own default.
const child = spawn(process.execPath, [nextBin, "dev", "app/page/site", "--hostname", "127.0.0.1"], {
  cwd: root,
  stdio: "inherit",
  // The page sends no usage data.
  env: { ...process.env, NEXT_TELEMETRY_DISABLED: "1" },
});
child.on("error", (err) => {
  console.log(`PAGE: FAIL (could not start: ${err.code ?? "unknown error"})`);
  process.exit(1);
});
child.on("exit", (code) => process.exit(code ?? 0));
for (const sig of ["SIGINT", "SIGTERM"]) process.on(sig, () => child.kill(sig));
