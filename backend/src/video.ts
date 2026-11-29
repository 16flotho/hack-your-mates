import type { Env } from "./types";

const SYNC_API_BASE_URL = "https://api.sync.so/v2";
const REPLICATE_API_BASE_URL = "https://api.replicate.com/v1";
const ANAM_API_BASE_URL = "https://api.anam.ai/v1";

export type LipSyncProvider = "none" | "sync" | "replicate" | "anam";

// Everything a provider might need to start a render. Each provider uses the
// subset it understands:
//   - sync / replicate: videoUrl + audioUrl (they fetch both from our backend)
//   - anam: script (it runs its own TTS against a pre-created avatar + voice)
export interface LipSyncJobInput {
  videoUrl?: string;
  audioUrl?: string;
  script?: string;
  // anam: per-user avatar / voice; default to ANAM_AVATAR_ID / ANAM_VOICE_ID.
  avatarId?: string;
  voiceId?: string;
  // Anam requires an Idempotency-Key per create; pass a stable id (e.g. callId).
  idempotencyKey?: string;
}

export type LipSyncCreateResult =
  | { ok: true; jobId: string; status: string }
  | { ok: false; error: string };

export type LipSyncStatusResult =
  | {
      ok: true;
      status: "PENDING" | "PROCESSING" | "COMPLETED" | "FAILED" | string;
      outputUrl?: string;
      error?: string;
    }
  | { ok: false; error: string };

export type VideoDownloadResult =
  | { ok: true; video: ArrayBuffer; contentType: string }
  | { ok: false; error: string };

// Lip-sync is off unless LIPSYNC_PROVIDER opts in: video calls then play the
// launcher's own face clip next to their cloned voice.
export function getLipSyncProvider(env: Env): LipSyncProvider {
  switch (env.LIPSYNC_PROVIDER?.trim().toLowerCase()) {
    case "sync":
      return "sync";
    case "replicate":
      return "replicate";
    case "anam":
      return "anam";
    default:
      return "none";
  }
}

// Anam renders one preconfigured avatar, so only the person it depicts may use it.
// Without ANAM_OWNER_EMAIL nobody can.
export function lipSyncAllowedFor(env: Env, launcherEmail: string): boolean {
  if (getLipSyncProvider(env) !== "anam") return true;
  const owner = env.ANAM_OWNER_EMAIL?.trim().toLowerCase();
  return Boolean(owner) && owner === launcherEmail.trim().toLowerCase();
}

// True when the selected provider has everything it needs to start a render.
// When false, callers skip lip-sync and fall back to the raw face clip.
export function lipSyncProviderConfigured(env: Env): boolean {
  switch (getLipSyncProvider(env)) {
    case "none":
      return false;
    case "replicate":
      return Boolean(
        env.REPLICATE_API_TOKEN?.trim() && env.REPLICATE_LIPSYNC_VERSION?.trim(),
      );
    case "anam":
      // Avatars and voices are per user (made from their photo and voice clone);
      // ANAM_AVATAR_ID / ANAM_VOICE_ID are only fallbacks.
      return Boolean(env.ANAM_API_KEY?.trim());
    default:
      return Boolean(env.SYNC_API_KEY?.trim());
  }
}

// True when the provider pulls the face clip + audio FROM our backend over HTTP,
// which means the backend must be publicly reachable and must hand out signed
// media URLs. Anam is the exception: it generates from a script + a pre-created
// avatar/voice and never fetches from us, so it needs neither a public URL nor
// signed media nor pre-rendered TTS audio.
export function lipSyncNeedsPublicMedia(env: Env): boolean {
  return getLipSyncProvider(env) !== "anam";
}

// Start a lip-sync render. Returns a job id to poll with getLipSyncJobStatus.
// The provider is chosen by LIPSYNC_PROVIDER.
export async function createLipSyncJob(
  env: Env,
  input: LipSyncJobInput,
): Promise<LipSyncCreateResult> {
  switch (getLipSyncProvider(env)) {
    case "none":
      return { ok: false, error: "Lip-sync is disabled" };
    case "replicate":
      return createReplicateJob(env, input);
    case "anam":
      return createAnamJob(env, input);
    default:
      return createSyncJob(env.SYNC_API_KEY, input);
  }
}

