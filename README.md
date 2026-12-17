<p><img src="docs/logo.svg" width="64" height="64" alt=""></p>

# Golemail

A self-hosted mail client for people who forward a custom domain into Gmail.

If you use Cloudflare Email Routing (or any forwarder) to send `you@yourdomain.com` into a Gmail inbox, Gmail replies go out from the Gmail address. Golemail reads that inbox through the Gmail API and sends replies through [Resend](https://resend.com), so they leave from your own domain.

Fork it, set a few environment variables, and it's yours. Nothing personal is hard-coded.

```
apps/
  android/   Kotlin + Jetpack Compose app
  web/       Next.js: the send API now, the web client later
packages/    shared code (later)
```

## How it works

- **Reading:** the app asks Google for the `gmail.modify` scope on the device and calls the Gmail REST API directly. The server never sees your inbox.
- **Sending:** the app posts the message to `/api/send` on your Next.js deployment with an access key. The server checks that the From address is in `FROM_ADDRESSES` and sends through Resend. The Resend key never ships in the app.
- **Threading:** replies carry `In-Reply-To` and `References`, so they stay in the recipient's thread.
- **Sent copies:** after a send, the app inserts a copy into Gmail with the `SENT` label in the same thread. Gmail shows both sides of the conversation, and the app's Sent tab lists them.
- **Privacy:** HTML mail renders with JavaScript off and remote content blocked until you tap "Show images".

## 1. Resend

1. Add and verify your domain in Resend. This sets SPF and DKIM on a subdomain, so it works alongside Cloudflare Email Routing's MX records.
2. Create an API key with **Sending access** limited to that domain.

## 2. Server (`apps/web`)

| Variable | Example | |
| --- | --- | --- |
| `RESEND_API_KEY` | `re_...` | Resend sending key |
| `ACCESS_KEY` | output of `openssl rand -base64 32` | The app's password for the server, at least 16 characters |
| `FROM_ADDRESSES` | `hello@example.com,support@example.com` | Addresses you may send as. The first is the default. |
| `FROM_NAME` | `Your Name` | Optional display name |

Deploy to Vercel: import the repo, set **Root Directory** to `apps/web`, and add the variables above. Any host that runs Next.js works.

Check it: `https://<your-deployment>/api/health` returns `{"ok":true}`.

For local development:

```bash
cp apps/web/.env.example apps/web/.env.local
```

```bash
pnpm install && pnpm dev
```

API (all but `/api/health` need `Authorization: Bearer <ACCESS_KEY>`):

- `GET /api/health`
- `GET /api/config` returns `{ from: string[], name: string }`
- `POST /api/send` with `{ from, to[], cc[], subject, text, html, inReplyTo, references }` returns `{ id }`

## 3. Google Cloud (Gmail API)

Each fork needs its own Google Cloud project.

1. In [Google Cloud Console](https://console.cloud.google.com), create a project and enable the **Gmail API**.
2. Under **Google Auth Platform**, set up branding (External audience). Add your Gmail address under **Audience → Test users**.
3. Under **Data access**, add the scope `https://www.googleapis.com/auth/gmail.modify`.
4. Create an **OAuth client** of type **Android** with your application ID (see below) and the SHA-1 of each signing key you use:
   ```bash
   keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android
   ```
   No client ID goes into the code: Play services matches the app by application ID and signature.

While the app is in **Testing**, Google may ask you to consent again after about 7 days. Pressing **Publish app** moves it to "In production" without verification. You'll then see an "unverified app" warning on consent, which is fine for personal use.

## 4. Android app (`apps/android`)

Needs JDK 17 and the Android SDK (platform 35). Android Studio works, or the command line.

Put your settings in `apps/android/local.properties` (gitignored):

```properties
sdk.dir=/path/to/android/sdk
golemail.applicationId=com.yourname.golemail
golemail.serverUrl=https://your-golemail.vercel.app
```

Both `golemail.*` values are optional. The application ID defaults to `app.golemail`, but use your own if you'll ever install it next to someone else's build. It must match the Android OAuth client. Without `serverUrl`, you enter the URL on first launch, along with the access key.

For a signed release build, create a keystore and `apps/android/keystore.properties` (gitignored):

```properties
storeFile=/path/to/golemail-release.jks
storePassword=...
keyAlias=golemail
keyPassword=...
```

```bash
cd apps/android && ./gradlew assembleRelease
```

Add the release key's SHA-1 to Google Cloud too.

## Using it

- **Inbox**, **@yourdomain** (only mail sent to your domain) and **Sent** tabs. Pull to refresh.
- Opening a thread marks it read. **Archive** and **Unread** sit in the top bar.
- **Reply** and **Reply all** pick the domain address the mail was sent to as From, and quote the original.

Golemail uses whichever Google account you picked on first consent. To switch accounts, remove Golemail's access at myaccount.google.com → Security → Third-party connections, then tap **Connect Gmail** again.

## Later

- Web client in `apps/web` with Google sign-in in the browser.
- New conversations started from Compose: the Sent copy in Gmail gets its own Message-ID, which differs from the one Resend sends. When the other side replies, Gmail may start a new thread. Replies inside existing threads are not affected.
- Attachments, search, and notifications through Gmail push.

## License

[MIT](LICENSE)
