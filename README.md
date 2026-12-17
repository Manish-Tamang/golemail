<div align="center">
  <h1>
    <img src="docs/logo.svg" width="72" height="51" alt="Golemail logo"><br>
    Golemail
  </h1>
  <p>Read your Gmail. Reply from your own domain.</p>
  <p>
    <a href="LICENSE"><img src="https://img.shields.io/github/license/Manish-Tamang/golemail?color=4f7cff" alt="MIT license"></a>
    <img src="https://img.shields.io/badge/Android-8.0%2B-2fbf71?logo=android&logoColor=white" alt="Android 8.0+">
    <img src="https://img.shields.io/badge/Kotlin-Compose-9b6bff?logo=kotlin&logoColor=white" alt="Kotlin and Jetpack Compose">
    <img src="https://img.shields.io/badge/Next.js-16-000000?logo=nextdotjs&logoColor=white" alt="Next.js 16">
    <img src="https://img.shields.io/badge/sends%20with-Resend-ff8a2a" alt="Sends with Resend">
  </p>
</div>

---

You forward `you@yourdomain.com` into Gmail (with Cloudflare Email Routing, say), but Gmail replies go out from the Gmail address. Golemail reads that inbox through the Gmail API and sends through [Resend](https://resend.com), so replies leave from your domain.

It's self-hosted and forkable. Nothing personal is hard-coded.

## How it works

```
Gmail API  ──read──▶  Android app  ──send──▶  apps/web (Next.js)  ──▶  Resend
                           │
                           └── saves a Sent copy back into the Gmail thread
```

- Your inbox goes from Google straight to the phone. The server only sees outgoing mail.
- Replies keep `In-Reply-To` and `References`, so threads stay intact.
- HTML mail opens with scripts off and remote images blocked until you allow them.

## Setup

### 1. Resend

Verify your domain in Resend. Then create an API key with sending access limited to that domain.

### 2. Server

Deploy `apps/web` (on Vercel, set **Root Directory** to `apps/web`) with:

| Variable | |
| --- | --- |
| `RESEND_API_KEY` | Resend sending key |
| `ACCESS_KEY` | The app's password, 16+ characters (`openssl rand -base64 32`) |
| `FROM_ADDRESSES` | Addresses you may send as, comma-separated. The first is the default. |
| `FROM_NAME` | Display name (optional) |

`/api/health` should return `{"ok":true}`.

### 3. Google Cloud

1. Create a project and enable the **Gmail API**.
2. In **Google Auth Platform**, set up an External app, add yourself as a test user, and add the `gmail.modify` scope.
3. Create an **Android** OAuth client with your application ID and signing key SHA-1:
   ```bash
   keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android
   ```

In Testing mode, Google may ask you to consent again every 7 days. Publishing the app without verification stops that.

### 4. Android app

In `apps/android/local.properties`:

```properties
golemail.applicationId=com.yourname.golemail
golemail.serverUrl=https://your-golemail.vercel.app
```

Then build:

```bash
cd apps/android && ./gradlew assembleDebug
```

Both values are optional. The application ID defaults to `app.golemail`, and without a server URL you enter it on first launch. For release builds, add `keystore.properties` with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`, and register that key's SHA-1 too.

## Development

```bash
cp apps/web/.env.example apps/web/.env.local
```

```bash
pnpm install && pnpm dev
```

| Endpoint | |
| --- | --- |
| `GET /api/health` | Status, no auth |
| `GET /api/config` | Sender addresses and name |
| `POST /api/send` | `{ from, to[], cc[], subject, text, html, inReplyTo, references }` |

Everything except `/api/health` needs `Authorization: Bearer <ACCESS_KEY>`.

## Roadmap

- [ ] Web client in `apps/web`
- [ ] Attachments
- [ ] Search
- [ ] Push notifications
- [ ] One Message-ID for both the sent mail and its Gmail copy, so new conversations thread on reply

## License

[MIT](LICENSE)
