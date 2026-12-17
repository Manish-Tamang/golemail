import "server-only";
import { createHash, timingSafeEqual } from "node:crypto";

export function fromAddresses(): string[] {
  return (process.env.FROM_ADDRESSES ?? "")
    .split(",")
    .map((address) => address.trim().toLowerCase())
    .filter(Boolean);
}

export function fromName(): string {
  return (process.env.FROM_NAME ?? "").replace(/[\r\n"<>]+/g, " ").trim();
}

export function json(body: unknown, status = 200): Response {
  return Response.json(body, { status, headers: { "cache-control": "no-store" } });
}

export function fail(message: string, status = 400): Response {
  return json({ error: message }, status);
}

export function authorized(request: Request): boolean {
  const expected = process.env.ACCESS_KEY ?? "";
  if (expected.length < 16) return false;
  const header = request.headers.get("authorization") ?? "";
  const token = header.startsWith("Bearer ") ? header.slice(7) : "";
  const digest = (value: string) => createHash("sha256").update(value).digest();
  return timingSafeEqual(digest(token), digest(expected));
}
