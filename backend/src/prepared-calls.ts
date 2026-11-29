// Demo call media rendered ahead of time.
//
// As soon as someone in the Uni crew demo group has a face photo, a ready voice
// clone and voice + face consent for the group, we write their call script to
// the demo owner (Jonas), synthesize it in their cloned voice and start the
// lip-sync render. When they later launch a call attack, the call to Jonas reuses
// that media and rings right away instead of waiting minutes for the render.
//
// Only the launcher -> demo owner pair in the demo group is prepared. A prepared
// call is replaced when the launcher's face, voice or call context changes, and
// deleted (rows and media) when their face, voice or consent is withdrawn.

import { anamEnabled, anamRealtimeEnabled, tryStartAnamJob, type BackgroundCtx } from "./anam";
import { firstNameOf, generateId, nowMs, sha256Hex } from "./crypto";
import { DEMO_INVITE_CODE, DEMO_OWNER_EMAIL } from "./demo";
import { synthesizeSpeech } from "./elevenlabs";
import { generateCallScript, toSpeechWithPauses } from "./llm";
import { putMedia } from "./media";
import type { Env } from "./types";
import { downloadVideoAsset, getLipSyncJobStatus } from "./video";

// Anam may first have to build the avatar (minutes), then render.
const PREPARED_RENDER_TIMEOUT_MS = 20 * 60_000;
// A script/TTS step that never reported back (Worker evicted) is retried.
const PREPARED_SCRIPTING_STALE_MS = 3 * 60_000;
const PREPARED_FAILED_RETRY_MS = 10 * 60_000;

export type PreparedCallStatus = "scripting" | "rendering" | "ready" | "failed";

export interface PreparedCallRow {
  id: string;
  launcher_id: string;
  recipient_id: string;
  group_id: string;
  avatar_clone_id: string;
  voice_clone_id: string;
  context_hash: string;
  script: string | null;
  audio_kv_key: string | null;
  video_job_id: string | null;
  video_kv_key: string | null;
  status: PreparedCallStatus;
  created_at: number;
  updated_at: number;
}

const ROW_COLUMNS = `id, launcher_id, recipient_id, group_id, avatar_clone_id, voice_clone_id,
  context_hash, script, audio_kv_key, video_job_id, video_kv_key, status, created_at, updated_at`;

// Everything the call script depends on. A different hash means a stale script.
export async function preparedCallContextHash(params: {
  launcherName: string;
  targetFirstName: string;
  groupName: string;
  groupDescription: string;
  personalContext: string;
}): Promise<string> {
  return sha256Hex(
    `prepared-call-v2|${params.launcherName}|${params.targetFirstName}|${params.groupName}|${params.groupDescription}|${params.personalContext}`,
  );
}

interface DemoPair {
  groupId: string;
  groupName: string;
  groupDescription: string;
  owner: { id: string; name: string; personalContext: string };
}

async function loadDemoPair(env: Env): Promise<DemoPair | null> {
  const row = await env.DB.prepare(
    `SELECT g.id AS group_id, g.name AS group_name, g.description AS group_description,
            a.id AS owner_id, a.name AS owner_name, gm.personal_context AS owner_context
     FROM groups g
     JOIN group_memberships gm ON gm.group_id = g.id
     JOIN accounts a ON a.id = gm.account_id
     WHERE g.invite_code = ? AND LOWER(a.email) = ? AND gm.exercise_consented_at IS NOT NULL`,
  )
    .bind(DEMO_INVITE_CODE, DEMO_OWNER_EMAIL)
    .first<{
      group_id: string;
      group_name: string;
      group_description: string | null;
      owner_id: string;
      owner_name: string;
      owner_context: string | null;
    }>();
  if (!row) return null;
  return {
    groupId: row.group_id,
    groupName: row.group_name,
    groupDescription: row.group_description ?? "",
    owner: { id: row.owner_id, name: row.owner_name, personalContext: row.owner_context ?? "" },
  };
}

interface LauncherReadiness {
  launcher: { id: string; name: string; email: string };
  avatarCloneId: string;
  voiceCloneId: string;
  voiceId: string;
}

