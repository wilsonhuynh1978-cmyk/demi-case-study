// SPDX-License-Identifier: MIT
// Stand-in written for this repo. Shows the Demi chat column on the fake gateway.
import DemiApp from "../../ui/DemiApp";
import { fakeGateway } from "../../fake/fakeGateway.ts";

export const dynamic = "force-dynamic";

export default function Page() {
  return <DemiApp initial={fakeGateway.state()} />;
}
