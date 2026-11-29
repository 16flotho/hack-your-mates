// Per-user Anam avatars and voices.
//
// Each person's uploaded face photo becomes their own Anam avatar, and their
// ElevenLabs voice clone is imported into Anam, so a video call shows the
// launcher's own face speaking in their own voice. Both are created once, in
// the background, and reused for every call. A video call stays silent (does
// not ring) until both are ready and the render has finished.

import { getMedia } from "./media";
import type { AvatarCloneRow, Env, VoiceCloneRow } from "./types";
import {
  anamDisplayName,
  createAnamAvatar,
  createLipSyncJob,
  deleteAnamAvatar,
  deleteAnamVoice,
  findAnamAvatarByName,
  getAnamAvatarReady,
  getLipSyncProvider,
  importAnamVoice,
  lipSyncAllowedFor,
} from "./video";

export type BackgroundCtx = { waitUntil(promise: Promise<unknown>): void };

// A creation that never reported back (worker evicted mid-task) counts as failed.
const ANAM_SETUP_STALE_MS = 4 * 60_000;

type AnamPartStatus = "none" | "creating" | "ready" | "failed";

export type AnamDeliveryMode = "batch" | "realtime";

export function anamEnabled(env: Env): boolean {
  return getLipSyncProvider(env) === "anam" && Boolean(env.ANAM_API_KEY?.trim());
}

export function getAnamDeliveryMode(env: Env): AnamDeliveryMode {
  return env.ANAM_DELIVERY_MODE?.trim().toLowerCase() === "realtime" ? "realtime" : "batch";
}

export function anamRealtimeEnabled(env: Env): boolean {
  return anamEnabled(env) && getAnamDeliveryMode(env) === "realtime";
}

// Importing a person's ElevenLabs clone into Anam stores our ElevenLabs API key
// with Anam, so it is opt-in (ANAM_IMPORT_VOICES=1). Without it, renders use
// the stock ANAM_VOICE_ID.
export function anamVoiceImportEnabled(env: Env): boolean {
  return anamEnabled(env) && ["1", "true", "yes"].includes(env.ANAM_IMPORT_VOICES?.trim().toLowerCase() ?? "");
}

function runInBackground(ctx: BackgroundCtx | null, task: () => Promise<unknown>): Promise<void> {
  const guarded = task().then(
    () => undefined,
    (err) => console.error("[anam] background task failed:", err instanceof Error ? err.message : err),
  );
  if (ctx) {
    ctx.waitUntil(guarded);
    return Promise.resolve();
  }
  return guarded;
}

async function loadAvatarRow(env: Env, id: string): Promise<AvatarCloneRow | null> {
  return env.DB.prepare(
    `SELECT id, account_id, provider, sample_kv_key, mime_type, status, created_at, deleted_at,
            anam_avatar_id, anam_status, anam_updated_at
     FROM avatar_clones WHERE id = ?`,
  )
    .bind(id)
    .first<AvatarCloneRow>();
}

async function loadVoiceRow(env: Env, id: string): Promise<VoiceCloneRow | null> {
  return env.DB.prepare(
    `SELECT id, account_id, provider, voice_id, status, created_at, deleted_at,
            anam_voice_id, anam_voice_status, anam_updated_at
     FROM voice_clones WHERE id = ?`,
  )
    .bind(id)
    .first<VoiceCloneRow>();
}

// Unique per face photo, so a creation whose response we never saw can be found.
function avatarDisplayName(personName: string, avatarCloneId: string): string {
  return anamDisplayName(`${personName.trim().slice(0, 30)} ${avatarCloneId.slice(0, 8)}`);
}