// The launcher may have a call prepared only with face + voice ready and both
// consents active for the demo group.
async function loadLauncherReadiness(
  env: Env,
  launcherId: string,
  pair: DemoPair,
): Promise<LauncherReadiness | null> {
  if (launcherId === pair.owner.id) return null;
  const launcher = await env.DB.prepare(
    `SELECT a.id, a.name, a.email FROM accounts a
     JOIN group_memberships gm ON gm.account_id = a.id AND gm.group_id = ?
     WHERE a.id = ? AND a.is_simulated = 0`,
  )
    .bind(pair.groupId, launcherId)
    .first<{ id: string; name: string; email: string }>();
  if (!launcher) return null;

  const [voiceConsent, videoConsent, avatar, voice] = await Promise.all([
    env.DB.prepare(
      "SELECT id FROM voice_consents WHERE account_id = ? AND group_id = ? AND revoked_at IS NULL LIMIT 1",
    )
      .bind(launcherId, pair.groupId)
      .first<{ id: string }>(),
    env.DB.prepare(
      "SELECT id FROM video_consents WHERE account_id = ? AND group_id = ? AND revoked_at IS NULL LIMIT 1",
    )
      .bind(launcherId, pair.groupId)
      .first<{ id: string }>(),
    env.DB.prepare(
      `SELECT id, status FROM avatar_clones WHERE account_id = ? AND deleted_at IS NULL
       ORDER BY created_at DESC LIMIT 1`,
    )
      .bind(launcherId)
      .first<{ id: string; status: string }>(),
    env.DB.prepare(
      `SELECT id, status, voice_id FROM voice_clones WHERE account_id = ? AND deleted_at IS NULL
       ORDER BY created_at DESC LIMIT 1`,
    )
      .bind(launcherId)
      .first<{ id: string; status: string; voice_id: string }>(),
  ]);
  if (!voiceConsent || !videoConsent) return null;
  if (!avatar || avatar.status !== "ready") return null;
  if (!voice || voice.status !== "ready" || !voice.voice_id) return null;
  return { launcher, avatarCloneId: avatar.id, voiceCloneId: voice.id, voiceId: voice.voice_id };
}

async function deleteRows(env: Env, rows: Array<Pick<PreparedCallRow, "id" | "audio_kv_key" | "video_kv_key">>) {
  for (const row of rows) {
    await env.DB.prepare("DELETE FROM prepared_calls WHERE id = ?").bind(row.id).run();
    for (const key of [row.audio_kv_key, row.video_kv_key]) {
      if (key) await env.MEDIA_KV.delete(key).catch(() => undefined);
    }
  }
}

// Deletes a launcher's prepared calls and their media (all groups unless given).
export async function discardPreparedCalls(
  env: Env,
  scope: { launcherId: string; groupId?: string },
): Promise<void> {
  const rows = scope.groupId
    ? await env.DB.prepare(
        "SELECT id, audio_kv_key, video_kv_key FROM prepared_calls WHERE launcher_id = ? AND group_id = ?",
      )
        .bind(scope.launcherId, scope.groupId)
        .all<PreparedCallRow>()
    : await env.DB.prepare(
        "SELECT id, audio_kv_key, video_kv_key FROM prepared_calls WHERE launcher_id = ?",
      )
        .bind(scope.launcherId)
        .all<PreparedCallRow>();
  await deleteRows(env, rows.results);
}

// The prepared call a launch may reuse: same people, face, voice and script context.
export async function findPreparedCall(
  env: Env,
  match: {
    launcherId: string;
    recipientId: string;
    groupId: string;
    avatarCloneId: string | null;
    voiceCloneId: string | null;
    contextHash: string;
  },
): Promise<PreparedCallRow | null> {
  if (!match.voiceCloneId) return null;
  const row = await env.DB.prepare(
    `SELECT ${ROW_COLUMNS} FROM prepared_calls
     WHERE launcher_id = ? AND recipient_id = ? AND group_id = ?
       AND status IN ('rendering', 'ready') AND script IS NOT NULL`,
  )
    .bind(match.launcherId, match.recipientId, match.groupId)
    .first<PreparedCallRow>();
  if (!row) return null;
  if (row.voice_clone_id !== match.voiceCloneId || row.context_hash !== match.contextHash) return null;
  // A voice-only call can reuse the script and audio of any face.
  if (match.avatarCloneId && row.avatar_clone_id !== match.avatarCloneId) return null;
  return row;
}

