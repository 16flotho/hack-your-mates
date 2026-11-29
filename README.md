# HackYourMates

HackYourMates is an Android app for consent-based scam training. Friends, families and teams form private groups, send each other fake phishing emails and calls, and learn from the ones they fall for. It is a hackathon project.

## How it works

1. **Join a group.** Create one or open an invite link (`/join/<code>`). Receiving exercises, voice cloning and use of your face are three separate consents, stored per group.
2. **Onboard.** Answer short spoken questions, which are transcribed and turned into a recommendation. With voice consent, the recordings are also used to create your voice clone, even if you consent later. You can then add a face photo for video calls or skip that step.
3. **Launch an exercise.** Pick consenting members of your group. Every exercise sends an email. You can add a voice call or a video call.
4. **Report or get hooked.** Reporting the email with its code earns the recipient a point. If they open the link in the app first, the launcher gets the point and the recipient gets a debrief of the red flags.
5. **Learn.** Lessons cover phishing emails, text messages, phone calls, QR codes, passwords, two-step login and AI fakes. The Practice tab has a ranking and an attack log.

You can also send yourself a test run, which awards no points.

### Safety rules

- Apart from test runs to yourself, only group members who consented to exercises can be targeted.
- Without voice consent and a finished clone, voice calls use a stock voice.
- Video calls require voice consent, face consent, an uploaded photo and the launcher's own finished voice clone.
- Voice clones and face photos can be deleted in the app, which also revokes the matching consent and requests deletion of any Anam copies.
- Exercise links lead to the reveal and never ask for credentials.

## Repository layout

| Path | Contents |
| --- | --- |
| [`android/`](android) | Native app: Kotlin, Jetpack Compose, Material 3 |
| [`backend/`](backend) | API: TypeScript and Hono on Cloudflare Workers, with D1 migrations and tests |
| [`presentation/`](presentation) | Pitch deck that mirrors two phones live over adb |
| [`docs/`](docs) | Demo script, UI direction and setup guides |
| [`hackyourmates/`](hackyourmates), [`tests/`](tests) | Legacy Python web prototype and its tests |

## Architecture

```text
Android app ── HTTPS ──► Cloudflare Worker ──► D1: accounts, groups, consents, results
     ▲                        │              ├─► KV: audio, photos, generated video
     │                        │              ├─► Cloudflare Email Service
     │                        │              ├─► LLM: email copy, call scripts, interview
     │                        │              ├─► ElevenLabs: speech, transcription, cloning
     │                        │              └─► Anam / Sync.so / Replicate (optional lip-sync)
     └── push (optional) ◄── Firebase Cloud Messaging
```

- The app uses `https://fish.unexcellent.com` by default. You can change the URL under **Server URL & Demo Tools** on the sign-in screen.
- Push messages contain only a call ID. Android Telecom then shows the incoming call. Without push, the app polls for calls while it is open.
- The LLM is `claude-haiku-5-5`, reached through the CHECK24 HackaTUM proxy. Emails and call scripts have prepared fallbacks, and a call without audio still shows captions.

## Run the backend locally