// Makes sure this face photo has an Anam avatar: starts creating one if needed
// and reports where it stands. Never blocks on the creation itself.
export async function ensureAnamAvatar(
  env: Env,
  ctx: BackgroundCtx | null,
  personName: string,
  avatarCloneId: string,
): Promise<{ status: AnamPartStatus; avatarId: string | null }> {
  const row = await loadAvatarRow(env, avatarCloneId);
  if (!row || row.deleted_at !== null || !anamEnabled(env)) {
    return { status: "failed", avatarId: null };
  }
  const now = Date.now();
  const status = (row.anam_status ?? "none") as AnamPartStatus;

  if (status === "ready") return { status, avatarId: row.anam_avatar_id ?? null };
  if (status === "failed") return { status, avatarId: null };

  if (status === "creating") {
    if (!row.anam_avatar_id) {
      // Creation can take longer than a Worker may run in the background, so
      // the id may never have been stored. Look the avatar up by its name.
      const claimedAt = row.anam_updated_at ?? 0;
      const recovered =
        (await findAnamAvatarByName(env, avatarDisplayName(personName, row.id), claimedAt)) ??
        // Avatars created before names were unique.
        (await findAnamAvatarByName(env, anamDisplayName(personName), claimedAt));
      if (recovered) {
        const stored = await env.DB.prepare(
          "UPDATE avatar_clones SET anam_avatar_id = ? WHERE id = ? AND anam_avatar_id IS NULL",
        )
          .bind(recovered, row.id)
          .run();
        if (stored.meta.changes) return ensureAnamAvatar(env, ctx, personName, avatarCloneId);
      }
      if (now - claimedAt > ANAM_SETUP_STALE_MS) {
        await setAvatarStatus(env, row.id, "failed", null);
        return { status: "failed", avatarId: null };
      }
      return { status, avatarId: null };
    }
    const state = await getAnamAvatarReady(env, row.anam_avatar_id);
    if (state.ok && state.ready) {
      await setAvatarStatus(env, row.id, "ready", row.anam_avatar_id);
      return { status: "ready", avatarId: row.anam_avatar_id };
    }
    if (!state.ok && state.gone) {
      await setAvatarStatus(env, row.id, "failed", null);
      return { status: "failed", avatarId: null };
    }
    return { status, avatarId: row.anam_avatar_id };
  }

  // status "none": claim the creation so concurrent requests start it only once.
  const claimed = await env.DB.prepare(
    `UPDATE avatar_clones SET anam_status = 'creating', anam_updated_at = ?
     WHERE id = ? AND anam_status = 'none' AND deleted_at IS NULL`,
  )
    .bind(now, row.id)
    .run();
  if (!claimed.meta.changes) return { status: "creating", avatarId: null };

  await runInBackground(ctx, async () => {
    const photo = await getMedia(env.MEDIA_KV, row.sample_kv_key);
    if (!photo) {
      await setAvatarStatus(env, row.id, "failed", null);
      return;
    }
    const created = await createAnamAvatar(
      env,
      photo.data,
      row.mime_type,
      avatarDisplayName(personName, row.id),
    );
    if (!created.ok) {
      console.error(`[anam] avatar for ${row.id} failed: ${created.error}`);
      await setAvatarStatus(env, row.id, "failed", null);
      return;
    }
    // The face may have been deleted while Anam was creating it.
    const stored = await env.DB.prepare(
      `UPDATE avatar_clones SET anam_avatar_id = ?
       WHERE id = ? AND deleted_at IS NULL`,
    )
      .bind(created.id, row.id)
      .run();
    if (!stored.meta.changes) await deleteAnamAvatar(env, created.id);
  });
  return { status: "creating", avatarId: null };
}

async function setAvatarStatus(env: Env, id: string, status: AnamPartStatus, anamId: string | null) {
  await env.DB.prepare(
    "UPDATE avatar_clones SET anam_status = ?, anam_avatar_id = COALESCE(?, anam_avatar_id), anam_updated_at = ? WHERE id = ?",
  )
    .bind(status, anamId, Date.now(), id)
    .run();
}

// Makes sure this voice clone is imported into Anam. Same contract as above.
export async function ensureAnamVoice(
  env: Env,
  ctx: BackgroundCtx | null,
  personName: string,
  voiceCloneId: string,
): Promise<{ status: AnamPartStatus; voiceId: string | null }> {
  const row = await loadVoiceRow(env, voiceCloneId);
  if (
    !row ||
    row.deleted_at !== null ||
    row.status !== "ready" ||
    !row.voice_id ||
    !anamVoiceImportEnabled(env)
  ) {
    return { status: "failed", voiceId: null };
  }
  const now = Date.now();
  const status = (row.anam_voice_status ?? "none") as AnamPartStatus;

  if (status === "ready") return { status, voiceId: row.anam_voice_id ?? null };
  if (status === "failed") return { status, voiceId: null };
  if (status === "creating") {
    if (now - (row.anam_updated_at ?? 0) > ANAM_SETUP_STALE_MS) {
      await setVoiceStatus(env, row.id, "failed", null);
      return { status: "failed", voiceId: null };
    }
    return { status, voiceId: null };
  }
  // Only reached for "none".

  const claimed = await env.DB.prepare(
    `UPDATE voice_clones SET anam_voice_status = 'creating', anam_updated_at = ?
     WHERE id = ? AND anam_voice_status = 'none' AND deleted_at IS NULL`,
  )
    .bind(now, row.id)
    .run();
  if (!claimed.meta.changes) return { status: "creating", voiceId: null };

  await runInBackground(ctx, async () => {
    const imported = await importAnamVoice(env, row.voice_id, anamDisplayName(personName));
    if (!imported.ok) {
      console.error(`[anam] voice import for ${row.id} failed: ${imported.error}`);
      await setVoiceStatus(env, row.id, "failed", null);
      return;
    }
    const stored = await env.DB.prepare(
      `UPDATE voice_clones SET anam_voice_id = ?, anam_voice_status = 'ready', anam_updated_at = ?
       WHERE id = ? AND deleted_at IS NULL`,
    )
      .bind(imported.id, Date.now(), row.id)
      .run();
    if (!stored.meta.changes) await deleteAnamVoice(env, imported.id);
  });
  const after = await loadVoiceRow(env, row.id);
  return after?.anam_voice_status === "ready"
    ? { status: "ready", voiceId: after.anam_voice_id ?? null }
    : { status: "creating", voiceId: null };
}

