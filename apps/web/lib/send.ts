import "server-only";
import { fromAddresses, fromName } from "./server";

const EMAIL = /^[^\s@<>(),;:"\\]+@[^\s@<>(),;:"\\]+\.[^\s@<>(),;:"\\]+$/;
const MESSAGE_ID = /^<[^<>\s]+>$/;
const MAX_RECIPIENTS = 50;

export interface SendInput {
  from?: string;
  to?: unknown;
  cc?: unknown;
  bcc?: unknown;
  subject?: unknown;
  text?: unknown;
  html?: unknown;
  inReplyTo?: unknown;
  references?: unknown;
}

export class SendError extends Error {
  constructor(message: string, readonly status = 400) {
    super(message);
  }
}

function recipients(value: unknown, field: string): string[] {
  if (value === undefined || value === null) return [];
  if (!Array.isArray(value)) throw new SendError(`${field} must be a list`);
  const list = value.map((item) => String(item).trim()).filter(Boolean);
  for (const address of list) {
    if (!EMAIL.test(address)) throw new SendError(`Invalid address in ${field}: ${address}`);
  }
  return list;
}

function messageIds(value: unknown): string[] {
  if (typeof value !== "string") return [];
  return value.split(/\s+/).filter((id) => MESSAGE_ID.test(id)).slice(-100);
}

function singleLine(value: unknown): string {
  return typeof value === "string" ? value.replace(/[\r\n]+/g, " ").trim() : "";
}

export async function sendMail(input: SendInput): Promise<string> {
  const apiKey = process.env.RESEND_API_KEY;
  if (!apiKey) throw new SendError("RESEND_API_KEY is not set", 500);

  const allowed = fromAddresses();
  const from = (input.from ?? allowed[0] ?? "").trim().toLowerCase();
  if (!allowed.includes(from)) throw new SendError("From address is not allowed", 403);

  const to = recipients(input.to, "to");
  const cc = recipients(input.cc, "cc");
  const bcc = recipients(input.bcc, "bcc");
  if (to.length === 0) throw new SendError("At least one recipient is required");
  if (to.length + cc.length + bcc.length > MAX_RECIPIENTS) throw new SendError("Too many recipients");

  const text = typeof input.text === "string" ? input.text : "";
  const html = typeof input.html === "string" ? input.html : "";
  if (!text && !html) throw new SendError("Message body is empty");

  const headers: Record<string, string> = {};
  const inReplyTo = messageIds(input.inReplyTo).pop();
  const references = messageIds(input.references);
  if (inReplyTo) headers["In-Reply-To"] = inReplyTo;
  if (references.length) headers["References"] = references.join(" ");

  const name = fromName();
  const response = await fetch("https://api.resend.com/emails", {
    method: "POST",
    headers: {
      authorization: `Bearer ${apiKey}`,
      "content-type": "application/json",
    },
    body: JSON.stringify({
      from: name ? `${name} <${from}>` : from,
      to,
      cc: cc.length ? cc : undefined,
      bcc: bcc.length ? bcc : undefined,
      subject: singleLine(input.subject) || "(no subject)",
      text: text || undefined,
      html: html || undefined,
      headers: Object.keys(headers).length ? headers : undefined,
    }),
  });

  const result = (await response.json().catch(() => ({}))) as { id?: string; message?: string };
  if (!response.ok) throw new SendError(result.message ?? `Resend returned ${response.status}`, 502);
  return result.id ?? "";
}
