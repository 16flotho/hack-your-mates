// WebRTC player for real-time Anam video calls, loaded by AnamWebRtcCallView
// (IncomingCallOverlay.kt) inside a WebView. Rebuild after editing:
//   pnpm --dir android/anam-player install && pnpm --dir android/anam-player build
import { createClient, AnamEvent } from "@anam-ai/js-sdk";

// If no frame has rendered this long after SESSION_READY, speak anyway so a slow
// decoder costs the opening frames, not the opening words.
const TALK_FALLBACK_MS = 1_500;
const DIAG_INTERVAL_MS = 1_000;
const DIAG_MAX_TICKS = 10;

let client = null;
let stopped = false;
let speechCompleteSent = false;
let fallbackTimer = null;
let eosTimer = null;
let talkFallbackTimer = null;
let diagTimer = null;
// Last RTCPeerConnection the SDK created, captured so we can log the negotiated codec.
let lastPeerConnection = null;

function videoEl() {
  return document.getElementById("avatar-video");
}

// SDK ClientErrors carry the HTTP status and Anam's actual reason in details.cause
// (e.g. "Avatar with id … does not exist"); the message alone is often just
// "Unknown error when starting session".
function describeError(err) {
  if (!err) return "unknown error";
  if (!err.name && !err.message) return String(err);
  let text = `${err.name || "Error"}: ${err.message || ""}`;
  if (err.statusCode) text += ` [HTTP ${err.statusCode}]`;
  if (err.details?.cause) text += ` (${err.details.cause})`;
  return text;
}

function cleanupTimers() {
  for (const t of [fallbackTimer, eosTimer, talkFallbackTimer]) {
    if (t !== null) clearTimeout(t);
  }
  fallbackTimer = eosTimer = talkFallbackTimer = null;
  if (diagTimer !== null) {
    clearInterval(diagTimer);
    diagTimer = null;
  }
}

function finishSpeech(reason) {
  if (speechCompleteSent || stopped) return;
  speechCompleteSent = true;
  console.log("[AnamPlayer] finishSpeech:", reason);
  window.stopAnamCall().finally(() => {
    window.AndroidBridge?.onSpeechComplete(String(reason || "done"));
  });
}

function startEndOfSpeechTimer(script, maxDurationSec) {
  if (fallbackTimer !== null) clearTimeout(fallbackTimer);
  const words = String(script || "")
    .trim()
    .split(/\s+/)
    .filter(Boolean).length;
  const capMs = Math.max(10_000, (Number(maxDurationSec) || 45) * 1000);
  // Word-count duration estimate + buffer, capped by maxDurationSec.
  // Deliberately avoids WebAudio createMediaStreamSource(), which stalls
  // WebRTC <video> playback in Android Chromium WebView.
  const estMs = Math.min(capMs, Math.max(6_000, Math.round((words / 2.3) * 1000) + 3_500));
  console.log("[AnamPlayer] duration timer armed:", estMs, "ms for", words, "words");
  fallbackTimer = setTimeout(() => finishSpeech("duration-fallback"), estMs);
}

// Captures the RTCPeerConnection the SDK creates (via its addTransceiver calls) so we
// can log the negotiated codec. Anam only sends H.264; it ignores VP8 preferences.
function capturePeerConnection() {
  const proto = window.RTCPeerConnection?.prototype;
  if (!proto || proto.__hymPatched) return;
  proto.__hymPatched = true;
  const original = proto.addTransceiver;
  proto.addTransceiver = function (...args) {
    lastPeerConnection = this;
    return original.apply(this, args);
  };
}

async function logVideoCodec() {
  try {
    const stats = await lastPeerConnection?.getStats();
    if (!stats) return;
    let codecId = null;
    stats.forEach((r) => {
      if (r.type === "inbound-rtp" && r.kind === "video") codecId = r.codecId;
    });
    const codec = codecId ? stats.get(codecId) : null;
    console.log("[AnamPlayer] video codec:", codec?.mimeType ?? "unknown");
  } catch (err) {
    console.warn("[AnamPlayer] getStats failed:", describeError(err));
  }
}

