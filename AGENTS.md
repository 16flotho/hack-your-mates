# HackYourMates Agent Guide

## Agent skills

### Issue tracker

Issues live in GitHub Issues and are managed with `gh`. See `docs/agents/issue-tracker.md`.

### Domain docs

Single-context: root `GLOSSARY.md` and `docs/adr/`. See `docs/agents/domain.md`.

---

## Repository Layout

- `android/` — Native Kotlin + Jetpack Compose + Material 3 Android app (`com.hackyourmates.app`).
- `backend/` — Cloudflare Workers TypeScript + Hono API (`hackyourmates-backend`), deployed live at `https://fish.unexcellent.com`.
- `docs/` — Product pitch & specs (`docs/ DEMO-PITCH.md` — note leading space, `docs/UI-DIRECTION.md`, `docs/ANDROID-BUILD-PROGRESS.md`, `docs/RUNBOOK.md`).
- `hackyourmates/` — Legacy Python web prototype; keep untouched unless explicitly asked.
- `presentation/` — Pitch slide deck with live adb phone mirroring and on-screen explanations (`node presentation/server.mjs` → `http://localhost:4173`, see `presentation/README.md`).

---

## System Architecture & End-to-End Flow

The native Android app talks over HTTPS directly to the Cloudflare Worker at `https://fish.unexcellent.com` (`SessionStore.DEFAULT_BASE_URL`):

- **API & Auth (`backend/src/index.ts`)**: Token-authenticated REST API backed by Cloudflare D1 (`hackyourmates-db`).
- **Voice AI (`backend/src/elevenlabs.ts`)**: ElevenLabs REST API for:
  - Narrator TTS & phishing call audio (cached in Cloudflare KV under `tts-cache/` and `call-tts-cache/`),
  - Scribe STT (`scribe_v1`) for voice interview answers,
  - Instant Voice Clone (`/v1/voices/add`) after explicit user consent, and voice deletion (`DELETE /api/voice`).
- **LLM Simulation Engine (`backend/src/llm.ts`)**: Calls the Check24 HackaTUM Anthropic proxy (`https://llm.hackatum.check24.de/api/v1/proxy/anthropic/auto/v1/messages`, model `claude-haiku-5-5`) to generate tailored phishing emails, simulated voice call scripts, and debriefs.
- **Email Delivery (`backend/src/email.ts`)**: Sends phishing simulation emails via Cloudflare Email Service (`EMAIL` `send_email` binding) from `it-support@fish.unexcellent.com` (display name generated from the group description, fallback `IT Services`).
- **Deep Links & Web Fallbacks**: Phishing links (`/exercise/:token`) and group invites (`/join/:code`) open in the Android app via `hackyourmates://` or `https://fish.unexcellent.com/...` intents (`AndroidManifest.xml`), with Worker HTML/action endpoints backing browser clicks as well.

---

## Android App (`android/`)

### Tech Stack & Config (`android/app/build.gradle.kts`, `AndroidManifest.xml`)
- **Application ID / Namespace**: `com.hackyourmates.app`
- **SDK**: `minSdk = 26`, `compileSdk = 35`, `targetSdk = 35`, JVM target 17
- **Permissions**: `INTERNET`, `RECORD_AUDIO`, `VIBRATE`; `usesCleartextTraffic="true"` (allows `http://10.0.2.2:8787` when pointing at local `wrangler dev`).
- **Deep Links (`AndroidManifest.xml` & `data/DeepLinkParser.kt`)**:
  - `hackyourmates://join/{code}`, `hackyourmates://exercise/{token}`
  - `https://fish.unexcellent.com/join/*`, `https://fish.unexcellent.com/exercise/*`

