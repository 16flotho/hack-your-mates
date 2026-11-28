#!/usr/bin/env node
// One-time setup for the anam lip-sync provider.
//
// Creates a custom avatar from a face image and resolves a voiceId, then prints
// the ANAM_AVATAR_ID / ANAM_VOICE_ID to put in backend/.dev.vars (plus
// LIPSYNC_PROVIDER=anam and ANAM_API_KEY). Anam renders avatar videos from a
// text script, so once these are set, lip-sync works even against a local
// (non-public) backend — no tunnel or deploy needed.
//
// Requires Node 18+ (global fetch / FormData / Blob).
//
// Usage (PowerShell):
//   $env:ANAM_API_KEY="<key>"
//   node scripts/setup-anam.mjs --image C:\path\to\face.jpg
//
// Voice selection (pick one):
//   (default)                      -> first male stock voice from GET /v1/voices
//   --eleven-voice <id>            -> import a PUBLIC ElevenLabs library voice
//   --eleven-voice <id> --own-key  -> import YOUR ElevenLabs clone; also needs
//                                     $env:ELEVENLABS_API_KEY (saved to anam first)
//
// Other flags:
//   --name "<displayName>"   avatar display name (3-50 chars; default "HYM Avatar")
//   --avatar <id>            skip avatar creation, reuse this avatar id

const BASE = "https://api.anam.ai/v1";

function arg(flag, fallback = undefined) {
  const i = process.argv.indexOf(flag);
  return i >= 0 && i + 1 < process.argv.length ? process.argv[i + 1] : fallback;
}
function has(flag) {
  return process.argv.includes(flag);
}

const API_KEY = process.env.ANAM_API_KEY?.trim();
if (!API_KEY) {
  console.error("ERROR: set ANAM_API_KEY in your environment first.");
  process.exit(1);
}
const AUTH = { Authorization: `Bearer ${API_KEY}` };

function mimeFor(path) {
  const p = path.toLowerCase();
  if (p.endsWith(".png")) return "image/png";
  if (p.endsWith(".webp")) return "image/webp";
  return "image/jpeg";
}

async function readJson(res) {
  const text = await res.text();
  try {
    return { ok: res.ok, status: res.status, data: text ? JSON.parse(text) : null };
  } catch {
    return { ok: res.ok, status: res.status, data: text };
  }
}

async function createAvatar(imagePath, displayName) {
  const { readFile } = await import("node:fs/promises");
  const { basename } = await import("node:path");
  const buf = await readFile(imagePath);
  if (buf.byteLength > 4.5 * 1024 * 1024) {
    throw new Error(`image is ${(buf.byteLength / 1e6).toFixed(1)}MB; anam max is 4.5MB`);
  }
  const form = new FormData();
  form.append("displayName", displayName);
  form.append("imageFile", new Blob([buf], { type: mimeFor(imagePath) }), basename(imagePath));

  console.log(`Creating avatar "${displayName}" from ${imagePath} ...`);
  const res = await readJson(
    await fetch(`${BASE}/avatars`, { method: "POST", headers: AUTH, body: form }),
  );
  if (!res.ok) {
    throw new Error(`create avatar failed (${res.status}): ${JSON.stringify(res.data).slice(0, 300)}`);
  }
  const id = res.data?.id;
  if (!id) throw new Error(`create avatar: no id in response: ${JSON.stringify(res.data).slice(0, 300)}`);
  return id;
}

// A 201 avatar is not proof of readiness; its preview (videoUrl) generates
// async. Poll until videoUrl is non-null before using it in avatar-videos.
async function waitAvatarReady(avatarId, timeoutMs = 180_000) {
  const start = Date.now();
  process.stdout.write("Waiting for avatar to be ready");
  while (Date.now() - start < timeoutMs) {
    const res = await readJson(await fetch(`${BASE}/avatars/${avatarId}`, { headers: AUTH }));
    if (res.ok && res.data?.videoUrl) {
      process.stdout.write(" ready.\n");
      return true;
    }
    process.stdout.write(".");
    await new Promise((r) => setTimeout(r, 4000));
  }
  process.stdout.write("\n");
  console.warn("WARN: avatar videoUrl still null after timeout; it may still work. Proceeding.");
  return false;
}

