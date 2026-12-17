import { SendError, sendMail, type SendInput } from "@/lib/send";
import { authorized, fail, json } from "@/lib/server";

export async function POST(request: Request) {
  if (!authorized(request)) return fail("Unauthorized", 401);

  let input: SendInput;
  try {
    input = await request.json();
  } catch {
    return fail("Body must be JSON");
  }

  try {
    return json({ id: await sendMail(input) });
  } catch (error) {
    if (error instanceof SendError) return fail(error.message, error.status);
    return fail("Could not send", 500);
  }
}