export async function getLipSyncJobStatus(
  env: Env,
  jobId: string,
): Promise<LipSyncStatusResult> {
  switch (getLipSyncProvider(env)) {
    case "none":
      return { ok: false, error: "Lip-sync is disabled" };
    case "replicate":
      return getReplicateJobStatus(env, jobId);
    case "anam":
      return getAnamJobStatus(env, jobId);
    default:
      return getSyncJobStatus(env.SYNC_API_KEY, jobId);
  }
}

export async function downloadVideoAsset(url: string): Promise<VideoDownloadResult> {
  try {
    const response = await fetch(url);
    if (!response.ok) {
      return {
        ok: false,
        error: `Failed to download generated video (${response.status})`,
      };
    }
    const video = await response.arrayBuffer();
    const contentType = response.headers.get("Content-Type") || "video/mp4";
    return { ok: true, video, contentType };
  } catch (err) {
    return {
      ok: false,
      error: `Video download error: ${err instanceof Error ? err.message : String(err)}`,
    };
  }
}

// ============================================================================
// Sync.so (https://sync.so) — lipsync-2 model. Fetches video + audio from us.
// ============================================================================

async function createSyncJob(
  apiKey: string | undefined,
  input: LipSyncJobInput,
): Promise<LipSyncCreateResult> {
  const key = apiKey?.trim();
  if (!key) {
    return { ok: false, error: "SYNC_API_KEY is not configured" };
  }
  const { videoUrl, audioUrl } = input;
  if (!videoUrl || !audioUrl) {
    return { ok: false, error: "sync provider requires videoUrl and audioUrl" };
  }

  try {
    const payload = {
      model: "lipsync-2",
      input: [
        { type: "video", url: videoUrl },
        { type: "audio", url: audioUrl },
      ],
      options: { sync_mode: "loop" },
    };

    const response = await fetch(`${SYNC_API_BASE_URL}/generate`, {
      method: "POST",
      headers: {
        "x-api-key": key,
        "Content-Type": "application/json",
      },
      body: JSON.stringify(payload),
    });

    if (!response.ok) {
      const detail = await response.text().catch(() => "");
      return {
        ok: false,
        error: `Sync.so generate failed (${response.status}): ${detail.slice(0, 200)}`,
      };
    }

    const data = (await response.json()) as { id?: string; status?: string };
    if (!data.id) {
      return { ok: false, error: "Sync.so response missing job id" };
    }
    return { ok: true, jobId: data.id, status: data.status ?? "PENDING" };
  } catch (err) {
    return {
      ok: false,
      error: `Sync.so request error: ${err instanceof Error ? err.message : String(err)}`,
    };
  }
}

async function getSyncJobStatus(
  apiKey: string | undefined,
  jobId: string,
): Promise<LipSyncStatusResult> {
  const key = apiKey?.trim();
  if (!key) {
    return { ok: false, error: "SYNC_API_KEY is not configured" };
  }
  if (!jobId.trim()) {
    return { ok: false, error: "jobId is empty" };
  }

  try {
    const response = await fetch(
      `${SYNC_API_BASE_URL}/generate/${encodeURIComponent(jobId)}`,
      { method: "GET", headers: { "x-api-key": key } },
    );

    if (!response.ok) {
      const detail = await response.text().catch(() => "");
      return {
        ok: false,
        error: `Sync.so status failed (${response.status}): ${detail.slice(0, 200)}`,
      };
    }

    const data = (await response.json()) as {
      status?: string;
      outputUrl?: string;
      error?: string;
    };
    return {
      ok: true,
      status: data.status ?? "PENDING",
      outputUrl: data.outputUrl,
      error: data.error,
    };
  } catch (err) {
    return {
      ok: false,
      error: `Sync.so status error: ${err instanceof Error ? err.message : String(err)}`,
    };
  }
}

// ============================================================================
// Replicate (https://replicate.com) — any lip-sync model, e.g. Wav2Lip or
// video-retalking. Pay-per-run, no weekly cap. Fetches video + audio from us.
// The model is pinned by REPLICATE_LIPSYNC_VERSION; its input field names
// default to Wav2Lip's (face / audio) and can be overridden for other models.
// ============================================================================

function replicateInputFields(env: Env): { videoField: string; audioField: string } {
  return {
    videoField: env.REPLICATE_VIDEO_FIELD?.trim() || "face",
    audioField: env.REPLICATE_AUDIO_FIELD?.trim() || "audio",
  };
}