// Stream resolution vs. on-screen box: tells a CSS problem (box != viewport) apart
// from a decoder problem (box fills the viewport but the picture does not).
function logGeometry(video, label) {
  const r = video.getBoundingClientRect();
  console.log(
    "[AnamPlayer] geometry",
    label,
    JSON.stringify({
      stream: `${video.videoWidth}x${video.videoHeight}`,
      box: `${Math.round(r.left)},${Math.round(r.top)} ${Math.round(r.width)}x${Math.round(r.height)}`,
      viewport: `${window.innerWidth}x${window.innerHeight}`,
      dpr: window.devicePixelRatio,
    }),
  );
}

// The SDK assigns srcObject itself and relies on the autoplay attribute. Calling
// play() before that (e.g. in VIDEO_STREAM_STARTED, which fires first) always
// rejects, so only nudge playback once metadata for the stream has loaded.
function ensurePlaying(video) {
  if (stopped || !video.paused) return;
  video.play().catch((err) => {
    if (stopped) return;
    console.warn("[AnamPlayer] video.play() rejected:", describeError(err));
    if (err?.name !== "NotAllowedError" || video.muted) return;
    // Autoplay policy blocked unmuted playback: start muted (always allowed),
    // then unmute once frames are flowing.
    video.muted = true;
    video
      .play()
      .then(() => {
        console.log("[AnamPlayer] playing muted; unmuting");
        video.muted = false;
      })
      .catch((e) => console.warn("[AnamPlayer] muted play() rejected:", describeError(e)));
  });
}

// Logs the <video> state each second until the first frame renders, so a stalled
// call shows whether it is paused, starved of data or not decoding.
function startDiagnostics(video) {
  let ticks = 0;
  diagTimer = setInterval(() => {
    ticks += 1;
    const tracks = video.srcObject?.getTracks?.() ?? [];
    console.log(
      "[AnamPlayer] diag",
      JSON.stringify({
        paused: video.paused,
        readyState: video.readyState,
        size: `${video.videoWidth}x${video.videoHeight}`,
        currentTime: Number(video.currentTime.toFixed(2)),
        muted: video.muted,
        tracks: tracks.map((t) => `${t.kind}:${t.readyState}${t.muted ? ":muted" : ""}`),
      }),
    );
    if (ticks >= DIAG_MAX_TICKS && diagTimer !== null) {
      clearInterval(diagTimer);
      diagTimer = null;
    }
  }, DIAG_INTERVAL_MS);
}