async function setVoiceStatus(env: Env, id: string, status: AnamPartStatus, anamId: string | null) {
  await env.DB.prepare(
    "UPDATE voice_clones SET anam_voice_status = ?, anam_voice_id = COALESCE(?, anam_voice_id), anam_updated_at = ? WHERE id = ?",
  )
    .bind(status, anamId, Date.now(), id)
    .run();
}

export type AnamCredentialsResult =
  | { state: "ready"; avatarId: string; voiceId: string }
  | { state: "waiting" }
  | { state: "unavailable"; reason: string };

// Resolves the launcher's Anam avatarId and voiceId, triggering background
// creation if either is still "none". Shared by realtime and batch video paths.
export async function resolveAnamCredentials(
  env: Env,
  ctx: BackgroundCtx | null,
  launcher: { id: string; name: string; email: string },
): Promise<AnamCredentialsResult> {
  if (!anamEnabled(env)) return { state: "unavailable", reason: "anam not configured" };

  const avatarRow = await env.DB.prepare(
    `SELECT id FROM avatar_clones WHERE account_id = ? AND deleted_at IS NULL
     ORDER BY created_at DESC LIMIT 1`,
  )
    .bind(launcher.id)
    .first<{ id: string }>();
  const voiceRow = await env.DB.prepare(
    `SELECT id FROM voice_clones WHERE account_id = ? AND deleted_at IS NULL AND status = 'ready'
     ORDER BY created_at DESC LIMIT 1`,
  )
    .bind(launcher.id)
    .first<{ id: string }>();

  const avatar = avatarRow
    ? await ensureAnamAvatar(env, ctx, launcher.name, avatarRow.id)
    : { status: "failed" as const, avatarId: null };
  const voice = voiceRow
    ? await ensureAnamVoice(env, ctx, launcher.name, voiceRow.id)
    : { status: "failed" as const, voiceId: null };

  // The shared ANAM_AVATAR_ID depicts one person; only they may fall back to it.
  const sharedAvatar =
    env.ANAM_AVATAR_ID?.trim() && env.ANAM_OWNER_EMAIL?.trim() && lipSyncAllowedFor(env, launcher.email)
      ? env.ANAM_AVATAR_ID.trim()
      : null;
  const sharedVoice = env.ANAM_VOICE_ID?.trim() || null;

  if (avatar.status === "creating" || avatar.status === "none") return { state: "waiting" };
  if (voice.status === "creating" || voice.status === "none") return { state: "waiting" };

  const avatarId = avatar.status === "ready" ? avatar.avatarId : sharedAvatar;
  const voiceId = voice.status === "ready" ? voice.voiceId : sharedVoice;
  if (!avatarId) return { state: "unavailable", reason: "no Anam avatar for this launcher" };
  if (!voiceId) return { state: "unavailable", reason: "no Anam voice for this launcher" };

  return { state: "ready", avatarId, voiceId };
}

export type AnamJobAttempt =
  | { state: "started"; jobId: string }
  | { state: "waiting" }
  | { state: "unavailable"; reason: string };

// Tries to start the Anam render for one call. "waiting" means the launcher's
// avatar or voice is still being set up; the caller retries on the next poll.
export async function tryStartAnamJob(
  env: Env,
  ctx: BackgroundCtx | null,
  call: { id: string; script: string },
  launcher: { id: string; name: string; email: string },
): Promise<AnamJobAttempt> {
  const creds = await resolveAnamCredentials(env, ctx, launcher);
  if (creds.state !== "ready") return creds;

  const job = await createLipSyncJob(env, {
    script: call.script,
    avatarId: creds.avatarId,
    voiceId: creds.voiceId,
    idempotencyKey: call.id,
  });
  return job.ok ? { state: "started", jobId: job.jobId } : { state: "unavailable", reason: job.error };
}

// Removes the Anam copies of a face. Call before or after marking rows deleted.
export async function deleteAnamAvatarsFor(env: Env, anamAvatarIds: Array<string | null | undefined>) {
  for (const id of anamAvatarIds) {
    if (id) await deleteAnamAvatar(env, id);
  }
}

export async function deleteAnamVoicesFor(env: Env, anamVoiceIds: Array<string | null | undefined>) {
  for (const id of anamVoiceIds) {
    if (id) await deleteAnamVoice(env, id);
  }
}
