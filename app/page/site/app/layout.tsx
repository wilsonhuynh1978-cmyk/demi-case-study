// SPDX-License-Identifier: MIT
// Stand-in written for this repo. System font only; no icon file.
import type { ReactNode } from "react";
import "../../ui/stand-in.css";

export const metadata = {
  title: "Demi page (made-up data)",
  description: "The chat column of the Demi page, running on a pretend back end.",
};

export default function RootLayout({ children }: { children: ReactNode }) {
  return (
    <html lang="en">
      <body>{children}</body>
    </html>
  );
}