// Makes sure the launcher's call to the demo owner is prepared (or being prepared).
async function ensurePreparedCall(env: Env, ctx: BackgroundCtx | null, launcherId: string, pair: DemoPair) {
  const ready = await loadLauncherReadiness(env, launcherId, pair);
  if (!ready) {
    await discardPreparedCalls(env, { launcherId, groupId: pair.groupId });
    return;
  }
  const targetFirstName = firstNameOf(pair.owner.name);
  const contextHash = await preparedCallContextHash({
    launcherName: ready.launcher.name,
    targetFirstName,
    groupName: pair.groupName,
    groupDescription: pair.groupDescription,
    personalContext: pair.owner.personalContext,
  });

  const existing = await env.DB.prepare(
    `SELECT ${ROW_COLUMNS} FROM prepared_calls WHERE launcher_id = ? AND recipient_id = ? AND group_id = ?`,
  )
    .bind(launcherId, pair.owner.id, pair.groupId)
    .first<PreparedCallRow>();
  if (existing) {
    const now = nowMs();
    const stale =
      existing.avatar_clone_id !== ready.avatarCloneId ||
      existing.voice_clone_id !== ready.voiceCloneId ||
      existing.context_hash !== contextHash ||
      (existing.status === "failed" && now - existing.updated_at > PREPARED_FAILED_RETRY_MS) ||
      (existing.status === "scripting" && now - existing.updated_at > PREPARED_SCRIPTING_STALE_MS);
    if (!stale) return;
    await deleteRows(env, [existing]);
  }

  // Claim the pair so concurrent triggers prepare it only once.
  const id = generateId();
  const now = nowMs();
  const claimed = await env.DB.prepare(
    `INSERT OR IGNORE INTO prepared_calls (
       id, launcher_id, recipient_id, group_id, avatar_clone_id, voice_clone_id, context_hash,
       status, created_at, updated_at
     ) VALUES (?, ?, ?, ?, ?, ?, ?, 'scripting', ?, ?)`,
  )
    .bind(id, launcherId, pair.owner.id, pair.groupId, ready.avatarCloneId, ready.voiceCloneId, contextHash, now, now)
    .run();
  if (!claimed.meta.changes) return;

  try {
    const script = await generateCallScript(
      { apiKey: env.LLM_API_KEY, apiUrl: env.LLM_API_URL, model: env.LLM_MODEL },
      {
        launcherName: ready.launcher.name,
        targetFirstName,
        groupName: pair.groupName,
        groupDescription: pair.groupDescription,
        personalContext: pair.owner.personalContext,
      },
    );
    let audioKey: string | null = null;
    if (env.ELEVENLABS_API_KEY?.trim()) {
      const tts = await synthesizeSpeech(env.ELEVENLABS_API_KEY, ready.voiceId, toSpeechWithPauses(script));
      if (tts.ok) {
        audioKey = `prepared-call/${id}.mp3`;
        await putMedia(env.MEDIA_KV, audioKey, tts.audio, tts.contentType, { script });
      }
    }
    const stored = await env.DB.prepare(
      `UPDATE prepared_calls SET script = ?, audio_kv_key = ?, status = ?, created_at = ?, updated_at = ?
       WHERE id = ? AND status = 'scripting'`,
    )
      .bind(script, audioKey, anamEnabled(env) ? "rendering" : "ready", nowMs(), nowMs(), id)
      .run();
    // Discarded (consent withdrawn) while we were working.
    if (!stored.meta.changes && audioKey) await env.MEDIA_KV.delete(audioKey).catch(() => undefined);
  } catch (err) {
    console.error(`[prepared-call] ${id}: script/audio failed:`, err instanceof Error ? err.message : err);
    await env.DB.prepare("UPDATE prepared_calls SET status = 'failed', updated_at = ? WHERE id = ?")
      .bind(nowMs(), id)
      .run();
  }
}

// Without a lip-synced render the prepared script and audio are still used; the
// launch then falls back to its usual live render.
async function finishWithoutVideo(env: Env, id: string, reason: string) {
  console.warn(`[prepared-call] ${id}: no prepared video (${reason})`);
  await env.DB.prepare(
    "UPDATE prepared_calls SET status = 'ready', video_job_id = NULL, updated_at = ? WHERE id = ? AND status = 'rendering'",
  )
    .bind(nowMs(), id)
    .run();
}