### Key Source Map (`android/app/src/main/java/com/hackyourmates/app/`)
- `MainActivity.kt` — Single-activity entry point (`singleTop`), forwards deep-link intents.
- `data/`:
  - `ApiClient.kt` — OkHttp HTTP client & multipart audio upload helper.
  - `AudioHelper.kt` — Microphone recording & `MediaPlayer` playback for interview questions and incoming AI calls.
  - `DeepLinkParser.kt` — Parses invite codes and exercise tokens from intents.
  - `Models.kt` — `kotlinx.serialization` DTOs for auth, onboarding, groups, exercises, calls, and debriefs.
  - `SessionStore.kt` — `SharedPreferences` storage for bearer token, active account/group, and configurable `baseUrl` (defaults to `https://fish.unexcellent.com`).
- `ui/`:
  - `AppViewModel.kt` — App state, auth, onboarding interview, lesson progress, launch attack, report suspicious email, and background polling (`GET /api/calls/pending`) for simulated incoming voice calls.
  - `HackYourMatesNavGraph.kt` — Navigation & full-screen overlays (including `IncomingCallOverlay` and `ReportedEmailAnimationScreen`).
  - `components/SeaAnimations.kt` — Shared `FishOutcomeAnimationScreen` (`REPORTED` fish jumps over bobber with straight line; `PHISHED` fish bites hook and gets pulled up; water level at 2/3 height; Continue button revealed only after animation completes).
  - `components/SecurityDeskComponents.kt`, `components/Icons.kt`, `ui/theme/` — "Friendly security desk" Design System components.
  - `screens/` — `AuthHomeScreen.kt`, `JoinScreen.kt`, `ConsentScreen.kt`, `VoiceInterviewScreen.kt`, `MainTabsScreen.kt`, `PlanScreen.kt`, `AttackScreen.kt`, `BitesScreen.kt`, `LessonScreen.kt`, `IncomingCallOverlay.kt`, `PhishedDebriefScreen.kt`.
- `app/src/test/java/com/hackyourmates/app/` — Unit tests (`BitesFormattingTest.kt`, `DebriefStateTest.kt`, `ModelsSerializationTest.kt`).

### Build, Test & Install Commands
`android/local.properties` is gitignored, so always pass `JAVA_HOME` (JDK 17) and `ANDROID_HOME` when running Gradle on macOS:

```sh
# Run JUnit unit tests and build debug APK
JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home \
ANDROID_HOME=/opt/homebrew/share/android-commandlinetools \
android/gradlew -p android testDebugUnitTest assembleDebug --no-daemon

# Install onto a running emulator/device WITHOUT wiping signed-in session (-r preserves app data)
ANDROID_HOME=/opt/homebrew/share/android-commandlinetools \
$ANDROID_HOME/platform-tools/adb -s <serial> install -r android/app/build/outputs/apk/debug/app-debug.apk

# Launch app
$ANDROID_HOME/platform-tools/adb -s <serial> shell am start -n com.hackyourmates.app/.MainActivity
```

> **Session safety**: Do **not** run `adb shell pm clear com.hackyourmates.app` on active demo emulators unless you intentionally want to wipe the signed-in session and SharedPreferences.

---

## Android Emulator Setup

### Required System Image & AVD Spec
- **OS / API Level**: Android 15 (API 35) with Google APIs
  - Apple Silicon (`arm64`): `system-images;android-35;google_apis;arm64-v8a`
  - Intel / x86_64: `system-images;android-35;google_apis;x86_64`
- **Device Profile**: `pixel_7` (1080×2400, 420dpi)
- **Important AVD config**: `hw.keyboard=yes` so desktop typing works cleanly in forms and email/PIN fields; launch with `-gpu host` for smooth Compose Canvas animations.

### Dual-Phone Demo Setup
For demos where an attacker sends a simulated email/voice call from Phone 1 and Phone 2 receives the incoming AI call or phishing link live, run two AVDs side by side:
- `hym_pixel_api35` (usually `emulator-5554`) — e.g., Marius
- `hym_pixel_api35_phone2` (usually `emulator-5556`) — e.g., Jonas (demo owner, `jonashitter@gmail.com`)

