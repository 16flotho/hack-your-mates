# HackYourMates — Native Android App & Cloudflare Worker Progress

> **Live Backend URL:** `https://fish.unexcellent.com`
> **Source of Truth:** [DEMO-PITCH.md](file:///Users/marius/git/hack-your-mates/docs/%20DEMO-PITCH.md) & [UI-DIRECTION.md](file:///Users/marius/git/hack-your-mates/docs/UI-DIRECTION.md)
> **Design Language:** Friendly Security Desk (`hackyourmates/static/app.css`)
> **Voice Provider:** ElevenLabs (TTS, Scribe STT, Instant Voice Cloning)
> **Email Provider:** Cloudflare Email Service (`send_email` binding on `fish.unexcellent.com`)
> **LLM Provider:** Check24 HackaTUM Anthropic Proxy (`claude-haiku-5-5`)

---

## Architecture Overview

```text
┌────────────────────────────────────────┐       HTTPS / JSON + Audio        ┌──────────────────────────────────────────┐
│  Native Android App (android/)         │ ◄───────────────────────────────► │  Cloudflare Worker (fish.unexcellent.com)│
│  Kotlin + Jetpack Compose + Material 3 │                                   │  TypeScript + Hono                       │
│  - Security Desk UI + Sea Animations   │   Deep links:                     │  - D1 SQLite (hackyourmates-db)          │
│  - MediaRecorder / MediaPlayer         │   hackyourmates://join/{code}     │  - KV Storage (hackyourmates-media)      │
│  - 2s Polling (Incoming Call & Bites)  │   hackyourmates://exercise/{tok}  │  - Cloudflare send_email binding         │
└────────────────────────────────────────┘                                   │  - ElevenLabs REST (TTS/STT/Clone)       │
                                                                             │  - Anthropic Proxy (claude-haiku-5-5)    │
                                                                             └──────────────────────────────────────────┘
```

The existing Python prototype in [hackyourmates/](file:///Users/marius/git/hack-your-mates/hackyourmates) remains untouched.

---

## Cloudflare Deployment & Domain Setup

- **R2 vs KV**: Cloudflare R2 returned `403 code 10042 ("Please enable R2 through the Cloudflare Dashboard")` because R2 requires billing/card activation. Migrated audio storage to **free-tier Cloudflare KV** (`MEDIA_KV`, namespace `hackyourmates-media`, ID `9da3a6600d0241db976a7fed9148400b`) via [media.ts](file:///Users/marius/git/hack-your-mates/backend/src/media.ts) — no credit card required.
- **D1 Database**: `hackyourmates-db` (`4bdcf02a-f7e1-4a5f-bd4d-9ff1c7ca93d2`) with [0001_init.sql](file:///Users/marius/git/hack-your-mates/backend/migrations/0001_init.sql) applied remotely.
- **Domain Rules (`unexcellent.com`)**: Updated dynamic redirect ruleset (`84a5c398bc184e7ca06911d670b7c494`, rule `0659496769794468aa0bf391b544743f`) to exclude `fish.unexcellent.com` from the `lmu.de` redirect, and bound custom domain `fish.unexcellent.com` to `hackyourmates-backend`.
- **Cloudflare Email Sending**: Onboarded `fish.unexcellent.com` (`7e784135dee446cc992cf75fbdf308dc`) with SPF, DKIM, DMARC, and MX records (`status: "ready"`). Note: account `email/sending/limits` reports `recipient_mode: "verified_only"` (`mariusdkm@gmail.com` is already verified in Email Routing destination addresses; add any extra real recipient emails there or request production access in Dashboard if emailing external addresses).
- **Secrets**: Uploaded `LLM_API_KEY`, `ELEVENLABS_API_KEY`, and `DEMO_RESET_SECRET` from gitignored `backend/.dev.vars` via `cf deploy --secrets-file .dev.vars`.

---

## Milestone Checklist

- [x] **Android Toolchain & Emulator**: `openjdk@17`, `gradle` 9.9.3, `android-commandlinetools`, Android 35 SDK, AVD `hym_pixel_api35`.
- [x] **Cloudflare Worker (`backend/`)**: Built, migrated R2 -> KV, deployed to `https://fish.unexcellent.com` via [cloudflare.config.ts](file:///Users/marius/git/hack-your-mates/backend/cloudflare.config.ts).
- [x] **Native Android App (`android/`)**: Built Compose UI + deep links (`https://fish.unexcellent.com/join/*`, `https://fish.unexcellent.com/exercise/*`, `hackyourmates://*`) pointing to `https://fish.unexcellent.com` via [SessionStore.kt](file:///Users/marius/git/hack-your-mates/android/app/src/main/java/com/hackyourmates/app/data/SessionStore.kt).
- [x] **Code & Spec Review + Fixes**: Resolved all Critical and key High/Medium issues across backend and Android.
- [x] **Live Verification & Laptop Trial Launch**: Deployed & smoke-tested `https://fish.unexcellent.com`, rebuilt APK, and launched HackYourMates on the visible `hym_pixel_api35` emulator window.

---

## Verification Log

| Check | Result | Notes |
| --- | --- | --- |
| `pnpm --dir backend exec tsc --noEmit` | Pass (0 errors) | After KV migration |
| `pnpm --dir backend test` | Pass (6/6 tests) | After KV migration |
| `pnpm --dir backend exec cf deploy --secrets-file .dev.vars` | Pass | Version `088811f1-9e48-4002-8ac5-fc9163318dcb` live on `fish.unexcellent.com` |
| `https://fish.unexcellent.com/api/health` | `200 OK` | Confirmed live Worker (no `lmu.de` redirect) |
| `https://fish.unexcellent.com/join/UNICREW` & `/api/invites/UNICREW` | `200 OK` | OG tags + `Uni crew` metadata |
| Live `https://fish.unexcellent.com/api/tts` | `200 OK` (`24284` bytes MP3) | Live ElevenLabs TTS |
| Live `https://fish.unexcellent.com/api/onboarding/interview/finish` | `200 OK` | Live `claude-haiku-5-5` context extraction |
| `android/gradlew -p android testDebugUnitTest assembleDebug --no-daemon` | Pass (10/10 tests, `BUILD SUCCESSFUL`) | Built APK targeting `https://fish.unexcellent.com` |
| Live GUI Emulator (`hym_pixel_api35`) | Running | Installed APK, `RECORD_AUDIO` granted, `MainActivity` launched with 0 `AndroidRuntime` errors |