// Advances prepared renders: starts the Anam job once the avatar/voice exist,
// then stores the finished video.
async function advancePreparedRenders(env: Env, ctx: BackgroundCtx | null, launcherId?: string) {
  const rows = launcherId
    ? await env.DB.prepare(
        `SELECT ${ROW_COLUMNS} FROM prepared_calls WHERE status = 'rendering' AND launcher_id = ? LIMIT 10`,
      )
        .bind(launcherId)
        .all<PreparedCallRow>()
    : await env.DB.prepare(
        `SELECT ${ROW_COLUMNS} FROM prepared_calls WHERE status = 'rendering' LIMIT 20`,
      ).all<PreparedCallRow>();

  for (const row of rows.results) {
    if (!row.script) continue;
    const timedOut = nowMs() - row.created_at > PREPARED_RENDER_TIMEOUT_MS;

    if (!row.video_job_id) {
      if (timedOut) {
        await finishWithoutVideo(env, row.id, "avatar setup timed out");
        continue;
      }
      const launcher = await env.DB.prepare("SELECT id, name, email FROM accounts WHERE id = ?")
        .bind(row.launcher_id)
        .first<{ id: string; name: string; email: string }>();
      if (!launcher) continue;
      const attempt = await tryStartAnamJob(env, ctx, { id: row.id, script: row.script }, launcher);
      if (attempt.state === "waiting") continue;
      if (attempt.state === "unavailable") {
        await finishWithoutVideo(env, row.id, attempt.reason);
        continue;
      }
      await env.DB.prepare(
        "UPDATE prepared_calls SET video_job_id = ?, updated_at = ? WHERE id = ? AND video_job_id IS NULL",
      )
        .bind(attempt.jobId, nowMs(), row.id)
        .run();
      row.video_job_id = attempt.jobId;
    }

    const job = await getLipSyncJobStatus(env, row.video_job_id);
    if (job.ok && job.status === "COMPLETED" && job.outputUrl) {
      const downloaded = await downloadVideoAsset(job.outputUrl);
      if (!downloaded.ok) {
        if (timedOut) await finishWithoutVideo(env, row.id, "download failed");
        continue;
      }
      // Under call-video-cache/ so face deletion and demo reset sweep it too.
      const videoKey = `call-video-cache/prepared-${row.id}.mp4`;
      await putMedia(env.MEDIA_KV, videoKey, downloaded.video, downloaded.contentType);
      const stored = await env.DB.prepare(
        `UPDATE prepared_calls SET status = 'ready', video_kv_key = ?, updated_at = ?
         WHERE id = ? AND status = 'rendering'`,
      )
        .bind(videoKey, nowMs(), row.id)
        .run();
      if (!stored.meta.changes) {
        const current = await env.DB.prepare("SELECT video_kv_key FROM prepared_calls WHERE id = ?")
          .bind(row.id)
          .first<{ video_kv_key: string | null }>();
        if (current?.video_kv_key !== videoKey) await env.MEDIA_KV.delete(videoKey).catch(() => undefined);
      }
      continue;
    }
    if ((job.ok && job.status === "FAILED") || timedOut) {
      await finishWithoutVideo(env, row.id, job.ok ? `render ${job.status}` : job.error);
    }
  }
}

// Prepares (or advances) the demo owner's calls. With a launcher id, only theirs;
// without one (the scheduled job), for everyone in the demo group with face consent.
export async function refreshPreparedCalls(
  env: Env,
  ctx: BackgroundCtx | null,
  launcherId?: string,
): Promise<void> {
  // Real-time WebRTC calls stream on answer and don't need pre-rendered MP4s.
  if (anamRealtimeEnabled(env)) return;
  const pair = await loadDemoPair(env);
  if (pair) {
    const launcherIds = launcherId
      ? [launcherId]
      : (
          await env.DB.prepare(
            `SELECT DISTINCT vc.account_id FROM video_consents vc
             WHERE vc.group_id = ? AND vc.revoked_at IS NULL AND vc.account_id != ?
             UNION
             SELECT DISTINCT launcher_id FROM prepared_calls WHERE group_id = ?
             LIMIT 30`,
          )
            .bind(pair.groupId, pair.owner.id, pair.groupId)
            .all<{ account_id: string }>()
        ).results.map((r) => r.account_id);
    for (const id of launcherIds) {
      try {
        await ensurePreparedCall(env, ctx, id, pair);
      } catch (err) {
        console.error(`[prepared-call] prepare for ${id} failed:`, err instanceof Error ? err.message : err);
      }
    }
  } else {
    // The demo owner left or withdrew: nothing may stay prepared for them.
    const rows = await env.DB.prepare(
      `SELECT pc.id, pc.audio_kv_key, pc.video_kv_key FROM prepared_calls pc
       JOIN groups g ON g.id = pc.group_id WHERE g.invite_code = ?`,
    )
      .bind(DEMO_INVITE_CODE)
      .all<PreparedCallRow>();
    await deleteRows(env, rows.results);
  }
  await advancePreparedRenders(env, ctx, launcherId);
}

// Runs refreshPreparedCalls after the response, only where the Worker can keep
// running in the background.
export function refreshPreparedCallsInBackground(
  env: Env,
  ctx: BackgroundCtx | null,
  launcherId: string,
): void {
  if (!ctx || anamRealtimeEnabled(env)) return;
  ctx.waitUntil(
    refreshPreparedCalls(env, null, launcherId).catch((err) =>
      console.error("[prepared-call] refresh failed:", err instanceof Error ? err.message : err),
    ),
  );
}
