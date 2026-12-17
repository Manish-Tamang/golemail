import { authorized, fail, fromAddresses, fromName, json } from "@/lib/server";

export function GET(request: Request) {
  if (!authorized(request)) return fail("Unauthorized", 401);
  return json({ from: fromAddresses(), name: fromName() });
}