Requires Node.js and [pnpm](https://pnpm.io). From the repository root:

```sh
pnpm --dir backend install
cp backend/.dev.vars.example backend/.dev.vars
pnpm --dir backend exec wrangler d1 migrations apply hackyourmates-db --local
pnpm --dir backend dev
```

The server listens on port 8787, and an Android emulator reaches it at `http://10.0.2.2:8787`. Demo data is created on first use.

Set these in `backend/.dev.vars`, which is ignored by Git:

| Variable | Purpose |
| --- | --- |
| `LLM_API_KEY` | Generated emails, call scripts and interview results |
| `ELEVENLABS_API_KEY` | Speech, transcription and voice cloning |
| `APP_BASE_URL` | Base URL used in email links |
| `EMAIL_FROM_ADDRESS` | Sender address |
| `FCM_SERVICE_ACCOUNT` | Optional. Firebase service account JSON for call push |
| `LIPSYNC_PROVIDER` | Optional. `sync`, `replicate` or `anam`. Empty turns lip-sync off |
| `MEDIA_SIGNING_SECRET` | Signs media URLs for `sync` and `replicate` (at least 16 characters) |
| `SYNC_API_KEY` | Sync.so key |
| `REPLICATE_*` | Replicate token, model version and input field names |
| `ANAM_*` | Anam key, optional fallback avatar and owner email, stock voice, and voice import switch |

`LLM_API_URL`, `LLM_MODEL`, `EMAIL_FROM_NAME` and `DEMO_MODE` have defaults in [`backend/wrangler.jsonc`](backend/wrangler.jsonc).

With lip-sync off, or if no render can be made, video calls show the launcher's photo while their cloned voice plays. Sync.so and Replicate need a publicly reachable backend because they download media from it; Anam does not.

With `anam`, each person gets an avatar made from their uploaded photo, and the call rings once the render is done or gives up. Setting `ANAM_IMPORT_VOICES=1` imports their voice clone into Anam, which stores the ElevenLabs API key there. Otherwise the rendered video speaks with the stock voice in `ANAM_VOICE_ID`. `ANAM_AVATAR_ID` is a shared fallback that only the account matching `ANAM_OWNER_EMAIL` can use. [`backend/scripts/setup-anam.mjs`](backend/scripts/setup-anam.mjs) creates that avatar and voice.

Run the checks with:

```sh
pnpm --dir backend test
pnpm --dir backend typecheck
```

## Build the Android app

Requires JDK 17 and the Android SDK (API 35). The app supports Android 8.0 (API 26) and newer. With `JAVA_HOME` and `ANDROID_HOME` set:

```sh
android/gradlew -p android testDebugUnitTest assembleDebug
adb install -r android/app/build/outputs/apk/debug/app-debug.apk
```

On Windows, use `android\gradlew.bat`. `install -r` keeps the signed-in session.

To receive calls while the app is closed, add `android/app/google-services.json` and configure FCM as described in [Android incoming call setup](docs/ANDROID-INCOMING-CALLS.md). The Firebase file is optional for local builds.

## Deploy

The Worker's bindings and domain are defined in [`backend/cloudflare.config.ts`](backend/cloudflare.config.ts). Apply new migrations before deploying:

```sh
pnpm --dir backend exec cf login
pnpm --dir backend exec wrangler d1 migrations apply hackyourmates-db --remote
pnpm --dir backend exec cf deploy --secrets-file .dev.vars
```

Check the secrets file first: the example contains a local `APP_BASE_URL` and a sender address that differ from the production values. See [AGENTS.md](AGENTS.md) for Cloudflare resources, emulator setup and demo history seeding.

## Run the pitch deck

```sh
node presentation/server.mjs
```

Open [http://localhost:4173](http://localhost:4173) in Chrome. It requires Node 18+ and `adb`; phone sound also needs `scrcpy`. Screen explanations update fastest with a current debug build of the app. On macOS, `presentation/setup.sh` checks everything and starts the deck. See the [deck README](presentation/README.md).

## Legacy Python prototype

The original email-only web app is kept for reference. It needs Python 3.12+ and no extra packages:

```sh
python3 -m hackyourmates
python3 -m unittest discover -v
```

Its configuration is in the [runbook](docs/RUNBOOK.md), which covers only this prototype.

## Known limits

- **Demo-grade sign-in:** email ownership is not verified, so the backend is not suitable for real users' data.
- **Delivery status in demo mode:** with `DEMO_MODE=1`, a failed email send is recorded as `local_simulated` instead of `failed`.
- **Email delivery:** on Workers Free, Cloudflare delivers only to verified addresses. `@tum.de` servers greylist its outbound IPs.
- Text-message and QR-code scams have lessons but cannot be launched as exercises. Exercises cannot be scheduled.
- The reporting code is visible in the exercise email.
- The app is Android only, and calls play one recording instead of responding.

## More documentation

- [Demo and pitch](docs/%20DEMO-PITCH.md)
- [UI direction](docs/UI-DIRECTION.md)
- [Android build progress](docs/ANDROID-BUILD-PROGRESS.md)
- [Glossary](GLOSSARY.md)
- [Agent guide](AGENTS.md)
