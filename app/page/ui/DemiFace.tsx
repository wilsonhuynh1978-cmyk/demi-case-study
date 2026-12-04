// SPDX-License-Identifier: MIT
// Real code from the Demi page, cleaned for this repo.
"use client";

import { useId } from "react";

/** Demi as a tiny chip face (48x44), drawn in code. */
export function DemiFace({ size = 24, className = "" }: { size?: number; className?: string }) {
  const raw = useId();
  const id = "df" + raw.replace(/[^a-zA-Z0-9]/g, "");
  const rim = "var(--cc-demi-rim)";
  return (
    <svg viewBox="0 0 48 44" className={`cc-demi-face ${className}`} aria-hidden="true" style={{ width: size, height: size * (44 / 48) }}>
      <defs>
        <radialGradient id={`${id}-cu`} cx="45%" cy="38%" r="70%">
          <stop offset="0" stopColor="#F6C27E" />
          <stop offset="1" stopColor="#C8742E" />
        </radialGradient>
      </defs>
      <path d="M7 20 L9 3 L20 11 Z M41 20 L39 3 L28 11 Z" fill="#1c1a26" stroke={rim} strokeWidth={2} strokeLinejoin="round" />
      <ellipse cx={24} cy={25} rx={18} ry={15.5} fill="#1c1a26" stroke={rim} strokeWidth={2} />
      <ellipse cx={17} cy={25} rx={4.6} ry={5.2} fill={`url(#${id}-cu)`} />
      <ellipse cx={31} cy={25} rx={4.6} ry={5.2} fill={`url(#${id}-cu)`} />
      <ellipse cx={17.5} cy={25.6} rx={1.4} ry={3.4} fill="#1a0f06" />
      <ellipse cx={31.5} cy={25.6} rx={1.4} ry={3.4} fill="#1a0f06" />
      <circle cx={15.6} cy={23} r={1.3} fill="#fff" />
      <circle cx={29.6} cy={23} r={1.3} fill="#fff" />
      <path d="M22.5 31 L25.5 31 L24 33 Z" fill="#f49ab0" />
    </svg>
  );
}