// Replicate statuses: starting | processing | succeeded | failed | canceled.
function normalizeReplicateStatus(status: string | undefined): string {
  switch (status) {
    case "succeeded":
      return "COMPLETED";
    case "failed":
    case "canceled":
      return "FAILED";
    case "starting":
    case "processing":
      return "PROCESSING";
    default:
      return "PENDING";
  }
}

// Replicate model output can be a single URL string or an array of URLs.
function extractReplicateOutputUrl(output: unknown): string | undefined {
  if (typeof output === "string") return output;
  if (Array.isArray(output)) {
    for (let i = output.length - 1; i >= 0; i--) {
      if (typeof output[i] === "string") return output[i] as string;
    }
  }
  return undefined;
}

async function createReplicateJob(
  env: Env,
  input: LipSyncJobInput,
): Promise<LipSyncCreateResult> {
  const token = env.REPLICATE_API_TOKEN?.trim();
  const version = env.REPLICATE_LIPSYNC_VERSION?.trim();
  if (!token) {
    return { ok: false, error: "REPLICATE_API_TOKEN is not configured" };
  }
  if (!version) {
    return { ok: false, error: "REPLICATE_LIPSYNC_VERSION is not configured" };
  }
  const { videoUrl, audioUrl } = input;
  if (!videoUrl || !audioUrl) {
    return { ok: false, error: "replicate provider requires videoUrl and audioUrl" };
  }

  const { videoField, audioField } = replicateInputFields(env);

  try {
    const payload = {
      version,
      input: {
        [videoField]: videoUrl,
        [audioField]: audioUrl,
      },
    };

    const response = await fetch(`${REPLICATE_API_BASE_URL}/predictions`, {
      method: "POST",
      headers: {
        Authorization: `Bearer ${token}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify(payload),
    });

    if (!response.ok) {
      const detail = await response.text().catch(() => "");
      return {
        ok: false,
        error: `Replicate create failed (${response.status}): ${detail.slice(0, 200)}`,
      };
    }

    const data = (await response.json()) as { id?: string; status?: string };
    if (!data.id) {
      return { ok: false, error: "Replicate response missing prediction id" };
    }
    return {
      ok: true,
      jobId: data.id,
      status: normalizeReplicateStatus(data.status),
    };
  } catch (err) {
    return {
      ok: false,
      error: `Replicate request error: ${err instanceof Error ? err.message : String(err)}`,
    };
  }
}

async function getReplicateJobStatus(
  env: Env,
  jobId: string,
): Promise<LipSyncStatusResult> {
  const token = env.REPLICATE_API_TOKEN?.trim();
  if (!token) {
    return { ok: false, error: "REPLICATE_API_TOKEN is not configured" };
  }
  if (!jobId.trim()) {
    return { ok: false, error: "jobId is empty" };
  }

  try {
    const response = await fetch(
      `${REPLICATE_API_BASE_URL}/predictions/${encodeURIComponent(jobId)}`,
      { method: "GET", headers: { Authorization: `Bearer ${token}` } },
    );

    if (!response.ok) {
      const detail = await response.text().catch(() => "");
      return {
        ok: false,
        error: `Replicate status failed (${response.status}): ${detail.slice(0, 200)}`,
      };
    }

    const data = (await response.json()) as {
      status?: string;
      output?: unknown;
      error?: string | null;
    };
    return {
      ok: true,
      status: normalizeReplicateStatus(data.status),
      outputUrl: extractReplicateOutputUrl(data.output),
      error: data.error ?? undefined,
    };
  } catch (err) {
    return {
      ok: false,
      error: `Replicate status error: ${err instanceof Error ? err.message : String(err)}`,
    };
  }
}

// ============================================================================
// Anam (https://anam.ai) — batch avatar-video API. Unlike the others, anam
// renders from a TEXT SCRIPT against a pre-created avatar (ANAM_AVATAR_ID) and
// voice (ANAM_VOICE_ID), and does NOT fetch media from us. So it works even
// when the backend is not publicly reachable (local dev, no tunnel). The voice
// can be an imported ElevenLabs clone, so it can still sound like the user.
// Set up the avatar + voice once (see scripts/setup-anam.mjs) and put the ids
// in ANAM_AVATAR_ID / ANAM_VOICE_ID.
// ============================================================================

// Anam statuses: pending | running | finalizing | completed | failed | cancelled.
function normalizeAnamStatus(status: string | undefined): string {
  switch (status) {
    case "completed":
      return "COMPLETED";
    case "failed":
    case "cancelled":
      return "FAILED";
    case "pending":
    case "running":
    case "finalizing":
      return "PROCESSING";
    default:
      return "PENDING";
  }
}

async function createAnamJob(
  env: Env,
  input: LipSyncJobInput,
): Promise<LipSyncCreateResult> {
  const key = env.ANAM_API_KEY?.trim();
  const avatarId = input.avatarId?.trim() || env.ANAM_AVATAR_ID?.trim();
  const voiceId = input.voiceId?.trim() || env.ANAM_VOICE_ID?.trim();
  if (!key) {
    return { ok: false, error: "ANAM_API_KEY is not configured" };
  }
  if (!avatarId || !voiceId) {
    return {
      ok: false,
      error: "ANAM_AVATAR_ID and ANAM_VOICE_ID must be configured",
    };
  }
  const script = input.script?.trim();
  if (!script) {
    return { ok: false, error: "anam provider requires a script" };
  }

  try {
    const response = await fetch(`${ANAM_API_BASE_URL}/avatar-videos`, {
      method: "POST",
      headers: {
        Authorization: `Bearer ${key}`,
        "Content-Type": "application/json",
        // Anam requires an Idempotency-Key on every create.
        "Idempotency-Key": input.idempotencyKey?.trim() || crypto.randomUUID(),
      },
      // We download the MP4 right away, so Anam keeps it only briefly.
      body: JSON.stringify({ script, avatarId, voiceId, retentionSeconds: 3600 }),
    });

    if (!response.ok) {
      const detail = await response.text().catch(() => "");
      return {
        ok: false,
        error: `Anam create failed (${response.status}): ${detail.slice(0, 200)}`,
      };
    }

    const data = (await response.json()) as { id?: string; status?: string };
    if (!data.id) {
      return { ok: false, error: "Anam response missing avatar-video id" };
    }
    return {
      ok: true,
      jobId: data.id,
      status: normalizeAnamStatus(data.status),
    };
  } catch (err) {
    return {
      ok: false,
      error: `Anam request error: ${err instanceof Error ? err.message : String(err)}`,
    };
  }
}

async function getAnamJobStatus(
  env: Env,
  jobId: string,
): Promise<LipSyncStatusResult> {
  const key = env.ANAM_API_KEY?.trim();
  if (!key) {
    return { ok: false, error: "ANAM_API_KEY is not configured" };
  }
  if (!jobId.trim()) {
    return { ok: false, error: "jobId is empty" };
  }

  try {
    const response = await fetch(
      `${ANAM_API_BASE_URL}/avatar-videos/${encodeURIComponent(jobId)}`,
      { method: "GET", headers: { Authorization: `Bearer ${key}` } },
    );

    if (!response.ok) {
      const detail = await response.text().catch(() => "");
      return {
        ok: false,
        error: `Anam status failed (${response.status}): ${detail.slice(0, 200)}`,
      };
    }

    const data = (await response.json()) as {
      status?: string;
      content?: { url?: string; available?: boolean };
      failure?: { message?: string };
    };
    // Only expose the MP4 URL once anam marks it available (presigned, 1h TTL).
    const outputUrl =
      data.content?.available === true ? data.content?.url : undefined;
    return {
      ok: true,
      status: normalizeAnamStatus(data.status),
      outputUrl,
      error: data.failure?.message,
    };
  } catch (err) {
    return {
      ok: false,
      error: `Anam status error: ${err instanceof Error ? err.message : String(err)}`,
    };
  }
}

// ----------------------------------------------------------------------------
// Per-user Anam avatars and voices
// ----------------------------------------------------------------------------

export type AnamCreateResult = { ok: true; id: string } | { ok: false; error: string };

function anamKey(env: Env): string | null {
  return env.ANAM_API_KEY?.trim() || null;
}

// Anam display names must be 3-50 characters.
export function anamDisplayName(personName: string): string {
  const name = `HYM ${personName.trim() || "user"}`.slice(0, 50);
  return name.length >= 3 ? name : `${name}   `.slice(0, 3);
}

// Creates a custom avatar from a face photo. The avatar is usable once its
// preview video exists (see getAnamAvatarReady).
export async function createAnamAvatar(
  env: Env,
  photo: ArrayBuffer,
  mimeType: string,
  displayName: string,
): Promise<AnamCreateResult> {
  const key = anamKey(env);
  if (!key) return { ok: false, error: "ANAM_API_KEY is not configured" };
  if (photo.byteLength > 4.5 * 1024 * 1024) {
    return { ok: false, error: "Photo is larger than Anam's 4.5 MB limit" };
  }
  try {
    const ext = mimeType === "image/png" ? "png" : mimeType === "image/webp" ? "webp" : "jpg";
    const form = new FormData();
    form.append("displayName", displayName);
    form.append("imageFile", new Blob([photo], { type: mimeType }), `face.${ext}`);
    const response = await fetch(`${ANAM_API_BASE_URL}/avatars`, {
      method: "POST",
      headers: { Authorization: `Bearer ${key}` },
      body: form,
    });
    if (!response.ok) {
      const detail = await response.text().catch(() => "");
      return { ok: false, error: `Anam avatar create failed (${response.status}): ${detail.slice(0, 200)}` };
    }
    const data = (await response.json()) as { id?: string };
    return data.id ? { ok: true, id: data.id } : { ok: false, error: "Anam avatar response missing id" };
  } catch (err) {
    return { ok: false, error: `Anam avatar error: ${err instanceof Error ? err.message : String(err)}` };
  }
}

// Finds a custom avatar by display name, created at or after `since` (ms).
// Creating an avatar can outlast a Worker's background time, so its id may
// never come back to us; this recovers it.
export async function findAnamAvatarByName(
  env: Env,
  displayName: string,
  since: number,
): Promise<string | null> {
  const key = anamKey(env);
  if (!key) return null;
  try {
    const response = await fetch(`${ANAM_API_BASE_URL}/avatars?perPage=100`, {
      headers: { Authorization: `Bearer ${key}` },
    });
    if (!response.ok) return null;
    const data = (await response.json()) as {
      data?: Array<{ id?: string; displayName?: string; createdAt?: string }>;
    };
    const match = (data.data ?? []).find(
      (a) =>
        a.id &&
        a.displayName === displayName &&
        (!a.createdAt || Date.parse(a.createdAt) >= since - 5_000),
    );
    return match?.id ?? null;
  } catch {
    return null;
  }
}

export type AnamAvatarState =
  | { ok: true; ready: boolean }
  | { ok: false; gone: boolean; error: string };

// Anam has no status field: an avatar is ready once its videoUrl is set.
export async function getAnamAvatarReady(env: Env, avatarId: string): Promise<AnamAvatarState> {
  const key = anamKey(env);
  if (!key) return { ok: false, gone: false, error: "ANAM_API_KEY is not configured" };
  try {
    const response = await fetch(`${ANAM_API_BASE_URL}/avatars/${encodeURIComponent(avatarId)}`, {
      headers: { Authorization: `Bearer ${key}` },
    });
    if (!response.ok) {
      return {
        ok: false,
        gone: response.status === 404 || response.status === 410,
        error: `Anam avatar status failed (${response.status})`,
      };
    }
    const data = (await response.json()) as { videoUrl?: string | null };
    return { ok: true, ready: Boolean(data.videoUrl) };
  } catch (err) {
    return { ok: false, gone: false, error: `Anam avatar status error: ${err instanceof Error ? err.message : String(err)}` };
  }
}

// Hard delete: the face must not stay with Anam after the person removes it.
export async function deleteAnamAvatar(env: Env, avatarId: string): Promise<boolean> {
  const key = anamKey(env);
  if (!key) return false;
  try {
    const response = await fetch(
      `${ANAM_API_BASE_URL}/avatars/${encodeURIComponent(avatarId)}?hard=true`,
      { method: "DELETE", headers: { Authorization: `Bearer ${key}` } },
    );
    return response.ok || response.status === 404;
  } catch {
    return false;
  }
}

// Imports an ElevenLabs voice clone into Anam using our ElevenLabs key, so the
// rendered video speaks in the person's own voice. Synchronous (up to ~90 s).
export async function importAnamVoice(
  env: Env,
  elevenLabsVoiceId: string,
  displayName: string,
): Promise<AnamCreateResult> {
  const key = anamKey(env);
  const elevenKey = env.ELEVENLABS_API_KEY?.trim();
  if (!key) return { ok: false, error: "ANAM_API_KEY is not configured" };
  if (!elevenKey) return { ok: false, error: "ELEVENLABS_API_KEY is not configured" };
  try {
    const saved = await fetch(`${ANAM_API_BASE_URL}/voices/elevenlabs-key`, {
      method: "PUT",
      headers: { Authorization: `Bearer ${key}`, "Content-Type": "application/json" },
      body: JSON.stringify({ apiKey: elevenKey }),
    });
    if (!saved.ok) {
      const detail = await saved.text().catch(() => "");
      return { ok: false, error: `Anam ElevenLabs key save failed (${saved.status}): ${detail.slice(0, 200)}` };
    }
    const response = await fetch(`${ANAM_API_BASE_URL}/voice-imports`, {
      method: "POST",
      headers: { Authorization: `Bearer ${key}`, "Content-Type": "application/json" },
      body: JSON.stringify({
        provider: "ELEVENLABS",
        providerVoiceId: elevenLabsVoiceId,
        useOrganizationKey: true,
        displayName,
      }),
    });
    if (!response.ok) {
      const detail = await response.text().catch(() => "");
      return { ok: false, error: `Anam voice import failed (${response.status}): ${detail.slice(0, 200)}` };
    }
    const data = (await response.json()) as { id?: string };
    return data.id ? { ok: true, id: data.id } : { ok: false, error: "Anam voice import response missing id" };
  } catch (err) {
    return { ok: false, error: `Anam voice import error: ${err instanceof Error ? err.message : String(err)}` };
  }
}

export async function deleteAnamVoice(env: Env, voiceId: string): Promise<boolean> {
  const key = anamKey(env);
  if (!key) return false;
  try {
    const response = await fetch(`${ANAM_API_BASE_URL}/voices/${encodeURIComponent(voiceId)}`, {
      method: "DELETE",
      headers: { Authorization: `Bearer ${key}` },
    });
    return response.ok || response.status === 404;
  } catch {
    return false;
  }
}

export type AnamSessionTokenResult =
  | { ok: true; sessionToken: string }
  | { ok: false; error: string };

const ANAM_SESSION_TOKEN_TIMEOUT_MS = 5_000;

// Mints a short-lived WebRTC session token for real-time avatar streaming.
// Called only when the target answers the call, so missed/declined calls incur zero billing.
// Never logs sessionToken or ANAM_API_KEY.
export async function createAnamSessionToken(
  env: Env,
  input: { avatarId: string; voiceId: string; personaName?: string },
): Promise<AnamSessionTokenResult> {
  const key = anamKey(env);
  if (!key) return { ok: false, error: "ANAM_API_KEY is not configured" };

  const avatarId = input.avatarId.trim();
  const voiceId = input.voiceId.trim();
  if (!avatarId || !voiceId) {
    return { ok: false, error: "avatarId and voiceId are required" };
  }

  const personaName = (input.personaName?.trim() || "HYM Caller").slice(0, 60);

  try {
    const response = await fetch(`${ANAM_API_BASE_URL}/auth/session-token`, {
      method: "POST",
      headers: {
        Authorization: `Bearer ${key}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        personaConfig: {
          name: personaName,
          avatarId,
          voiceId,
          llmId: "CUSTOMER_CLIENT_V1",
        },
      }),
      signal: AbortSignal.timeout(ANAM_SESSION_TOKEN_TIMEOUT_MS),
    });

    if (!response.ok) {
      const detail = await response.text().catch(() => "");
      return {
        ok: false,
        error: `Anam session-token failed (${response.status}): ${detail.slice(0, 200)}`,
      };
    }

    const data = (await response.json()) as { sessionToken?: string };
    const sessionToken = data.sessionToken?.trim();
    if (!sessionToken) {
      return { ok: false, error: "Anam session-token response missing sessionToken" };
    }
    return { ok: true, sessionToken };
  } catch (err) {
    const message = err instanceof Error ? err.message : String(err);
    return { ok: false, error: `Anam session-token error: ${message}` };
  }
}
