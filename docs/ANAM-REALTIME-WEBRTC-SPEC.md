# Anam Real-Time WebRTC Video Calls — Technical Spec

## 1. Problem & Goal

Video phishing calls currently use Anam's asynchronous batch MP4 endpoint (`POST /v1/avatar-videos` in `backend/src/video.ts`). Because the backend must wait for full TTS + diffusion rendering + MP4 encoding + download before ringing the target, launching a live video call takes **45–60+ seconds** (requiring the demo-only pre-render workaround in `backend/src/prepared-calls.ts`).

**Goal:** Replace batch MP4 rendering with **Anam Real-Time WebRTC streaming** so any user with an onboarded face photo and cloned voice can launch a tailored video call to any group member and have it **ring immediately** and start streaming video within **~1.5–2 seconds of answering**.

### Non-Goals
- Two-way conversational AI back-and-forth (the phishing call remains a scripted one-way monologue; the target's microphone is not captured).
- Replacing ElevenLabs voice cloning or Anam's per-user avatar creation (`POST /v1/avatars` and `POST /v1/voice-imports` stay unchanged).
- Removing the audio-only call path (kept as automatic fallback when WebRTC or avatar setup fails).

---

## 2. Why This Works With What We Already Have

In `backend/src/anam.ts`, onboarding already creates and caches:
1. `avatar_clones.anam_avatar_id` — per-user photo avatar built once via `POST /v1/avatars`.
2. `voice_clones.anam_voice_id` — per-user ElevenLabs clone imported once via `POST /v1/voice-imports`.

Anam's real-time WebRTC API accepts those **exact same `avatarId` and `voiceId`** when minting a short-lived session token (`POST /v1/auth/session-token`). Setting `llmId: "CUSTOMER_CLIENT_V1"` disables Anam's built-in LLM so the avatar only speaks the script we push from the client via `anamClient.talk(script)`.

> **Why `CUSTOMER_CLIENT_V1` + `talk(script)` instead of Audio Passthrough?**
> Audio Passthrough requires streaming raw PCM chunks from ElevenLabs into Anam over a live socket, which adds Worker/client complexity and latency. Because we already import each user's ElevenLabs voice into Anam (`anam_voice_id`), `talk(script)` lets Anam synthesize and lip-sync directly in one hop. Audio Passthrough can be revisited later only if we drop `ANAM_IMPORT_VOICES=1`.

---

## 3. End-to-End Architecture

```mermaid
sequenceDiagram
    participant Attacker as Attacker Phone
    participant Worker as Cloudflare Worker (backend)
    participant Anam as Anam API (api.anam.ai)
    participant Target as Target Phone (Android)
    participant WV as Android WebView (@anam-ai/js-sdk)

    Attacker->>Worker: POST /api/exercises (channel=video)
    Worker->>Worker: Generate call script (LLM) + fallback TTS (optional/async)
    Worker->>Worker: Insert calls row (call_type='video', video_status='realtime')
    Worker-->>Target: FCM push / GET /api/calls/pending (rings immediately!)

    Target->>Worker: POST /api/calls/:id/answer (target taps Accept)
    Worker->>Anam: POST /v1/auth/session-token (avatarId, voiceId, llmId=CUSTOMER_CLIENT_V1)
    Anam-->>Worker: { sessionToken } (1h TTL, not billed until WebRTC connects)
    Worker-->>Target: { status: "answered", realtime: { provider: "anam", sessionToken, script } }

    Target->>WV: Mount AnamWebRtcCallView(sessionToken, script)
    WV->>Anam: WebRTC connect via streamToVideoElement("avatar-video")
    Anam-->>WV: VIDEO_PLAY_STARTED (~1.4s TTFF)
    WV-->>Target: JS Bridge -> onVideoPlayStarted() (hide "Connecting...", start timer)
    WV->>Anam: anamClient.talk(script)
    Anam-->>WV: Real-time 25fps lip-synced video + cloned voice audio

    alt Speech finishes OR target taps Hang Up OR 45s watchdog fires
        Target->>WV: stopStreaming()
        WV->>Anam: Close WebRTC PeerConnection (billing stops immediately)
        Target->>Target: Transition IncomingCallOverlay -> ENDED -> close
    end
```

### Key Cost & Latency Invariants
1. **Ring immediately:** `POST /api/exercises` no longer waits for video generation. Calls ring as soon as the LLM script is ready (~1–2s).
2. **Zero cost for missed/declined calls:** Anam bills per second of active WebRTC session. We **never** mint a session token or open a WebRTC connection while ringing — only after the target taps **Accept** (`POST /api/calls/:id/answer`).
3. **Hard teardown on exit:** Every exit path (speech finished, user hangup, back button, activity backgrounded, error, or 45s safety watchdog) **must** call `anamClient.stopStreaming()` and destroy the `WebView` so idle sessions never leak Anam minutes.

---

## 4. Backend Specification (`backend/`)

### 4.1 Environment & Feature Flag
Add an optional env var to `backend/src/types.ts` and `backend/wrangler.jsonc`:
- `ANAM_DELIVERY_MODE`: `"realtime"` | `"batch"` (default `"batch"` until Android client ships, then flip to `"realtime"`).
- Existing `ANAM_API_KEY`, `ANAM_AVATAR_ID`, `ANAM_VOICE_ID`, and `ANAM_IMPORT_VOICES=1` remain unchanged.

### 4.2 Database Changes (D1 Migration)
Create `backend/migrations/0008_calls_realtime.sql`:
```sql
ALTER TABLE calls ADD COLUMN anam_avatar_id TEXT;
ALTER TABLE calls ADD COLUMN anam_voice_id TEXT;
```
- When creating a real-time video call, snapshot the launcher's resolved `anam_avatar_id` and `anam_voice_id` onto the `calls` row. This guarantees the answer endpoint doesn't break or race if the launcher changes their photo/voice mid-ring, and avoids an extra join on `answer`.
- `calls.video_status` gains a new value: `"realtime"` (alongside existing `"none" | "generating" | "ready" | "failed"`).

### 4.3 Anam Session Token Helper (`backend/src/video.ts`)
Add `createAnamSessionToken(env, { avatarId, voiceId, personaName })`:
```ts
POST https://api.anam.ai/v1/auth/session-token
Authorization: Bearer <ANAM_API_KEY>
Content-Type: application/json

{
  "personaConfig": {
    "name": "HYM Caller",
    "avatarId": "<anam_avatar_id>",
    "voiceId": "<anam_voice_id>",
    "llmId": "CUSTOMER_CLIENT_V1"
  }
}
```
- Returns `{ ok: true, sessionToken: string }` or `{ ok: false, error: string }`.
- Never log `sessionToken` or `ANAM_API_KEY`.
- Enforce a short fetch timeout (e.g., `5000ms` via `AbortSignal.timeout`) so `POST /api/calls/:id/answer` never hangs if Anam has an outage; on failure, return `realtime: null` so the client falls back cleanly to audio-only playback.

### 4.4 API Endpoint Changes (`backend/src/index.ts`)

#### `POST /api/exercises` (when launching a video call)
When `ANAM_DELIVERY_MODE === "realtime"` and `anamEnabled(env)`:
1. Resolve launcher's `anam_avatar_id` (via `ensureAnamAvatar`) and `anam_voice_id` (via `ensureAnamVoice`, falling back to `ANAM_VOICE_ID` if voice import is disabled).
2. **If both are `"ready"`:**
   - Insert `calls` row with `call_type = 'video'`, `video_status = 'realtime'`, `anam_avatar_id`, `anam_voice_id`.
   - Still synthesize (or lazily serve) the ElevenLabs fallback audio (`audio_r2_key`) in the background (`ctx.waitUntil`) so if WebRTC fails on the recipient's network, the phone has an instant audio fallback.
   - Trigger FCM push immediately — **no batch render job is started**.
3. **If avatar is still `"creating"` or `"failed"`:**
   - Do **not** block the call for 60s. Fall back to `call_type = 'audio'` (cloned ElevenLabs voice) and kick off `ensureAnamAvatar` in the background for future calls.

#### `GET /api/calls/pending`
Update the pending call projection (`backend/src/index.ts#L3040-L3060`):
- `callType`: `"video"` when `call.call_type === "video" && (call.video_status === "realtime" || Boolean(call.video_kv_key))`.
- Add `deliveryMode`: `"realtime" | "mp4" | "audio"` so Android knows before answering whether to expect a WebRTC session or an MP4 download.
- Note: `video_status = 'realtime'` calls are **immediately ringable** (they are not excluded by the `video_status = 'generating'` filter).

#### `POST /api/calls/:id/answer`
When `call.call_type === "video" && call.video_status === "realtime" && call.anam_avatar_id && call.anam_voice_id`:
1. Call `createAnamSessionToken(c.env, { avatarId: call.anam_avatar_id, voiceId: call.anam_voice_id, personaName: call.caller_name })`.
2. Include `realtime` in the JSON response:
```json
{
  "ok": true,
  "id": "...",
  "status": "answered",
  "call": {
    "id": "...",
    "status": "answered",
    "answeredAt": 1730000000000,
    "callerName": "Marius",
    "script": "Hey Jonas, quick favor...",
    "hasAudio": true,
    "audioUrl": "/api/calls/.../audio",
    "realtime": {
      "provider": "anam",
      "sessionToken": "<ephemeral-token>",
      "maxDurationSec": 45
    }
  }
}
```
3. If `createAnamSessionToken` fails, still mark the call `"answered"` and return `realtime: null` (Android automatically falls back to `audioUrl`).

### 4.5 Impact on `backend/src/prepared-calls.ts`
- When `ANAM_DELIVERY_MODE === "realtime"`, `prepared-calls.ts` no longer needs to pre-render batch MP4s. Onboarding already triggers `ensureAnamAvatar` + `ensureAnamVoice` in the background when a user uploads a photo or finishes voice cloning.
- Keep `prepared-calls.ts` intact while `batch` mode exists as a fallback; gate it behind `ANAM_DELIVERY_MODE === "batch"`.

---

## 5. Android Specification (`android/`)

### 5.1 Why a Bundled WebView (and Not Native WebRTC)
Anam's official client SDK is `@anam-ai/js-sdk` (WebRTC signaling + data channel protocol are encapsulated inside the JS SDK). Re-implementing Anam's proprietary signaling in Kotlin WebRTC is brittle and breaks whenever Anam updates its protocol.

Instead, we embed a single **offline-bundled HTML + JS player** inside `android/app/src/main/assets/anam-player/` and load it via AndroidX **`WebViewAssetLoader`** at a virtual HTTPS origin (`https://appassets.androidplatform.net/assets/anam-player/index.html`).

**Why `WebViewAssetLoader` + bundled JS matters:**
- Chromium `WebView` restricts WebRTC APIs on insecure `file://` origins; `https://appassets.androidplatform.net` is treated as a secure HTTPS origin.
- Bundling `@anam-ai/js-sdk` into a local ES bundle (e.g., via `esbuild` during build or checked-in minified bundle) eliminates CDN latency and flakiness during live demos.

### 5.2 Dependencies & Manifest
- Add `androidx.webkit:webkit` (for `WebViewAssetLoader`) to `android/app/build.gradle.kts`.
- Add `<uses-permission android:name="android.permission.MODIFY_AUDIO_SETTINGS" />` to `AndroidManifest.xml` (for speakerphone / communication audio routing). `INTERNET` is already declared.

### 5.3 Bundled WebView Player (`anam-player/index.html` + `player.js`)
Minimal full-bleed dark viewport with a single `<video id="avatar-video" autoplay playsinline style="width:100vw;height:100vh;object-fit:cover;"></video>`:

```js
import { createClient, AnamEvent } from "@anam-ai/js-sdk";

let client = null;
let stopped = false;

window.startAnamCall = async function (sessionToken, script) {
  stopped = false;
  client = createClient(sessionToken, {
    disableInputAudio: true, // One-way call: no mic capture or permission prompt
  });

  client.addListener(AnamEvent.VIDEO_PLAY_STARTED, () => {
    window.AndroidBridge?.onVideoPlayStarted();
  });

  client.addListener(AnamEvent.CONNECTION_CLOSED, (code, details) => {
    if (!stopped) {
      window.AndroidBridge?.onStreamClosed(String(code ?? ""), String(details ?? ""));
    }
  });

  try {
    await client.streamToVideoElement("avatar-video");
    if (stopped) return;
    await client.talk(script);
    // See Section 6.2 for end-of-speech detection
    window.AndroidBridge?.onTalkDispatched();
  } catch (err) {
    window.AndroidBridge?.onStreamError(err?.message || String(err));
  }
};

window.stopAnamCall = async function () {
  if (stopped) return;
  stopped = true;
  try {
    await client?.stopStreaming();
  } catch (_) {}
  client = null;
};

window.setMutedOutput = function (muted) {
  const v = document.getElementById("avatar-video");
  if (v) v.muted = Boolean(muted);
};
```

### 5.4 Kotlin Models & State (`Models.kt`, `AppViewModel.kt`)
1. Add DTO in `Models.kt`:
   ```kotlin
   @Serializable
   data class RealtimeCallSession(
       val provider: String,
       val sessionToken: String,
       val maxDurationSec: Int = 45,
   )
   ```
   Add `val realtime: RealtimeCallSession? = null` to the answered call DTO, and `val deliveryMode: String = "audio"` to `PendingCall`.
2. Update `IncomingCallUiState`:
   - Add `val realtimeSession: RealtimeCallSession? = null`
   - Keep `val connected: Boolean` — for realtime calls, `connected` starts `false` (showing `"Connecting…"`) and flips to `true` when `AndroidBridge.onVideoPlayStarted()` fires.
3. Flow on **Accept** (`AppViewModel.acceptIncomingCall()`):
   - Call `POST /api/calls/:id/answer`.
   - If `response.call.realtime != null`:
     - Set `phase = PLAYING`, `connected = false`, `realtimeSession = response.call.realtime`.
     - Start a **5-second connection timeout** coroutine: if `connected` is still `false` after 5s, tear down the WebView and fall back to playing `audioUrl` via `AudioHelper`.
     - Start a **`maxDurationSec` (45s) hard watchdog**: forces hangup + `stopAnamCall()` if speech-end detection never triggers.
   - Else if `videoUrl != null`: existing MP4 download & playback path.
   - Else: existing `audioUrl` playback path.

### 5.5 UI Component (`IncomingCallOverlay.kt`)
- Keep the exact existing full-screen dialer chrome (caller name, timer, gradient scrim, speaker/mute/hangup controls).
- Render `AnamWebRtcCallView` behind the gradient scrim when `phase == PLAYING && callState.realtimeSession != null`:
  - `WebView` settings: `javaScriptEnabled = true`, `domStorageEnabled = true`, `mediaPlaybackRequiresUserGesture = false`, `setBackgroundColor(Color.TRANSPARENT)`.
  - `WebViewClient` intercepts `https://appassets.androidplatform.net/...` via `WebViewAssetLoader`.
  - `WebChromeClient.onPermissionRequest`: deny audio/video capture requests explicitly (since `disableInputAudio: true`, none should be needed).
  - Pass `sessionToken` and `script` safely via JSON-encoded string (never raw string interpolation) once `onPageFinished` fires.
  - On `DisposableEffect.onDispose` and on `onHangUp`: evaluate `window.stopAnamCall()`, remove JS interface, call `webView.onPause()` and `webView.destroy()`.
- Wire the existing `speaker` toggle to `AudioManager` (`MODE_IN_COMMUNICATION`, `isSpeakerphoneOn = speaker`), restoring `MODE_NORMAL` on dispose.

---

## 6. Critical Edge Cases & Mitigations

### 6.1 End-of-Speech Detection (Non-Obvious Gotcha!)
`await anamClient.talk(script)` resolves when the talk command is accepted/queued, **not necessarily when the last syllable finishes playing over WebRTC**. If you immediately call `stopStreaming()` right after `await client.talk(script)`, you will cut off the avatar mid-sentence.

**Mitigation (two-layer detection):**
1. **Primary (Web Audio silence detector on the `<video>` audio track):** Attach a `WebAudio` `AnalyserNode` (or `RTCPeerConnection` / `video.captureStream()` audio level monitor) inside `player.js` once `talk()` starts. Wait until audio energy rises above silence (speech started), then trigger `AndroidBridge.onSpeechComplete()` after **1.5s of continuous silence** following speech.
2. **Secondary (duration fallback):** Estimate speech duration from script word count (`max(6s, wordCount / 2.3 + 3s)`), capped by `maxDurationSec` (45s). If the analyser doesn't fire (e.g., WebView audio track quirk), end cleanly at the estimated duration + buffer.

### 6.2 Network / Firewall Failures (e.g., Campus Wi-Fi / eduroam)
WebRTC UDP/TURN can be blocked or slow on restricted networks.
- **5-second TTFF fallback:** If `VIDEO_PLAY_STARTED` doesn't fire within 5s of accepting, call `stopAnamCall()`, clear `realtimeSession`, and immediately play the pre-generated ElevenLabs `audioUrl` with the standard audio-call avatar UI. The target still gets a convincing cloned-voice call instead of a stuck `"Connecting…"` screen.

### 6.3 Anam Concurrency & Quota Limits
Anam's self-serve plans cap **simultaneous active sessions**:
- **Free (\$0/mo):** 1 concurrent session, 30 min/mo, 3-min max/session.
- **Starter (\$12/mo):** 1 concurrent session, 50 min/mo, \$0.16/min overage.
- **Explorer (\$49/mo):** 3 concurrent sessions, 250 min/mo, \$0.14/min overage.

**Implication:** If a group launches an attack to 3 targets at once and all 3 answer simultaneously on Free/Starter, sessions #2 and #3 will get a concurrency error from Anam.
- **Short-term (demo):** Explorer (\$49/mo, 3 concurrent) or Starter (\$12/mo, 1 concurrent for 1-on-1 live demos).
- **Defense in code:** Any `429` / concurrency rejection from `POST /v1/auth/session-token` or `CONNECTION_CLOSED` automatically triggers the audio-only fallback (§6.2).

### 6.4 Emulator Audio/Video Quirks
Android emulators (`hym_pixel_api35`) can exhibit WebRTC hardware-decoder glitches or WebView GPU issues if launched without `-gpu host`. Always test with `-gpu host` and verify on at least one physical Android device before flipping `ANAM_DELIVERY_MODE=realtime` in production.

---

## 7. Rollout & Verification Plan

### Phase 1: Backend Session Token Endpoint (Behind Flag)
- Apply `0008_calls_realtime.sql` locally and add `createAnamSessionToken` + unit tests in `backend/test/api.test.ts` (mocking Anam `200`, `400`, `429`, and timeout).
- Verify `POST /api/calls/:id/answer` returns `realtime.sessionToken` when `ANAM_DELIVERY_MODE=realtime` and returns `realtime: null` gracefully when Anam fails.

### Phase 2: Android Bundled WebView Player
- Build and bundle `@anam-ai/js-sdk` into `android/app/src/main/assets/anam-player/`.
- Implement `AnamWebRtcCallView` and wire into `IncomingCallOverlay.kt` + `AppViewModel.kt`.
- Verify unit tests pass (`./gradlew testDebugUnitTest assembleDebug`).

### Phase 3: End-to-End Smoke Tests (Dual-Emulator + Physical Device)
1. **Happy path (latency check):** Launch video attack from Phone 1 → Phone 2 rings within **<3s** → tap Accept → measure time from Accept to first visible speaking frame (target: **<2.5s**).
2. **End-of-speech cleanup:** Let caller finish speaking → verify call transitions cleanly to `Call ended` without cutting off the last words, and confirm Anam dashboard shows the session closed (no lingering billing).
3. **Decline / Missed call billing check:** Launch video attack → decline or let expire → confirm **0 Anam sessions** were created.
4. **Mid-call hangup & backgrounding:** Accept call → press red Hang Up (and separately test Home button / Back button) → verify audio stops immediately and WebRTC connection closes.
5. **Fallback test:** Break `ANAM_API_KEY` or block WebRTC → accept call → verify phone seamlessly falls back to cloned-voice audio within 5s instead of hanging on `"Connecting…"`.