```sh
# Check available AVDs & running devices
ANDROID_HOME=/opt/homebrew/share/android-commandlinetools
$ANDROID_HOME/cmdline-tools/latest/bin/avdmanager list avd
$ANDROID_HOME/platform-tools/adb devices

# Boot an emulator (add -no-snapshot-load for a fresh cold boot)
$ANDROID_HOME/emulator/emulator -avd hym_pixel_api35 -gpu host &
$ANDROID_HOME/emulator/emulator -avd hym_pixel_api35_phone2 -gpu host &
```

When multiple devices are attached, always pass `-s emulator-5554` or `-s emulator-5556` to `adb`.

---

## Cloudflare Workers Backend (`backend/`)

### Production Cloudflare Resources
- **Worker Name**: `hackyourmates-backend`
- **Custom Domain / Base URL**: `https://fish.unexcellent.com`
- **Cloudflare Account ID**: `1b656205ab6ad6920588f2b70b067015`
- **Zone**: `unexcellent.com` (`e6c38ea42bc12942e07ad60a1e2916ea`)
- **D1 Database**: `hackyourmates-db` (`4bdcf02a-f7e1-4a5f-bd4d-9ff1c7ca93d2`, migration `backend/migrations/0001_init.sql`)
- **KV Namespace**: `hackyourmates-media` (`9da3a6600d0241db976a7fed9148400b`, binding `MEDIA_KV`)
- **Email Service Sending Subdomain**: `fish.unexcellent.com` (`EMAIL` binding, sender `it-support@fish.unexcellent.com`)
- **Config files**: `backend/cloudflare.config.ts` (for `cf deploy`), `backend/wrangler.jsonc` (for `wrangler dev` & D1 migrations)

### Backend Source & API Map (`backend/src/`)
- `index.ts` — Hono router & handlers:
  - Public/Deep-link: `GET /api/health`, `GET /.well-known/assetlinks.json`, `GET /join/:code`, `GET /exercise/:token`
  - Auth & Invites: `POST /api/auth/login`, `GET /api/invites/:code`, `POST /api/join/:code`, `GET /api/me`
  - Onboarding & Voice: `POST /api/onboarding/consent`, `DELETE /api/voice`, `GET /api/onboarding/interview/questions`, `GET /api/tts`, `POST /api/onboarding/interview/answer`, `POST /api/onboarding/interview/finish`
  - Training & Groups: `GET /api/learn`, `POST /api/learn/:slug/complete`, `GET /api/practice`, `POST /api/groups`, `POST /api/groups/join`
  - Exercises, Calls & Debriefs: `POST /api/exercises`, `GET /api/results/:exerciseId/live`, `GET /api/calls/pending`, `POST /api/calls/:id/answer`, `POST /api/calls/:id/decline`, `GET /api/calls/:id/audio`, `GET /api/exercise/:token`, `POST /api/exercise/:token/reveal`, `POST /api/exercise/:token/flag`, `POST /api/reports`
  - Demo utilities: `POST /api/demo/reset` (requires `DEMO_RESET_SECRET`)
- `llm.ts` — Check24 Anthropic proxy integration (`claude-haiku-5-5`).
- `elevenlabs.ts` — Voice cloning, STT (`scribe_v1`), TTS, and voice deletion.
- `email.ts` — Cloudflare Email Service sender + HTML/text phishing templates.
- `media.ts` — KV cache helpers (`MEDIA_KV`).
- `lessons.ts` — Training micro-lesson catalog.
- `demo.ts` — Demo reset / seed helpers.
- `prepared-calls.ts` — Pre-renders the Uni crew call to the demo owner (Jonas): once a member has a face photo, ready voice clone and voice + face consent, the script, cloned audio and Anam video are generated in the background (cron, upload/consent/clone triggers, launcher polling) and reused at launch so the call rings immediately. Table `prepared_calls` (migration `0007_prepared_calls.sql`); discarded on face/voice deletion or consent withdrawal.
- `crypto.ts`, `types.ts` — Auth tokens/hashing & TypeScript environment bindings.

### Local Development & Testing
1. Install dependencies: `pnpm --dir backend install`
2. Create local secrets file (gitignored): copy `backend/.dev.vars.example` to `backend/.dev.vars` and populate:
   - `LLM_API_KEY`
   - `ELEVENLABS_API_KEY`
   - `DEMO_RESET_SECRET`