window.startAnamCall = async function (payloadJson) {
  let payload;
  try {
    payload = typeof payloadJson === "string" ? JSON.parse(payloadJson) : payloadJson;
  } catch (err) {
    window.AndroidBridge?.onStreamError("Invalid payload JSON");
    return;
  }

  const sessionToken = payload?.sessionToken;
  capturePeerConnection();
  const script = payload?.script || "";
  const maxDurationSec = payload?.maxDurationSec || 45;

  if (!sessionToken) {
    window.AndroidBridge?.onStreamError("Missing sessionToken");
    return;
  }
  const video = videoEl();
  if (!video) {
    window.AndroidBridge?.onStreamError("Missing #avatar-video element");
    return;
  }

  stopped = false;
  speechCompleteSent = false;

  let talkSent = false;
  let firstFrameSeen = false;

  const triggerTalk = async (source) => {
    if (talkSent || stopped || !client) return;
    talkSent = true;
    if (talkFallbackTimer !== null) {
      clearTimeout(talkFallbackTimer);
      talkFallbackTimer = null;
    }
    console.log("[AnamPlayer] sending talk() via", source);
    try {
      await client.talk(script);
      if (stopped) return;
      window.AndroidBridge?.onTalkDispatched();
      startEndOfSpeechTimer(script, maxDurationSec);
    } catch (err) {
      if (!stopped) {
        cleanupTimers();
        window.AndroidBridge?.onStreamError(describeError(err));
      }
    }
  };

  const onFirstFrame = (source) => {
    if (firstFrameSeen || stopped) return;
    firstFrameSeen = true;
    if (diagTimer !== null) {
      clearInterval(diagTimer);
      diagTimer = null;
    }
    console.log("[AnamPlayer] first frame via", source);
    logGeometry(video, "first-frame");
    logVideoCodec();
    window.AndroidBridge?.onVideoPlayStarted();
    triggerTalk(source);
  };

  video.addEventListener("loadedmetadata", () => {
    console.log("[AnamPlayer] loadedmetadata", `${video.videoWidth}x${video.videoHeight}`);
    ensurePlaying(video);
  });
  // Fires when the stream resolution changes mid-call (Anam adapts to bandwidth).
  video.addEventListener("resize", () => {
    if (!stopped) logGeometry(video, "resize");
  });
  video.addEventListener("playing", () => onFirstFrame("video.playing"), { once: true });
  video.addEventListener("pause", () => {
    if (!stopped) console.warn("[AnamPlayer] <video> paused unexpectedly");
  });
  video.addEventListener("error", () => {
    console.warn("[AnamPlayer] <video> error:", describeError(video.error));
  });

  try {
    console.log("[AnamPlayer] createClient");
    client = createClient(sessionToken, { disableInputAudio: true });

    client.addListener(AnamEvent.VIDEO_STREAM_STARTED, () => {
      console.log("[AnamPlayer] VIDEO_STREAM_STARTED");
      if (!stopped && diagTimer === null) startDiagnostics(video);
    });

    client.addListener(AnamEvent.SESSION_READY, () => {
      console.log("[AnamPlayer] SESSION_READY");
      if (stopped || talkSent) return;
      talkFallbackTimer = setTimeout(() => triggerTalk("talk-fallback"), TALK_FALLBACK_MS);
    });

    client.addListener(AnamEvent.VIDEO_PLAY_STARTED, () => onFirstFrame("VIDEO_PLAY_STARTED"));

    client.addListener(AnamEvent.MESSAGE_STREAM_EVENT_RECEIVED, (ev) => {
      if (stopped || speechCompleteSent) return;
      if (ev && ev.endOfSpeech && ev.role === "persona") {
        console.log("[AnamPlayer] persona endOfSpeech received");
        if (eosTimer !== null) clearTimeout(eosTimer);
        eosTimer = setTimeout(() => finishSpeech("anam-eos"), 1_800);
      }
    });

    client.addListener(AnamEvent.CONNECTION_CLOSED, (code, details) => {
      console.log("[AnamPlayer] CONNECTION_CLOSED:", code, details);
      if (!stopped && !speechCompleteSent) {
        cleanupTimers();
        window.AndroidBridge?.onStreamClosed(String(code ?? ""), String(details ?? ""));
      }
    });

    await client.streamToVideoElement("avatar-video");
    console.log("[AnamPlayer] streamToVideoElement resolved");
  } catch (err) {
    console.error("[AnamPlayer] start error:", describeError(err));
    if (!stopped) {
      cleanupTimers();
      window.AndroidBridge?.onStreamError(describeError(err));
    }
  }
};

window.stopAnamCall = async function () {
  if (stopped) return;
  stopped = true;
  cleanupTimers();
  const active = client;
  client = null;
  try {
    await active?.stopStreaming();
    console.log("[AnamPlayer] stopStreaming done");
  } catch (err) {
    console.warn("[AnamPlayer] stopStreaming failed:", describeError(err));
  }
  const video = videoEl();
  if (video) {
    try {
      video.pause();
      video.srcObject = null;
    } catch (_) {}
  }
};

window.setMutedOutput = function (muted) {
  const video = videoEl();
  if (video) video.muted = Boolean(muted);
};
