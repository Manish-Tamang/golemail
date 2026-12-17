import { json } from "@/lib/server";

export function GET() {
  return json({ ok: true });
}