3. Run tests, typecheck, or local dev server:
   ```sh
   pnpm --dir backend test       # Vitest suite (backend/test/api.test.ts)
   pnpm --dir backend typecheck  # tsc --noEmit
   pnpm --dir backend dev        # wrangler dev on 0.0.0.0:8787 (reachable from Android emulator at http://10.0.2.2:8787)
   ```

### Interacting with Cloudflare & Deploying
Always use `pnpm --dir backend exec ...` so project-pinned `cf` (`1.0.0-rc.2`) and `wrangler` (`4.10.0`) are used.

```sh
# 1. Authenticate (each teammate uses their invited Cloudflare account)
pnpm --dir backend exec cf login

# 2. Deploy Worker + bindings + secrets to https://fish.unexcellent.com (preferred: uses backend/cloudflare.config.ts)
pnpm --dir backend exec cf deploy --secrets-file .dev.vars

# 3. Query remote D1 database (note: `cf d1 query` does NOT take `--remote`; SQL goes in `--sql`).
#    If your login sees several Cloudflare accounts, set CLOUDFLARE_ACCOUNT_ID first.
export CLOUDFLARE_ACCOUNT_ID=1b656205ab6ad6920588f2b70b067015
pnpm --dir backend exec cf d1 query 4bdcf02a-f7e1-4a5f-bd4d-9ff1c7ca93d2 --sql "SELECT id, name, email FROM accounts;"

# 4. Apply new D1 migrations remotely (if migrations/ is updated)
pnpm --dir backend exec wrangler d1 migrations apply hackyourmates-db --remote

# 5. Live Worker logs
pnpm --dir backend exec wrangler tail hackyourmates-backend
```

### Seeding Demo Attack History
`backend/scripts/seed-demo-history.mjs` fills the `Uni crew` group with five past attacks (12 days ago up to yesterday, newest one by Jonas to all three friends) so the Practice tab's latest-attack graph, attack log, and ranking XP look lived-in. It only writes a D1 batch file, which you then apply; all rows use `seed-` ids and the batch replaces earlier seed rows. Re-run it after `POST /api/demo/reset` or before a demo to keep timestamps fresh.

```sh
node backend/scripts/seed-demo-history.mjs            # prints expected ranking + batch file path
pnpm --dir backend exec cf d1 query 4bdcf02a-f7e1-4a5f-bd4d-9ff1c7ca93d2 --batch @"$TMPDIR/hym-seed-batch.json"

node backend/scripts/seed-demo-history.mjs --remove   # batch that deletes only the seed rows
pnpm --dir backend exec cf d1 query 4bdcf02a-f7e1-4a5f-bd4d-9ff1c7ca93d2 --batch @"$TMPDIR/hym-seed-remove.json"
```

### Cloudflare Operational Caveats
- **No `cf email` CLI subcommand**: `cf` (`1.0.0-rc.2`) does not expose Email Sending / Email Routing commands. Manage verified destination addresses or inspect `emailSendingAdaptive` delivery logs via the Cloudflare Dashboard or Cloudflare REST / GraphQL API (`/graphql`).
- **Email Service `verified_only` mode**: While on Workers Free, Cloudflare Email Sending only delivers to destination addresses that have been added and verified via Cloudflare's consent email in Email Routing.
- **Avoid `@tum.de` for live demos**: TUM's LRZ mail servers (`450 4.7.1 Client host rejected: Greylisted for 4 minutes`) greylist Cloudflare's rotating outbound IPs; use a verified `@gmail.com` or similar fast-delivering inbox for live demos.

---

## Guardrails

- **Secrets**: Never commit `backend/.dev.vars` or `.env`, and never print secret values in docs or logs.
- **Production Demo State**: Never call `POST /api/demo/reset` against `https://fish.unexcellent.com` unless explicitly asked (it resets demo accounts/state and breaks live cloned-voice sessions).
- **Git**: Do not stage (`git add`), commit (`git commit`), or push (`git push`) unless explicitly asked.