async function saveElevenKey() {
  const key = process.env.ELEVENLABS_API_KEY?.trim();
  if (!key) throw new Error("--own-key needs ELEVENLABS_API_KEY in your environment.");
  console.log("Saving your ElevenLabs key to anam ...");
  const res = await readJson(
    await fetch(`${BASE}/voices/elevenlabs-key`, {
      method: "PUT",
      headers: { ...AUTH, "Content-Type": "application/json" },
      body: JSON.stringify({ apiKey: key }),
    }),
  );
  if (!res.ok) {
    throw new Error(`save ElevenLabs key failed (${res.status}): ${JSON.stringify(res.data).slice(0, 200)}`);
  }
}

async function importElevenVoice(providerVoiceId, useOrganizationKey) {
  if (useOrganizationKey) await saveElevenKey();
  console.log(`Importing ElevenLabs voice ${providerVoiceId} (may take ~1 min) ...`);
  const res = await readJson(
    await fetch(`${BASE}/voice-imports`, {
      method: "POST",
      headers: { ...AUTH, "Content-Type": "application/json" },
      body: JSON.stringify({
        provider: "ELEVENLABS",
        providerVoiceId,
        ...(useOrganizationKey ? { useOrganizationKey: true } : {}),
      }),
    }),
  );
  if (!res.ok) {
    throw new Error(`voice import failed (${res.status}): ${JSON.stringify(res.data).slice(0, 300)}`);
  }
  const id = res.data?.id;
  if (!id) throw new Error(`voice import: no id in response: ${JSON.stringify(res.data).slice(0, 200)}`);
  return id;
}

async function firstMaleStockVoice() {
  console.log("Listing male voices from anam ...");
  const res = await readJson(
    await fetch(`${BASE}/voices?gender=male&perPage=100`, { headers: AUTH }),
  );
  if (!res.ok) throw new Error(`list voices failed (${res.status})`);
  const voices = Array.isArray(res.data?.data) ? res.data.data : [];
  if (voices.length === 0) {
    throw new Error(
      "no male voices available on this account. Re-run with --eleven-voice <id> to import one.",
    );
  }
  // Prefer a stock voice (createdByOrganizationId null), else any male voice.
  const pick = voices.find((v) => v.createdByOrganizationId == null) ?? voices[0];
  console.log(`Using voice "${pick.displayName}" (${pick.id}).`);
  return pick.id;
}

async function main() {
  const displayName = arg("--name", "HYM Avatar");
  const imagePath = arg("--image");
  const reuseAvatar = arg("--avatar");
  const elevenVoice = arg("--eleven-voice");
  const ownKey = has("--own-key");

  let avatarId = reuseAvatar;
  if (!avatarId) {
    if (!imagePath) {
      console.error("ERROR: pass --image <path to face.jpg> (or --avatar <id> to reuse one).");
      process.exit(1);
    }
    avatarId = await createAvatar(imagePath, displayName);
    await waitAvatarReady(avatarId);
  }

  const voiceId = elevenVoice
    ? await importElevenVoice(elevenVoice, ownKey)
    : await firstMaleStockVoice();

  console.log("\n==================  anam setup complete  ==================");
  console.log("Add these to backend/.dev.vars (and set the API key):\n");
  console.log(`LIPSYNC_PROVIDER="anam"`);
  console.log(`ANAM_API_KEY="<your anam key>"`);
  console.log(`ANAM_AVATAR_ID="${avatarId}"`);
  console.log(`ANAM_VOICE_ID="${voiceId}"`);
  console.log("\nThen restart `wrangler dev` and launch a video call.");
  console.log("==========================================================");
}

main().catch((err) => {
  console.error("\nSetup failed:", err.message);
  process.exit(1);
});
