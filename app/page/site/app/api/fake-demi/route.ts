// SPDX-License-Identifier: MIT
// Stand-in written for this repo. It has no login: anyone who can reach it can use it.
// It is not how the real page is protected. It only serves made-up data from memory.
import type { DemiAction } from "../../../../ui/demi-types";
import { fakeGateway } from "../../../../fake/fakeGateway.ts";

export const dynamic = "force-dynamic";

export async function GET(): Promise<Response> {
  return Response.json(fakeGateway.state());
}

export async function POST(req: Request): Promise<Response> {
  let body: DemiAction;
  try {
    body = (await req.json()) as DemiAction;
  } catch {
    return Response.json({ ok: false, error: "Bad request." }, { status: 400 });
  }
  const result = fakeGateway.act(body);
  return Response.json(result, { status: result.ok ? 200 : 400 });
}
