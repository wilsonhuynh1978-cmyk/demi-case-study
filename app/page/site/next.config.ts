// SPDX-License-Identifier: MIT
// Stand-in written for this repo. Sets the root to the repo root (three folders up); the site itself calls nothing outside this computer.
import path from "node:path";
import { fileURLToPath } from "node:url";
import type { NextConfig } from "next";

const here = path.dirname(fileURLToPath(import.meta.url));
const root = path.resolve(here, "..", "..", "..");

const config: NextConfig = {
  turbopack: { root },
  outputFileTracingRoot: root,
};

export default config;
