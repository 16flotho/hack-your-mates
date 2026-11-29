import { Hono } from "hono";
import { cors } from "hono/cors";
import {
  firstNameOf,
  generateCode,
  generateId,
  generateReportCode,
  generateToken,
  isValidEmail,
  normalizeEmail,
  nowMs,
  safeJsonParse,
  sha256Hex,
  unusablePasswordHash,
} from "./crypto";
import { DEMO_INVITE_CODE, ensureDemoSeeded, resetDemoState } from "./demo";
import {
  DEFAULT_STOCK_VOICE_ID,
  createInstantVoiceClone,
  deleteVoice,
  synthesizeSpeech,
  transcribeAudio,
  type AudioSampleInput,
} from "./elevenlabs";
import { buildExerciseEmail, getDebriefContent, sendExerciseEmail } from "./email";
import { buildLearnPayload, findLessonBySlug } from "./lessons";
import { extractInterviewContext, generateCallScript, generateEmailCopy, toSpeechWithPauses } from "./llm";
import { getMedia, putMedia } from "./media";
import {
  createAnamSessionToken,
  createLipSyncJob,
  downloadVideoAsset,
  getLipSyncJobStatus,
  lipSyncAllowedFor,
  lipSyncNeedsPublicMedia,
  lipSyncProviderConfigured,
  getLipSyncProvider,
} from "./video";
import {
  anamEnabled,
  anamRealtimeEnabled,
  deleteAnamAvatarsFor,
  deleteAnamVoicesFor,
  ensureAnamAvatar,
  ensureAnamVoice,
  resolveAnamCredentials,
  tryStartAnamJob,
  type BackgroundCtx,
} from "./anam";
import { sendCallPush } from "./push";
import {
  discardPreparedCalls,
  findPreparedCall,
  preparedCallContextHash,
  refreshPreparedCalls,
  refreshPreparedCallsInBackground,
} from "./prepared-calls";
import type {
  AccountRow,
  AuthContext,
  AvatarCloneRow,
  CallRow,
  EmailBodyStructure,
  Env,
  ExerciseMessageRow,
  ExerciseOutcome,
  ExerciseRow,
  GroupRow,
  InterviewAnswerItem,
  InterviewContext,
  InterviewRow,
  RedFlagItem,
  VideoConsentRow,
  VoiceCloneRow,
  VoiceConsentRow,
} from "./types";

type Variables = {
  auth: AuthContext | null;
};

const app = new Hono<{ Bindings: Env; Variables: Variables }>();

const CALL_EXPIRY_MS = 60_000;
// How long a video call may wait for its Sync.so lip-sync render before it rings
// as a plain audio call instead. The ring window starts after this, not before.
const VIDEO_RENDER_TIMEOUT_MS = 90_000;
// Anam may first have to build the launcher's avatar and import their voice
// (only once per person), then render; the call waits for all of it.
const ANAM_RENDER_TIMEOUT_MS = 6 * 60_000;
const SIMULATED_MAYA_DELAY_MS = 6_000;
const SIMULATED_LEO_DELAY_MS = 10_000;
const DEFAULT_VOICE_CONSENT_VERSION = "v1-demo-2026-11";

app.use(
  "*",
  cors({
    origin: "*",
    allowMethods: ["GET", "POST", "PUT", "DELETE", "OPTIONS"],
    allowHeaders: ["Content-Type", "Authorization"],
  }),
);

function escapeHtml(input: string): string {
  return input
    .replaceAll("&", "&amp;")
    .replaceAll("<", "&lt;")
    .replaceAll(">", "&gt;")
    .replaceAll('"', "&quot;")
    .replaceAll("'", "&#39;");
}

async function ensureSeededIfEmpty(db: D1Database): Promise<void> {
  const existing = await db
    .prepare("SELECT id FROM groups WHERE invite_code = ?")
    .bind(DEMO_INVITE_CODE)
    .first<{ id: string }>();
  if (!existing) {
    await ensureDemoSeeded(db);
  }
}

async function resolveAuth(c: {
  req: { header: (name: string) => string | undefined };
  env: Env;
}): Promise<AuthContext | null> {
  const header = c.req.header("Authorization");
  if (!header || !header.startsWith("Bearer ")) {
    return null;
  }
  const token = header.slice("Bearer ".length).trim();
  if (!token) {
    return null;
  }
  const row = await c.env.DB.prepare(
    `SELECT a.id, a.name, a.email, a.phone, a.password_hash, a.is_simulated, a.created_at
     FROM sessions s
     JOIN accounts a ON a.id = s.account_id
     WHERE s.token = ?`,
  )
    .bind(token)
    .first<AccountRow>();

  if (!row) {
    return null;
  }
  return { account: row, token };
}

async function requireAuth(c: {
  req: { header: (name: string) => string | undefined };
  env: Env;
}): Promise<AuthContext | null> {
  return resolveAuth(c);
}

async function createSession(db: D1Database, accountId: string): Promise<string> {
  const token = generateToken(24);
  await db
    .prepare("INSERT INTO sessions (token, account_id, created_at) VALUES (?, ?, ?)")
    .bind(token, accountId, nowMs())
    .run();
  return token;
}

async function getLatestVoiceClone(
  db: D1Database,
  accountId: string,
): Promise<VoiceCloneRow | null> {
  return db
    .prepare(
      `SELECT id, account_id, provider, voice_id, status, created_at, deleted_at
       FROM voice_clones
       WHERE account_id = ? AND deleted_at IS NULL
       ORDER BY created_at DESC
       LIMIT 1`,
    )
    .bind(accountId)
    .first<VoiceCloneRow>();
}

async function hasActiveVoiceConsent(
  db: D1Database,
  accountId: string,
  groupId: string,
): Promise<VoiceConsentRow | null> {
  return db
    .prepare(
      `SELECT id, account_id, group_id, consented_at, text_version, revoked_at
       FROM voice_consents
       WHERE account_id = ? AND group_id = ? AND revoked_at IS NULL
       ORDER BY consented_at DESC
       LIMIT 1`,
    )
    .bind(accountId, groupId)
    .first<VoiceConsentRow>();
}

async function getLatestAvatarClone(
  db: D1Database,
  accountId: string,
): Promise<AvatarCloneRow | null> {
  return db
    .prepare(
      `SELECT id, account_id, provider, sample_kv_key, mime_type, status, created_at, deleted_at,
              anam_avatar_id, anam_status, anam_updated_at
       FROM avatar_clones
       WHERE account_id = ? AND deleted_at IS NULL
       ORDER BY created_at DESC
       LIMIT 1`,
    )
    .bind(accountId)
    .first<AvatarCloneRow>();
}

async function hasActiveVideoConsent(
  db: D1Database,
  accountId: string,
  groupId: string,
): Promise<VideoConsentRow | null> {
  return db
    .prepare(
      `SELECT id, account_id, group_id, consented_at, text_version, revoked_at
       FROM video_consents
       WHERE account_id = ? AND group_id = ? AND revoked_at IS NULL
       ORDER BY consented_at DESC
       LIMIT 1`,
    )
    .bind(accountId, groupId)
    .first<VideoConsentRow>();
}

async function notifyIncomingCall(env: Env, recipientId: string, callId: string): Promise<void> {
  try {
    await sendCallPush(env, recipientId, callId);
  } catch (error) {
    console.error("Call push failed", error instanceof Error ? error.message : "unknown error");
  }
}

// Advances in-flight lip-sync renders. Both the recipient's call polling and the
// launcher's live results drive this, so a backgrounded recipient still gets the
// push when the video is ready. The ring window (created_at) restarts on resolve.
async function resolveRenderingVideoCalls(
  env: Env,
  scope: { recipientId: string } | { exerciseId: string },
  ctx: BackgroundCtx | null = null,
): Promise<void> {
  const [column, value] =
    "recipientId" in scope
      ? ["recipient_id", scope.recipientId]
      : ["exercise_id", scope.exerciseId];
  const generating = await env.DB.prepare(
    `SELECT cl.id, cl.recipient_id, cl.video_job_id, cl.created_at, cl.script,
            a.id AS launcher_id, a.name AS launcher_name, a.email AS launcher_email
     FROM calls cl
     JOIN exercises e ON e.id = cl.exercise_id
     JOIN accounts a ON a.id = e.launcher_id
     WHERE cl.${column} = ? AND cl.status = 'pending' AND cl.call_type = 'video'
       AND cl.video_status = 'generating'
     ORDER BY cl.created_at DESC
     LIMIT 5`,
  )
    .bind(value)
    .all<{
      id: string;
      recipient_id: string;
      video_job_id: string | null;
      created_at: number;
      script: string;
      launcher_id: string;
      launcher_name: string;
      launcher_email: string;
    }>();

  const isAnam = getLipSyncProvider(env) === "anam";
  const renderTimeoutMs = isAnam ? ANAM_RENDER_TIMEOUT_MS : VIDEO_RENDER_TIMEOUT_MS;

  for (const row of generating.results) {
    const timedOut = nowMs() - row.created_at > renderTimeoutMs;

    // Anam: the launcher's avatar/voice may still be set up; start the render
    // as soon as they are ready.
    if (!row.video_job_id && isAnam && !timedOut) {
      const attempt = await tryStartAnamJob(
        env,
        ctx,
        { id: row.id, script: row.script },
        { id: row.launcher_id, name: row.launcher_name, email: row.launcher_email },
      );
      if (attempt.state === "waiting") continue;
      if (attempt.state === "started") {
        await env.DB.prepare(
          "UPDATE calls SET video_job_id = ? WHERE id = ? AND video_job_id IS NULL",
        )
          .bind(attempt.jobId, row.id)
          .run();
        row.video_job_id = attempt.jobId;
      } else {
        console.warn(`[lipsync] call ${row.id}: anam unavailable (${attempt.reason}); ringing as audio call`);
      }
    }

    const jobStatus = row.video_job_id
      ? await getLipSyncJobStatus(env, row.video_job_id)
      : ({ ok: false, error: "missing job id" } as const);

    let videoKey: string | null = null;
    if (jobStatus.ok && jobStatus.status === "COMPLETED" && jobStatus.outputUrl) {
      const downloaded = await downloadVideoAsset(jobStatus.outputUrl);
      if (downloaded.ok) {
        videoKey = `call-video-cache/${row.id}.mp4`;
        await putMedia(env.MEDIA_KV, videoKey, downloaded.video, downloaded.contentType);
      }
    }

    const gaveUp =
      (jobStatus.ok && jobStatus.status === "FAILED") ||
      !row.video_job_id ||
      timedOut;
    if (!videoKey && !gaveUp) continue;

    // Claim the transition so concurrent pollers push only once. Without a
    // rendered video the call rings as a plain audio call (no face-photo video).
    const claimed = await env.DB.prepare(
      `UPDATE calls SET video_kv_key = ?, video_status = ?, created_at = ?,
              call_type = CASE WHEN ? IS NULL THEN 'audio' ELSE call_type END
       WHERE id = ? AND status = 'pending' AND call_type = 'video' AND video_status = 'generating'`,
    )
      .bind(videoKey, videoKey ? "ready" : "failed", nowMs(), videoKey, row.id)
      .run();

    if (claimed.meta.changes) {
      await notifyIncomingCall(env, row.recipient_id, row.id);
    } else if (videoKey) {
      // Lost the race. Keep the file only if another poller stored the same render;
      // if the face was deleted meanwhile, its render must not linger.
      const current = await env.DB.prepare("SELECT video_kv_key FROM calls WHERE id = ?")
        .bind(row.id)
        .first<{ video_kv_key: string | null }>();
      if (current?.video_kv_key !== videoKey) {
        await env.MEDIA_KV.delete(videoKey).catch(() => undefined);
      }
    }
  }
}

// Signed media URLs let Sync.so fetch a face clip / voice audio without a session.
// They require a real configured secret: without one, no URLs are issued and the
// public media endpoint rejects everything (video calls ring as audio calls).
function getMediaSigningSecret(env: Env): string | null {
  const secret = (env.MEDIA_SIGNING_SECRET ?? "").trim();
  return secret.length >= 16 ? secret : null;
}

async function hmacSha256Hex(secret: string, message: string): Promise<string> {
  const key = await crypto.subtle.importKey(
    "raw",
    new TextEncoder().encode(secret),
    { name: "HMAC", hash: "SHA-256" },
    false,
    ["sign"],
  );
  const mac = await crypto.subtle.sign("HMAC", key, new TextEncoder().encode(message));
  return Array.from(new Uint8Array(mac), (b) => b.toString(16).padStart(2, "0")).join("");
}

function timingSafeEqualHex(a: string, b: string): boolean {
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) {
    diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  }
  return diff === 0;
}

// Sync.so downloads inputs from APP_BASE_URL, so lip-sync only works when that
// URL is reachable from the public internet (not localhost / emulator / LAN).
function isPubliclyReachableBaseUrl(baseUrl: string): boolean {
  let url: URL;
  try {
    url = new URL(baseUrl);
  } catch {
    return false;
  }
  if (url.protocol !== "https:") return false;
  const host = url.hostname.toLowerCase();
  if (
    host === "localhost" ||
    host.endsWith(".localhost") ||
    host.endsWith(".local") ||
    host === "0.0.0.0" ||
    host.startsWith("127.") ||
    host.startsWith("10.") ||
    host.startsWith("192.168.") ||
    /^172\.(1[6-9]|2\d|3[01])\./.test(host) ||
    host === "[::1]"
  ) {
    return false;
  }
  return true;
}

async function createSignedMediaUrl(
  env: Env,
  secret: string,
  kvKey: string,
  ttlMs = 10 * 60 * 1000,
): Promise<string> {
  const exp = nowMs() + ttlMs;
  const sig = await hmacSha256Hex(secret, `${kvKey}|${exp}`);
  const encodedKey = encodeURIComponent(kvKey);
  return `${env.APP_BASE_URL.replace(/\/$/, "")}/api/media/public?key=${encodedKey}&exp=${exp}&sig=${sig}`;
}

async function verifySignedMediaParams(
  env: Env,
  kvKey: string,
  expStr: string | undefined,
  sig: string | undefined,
): Promise<boolean> {
  const secret = getMediaSigningSecret(env);
  if (!secret || !kvKey || !expStr || !sig) return false;
  const exp = Number(expStr);
  if (!Number.isFinite(exp) || exp < nowMs()) return false;
  const expected = await hmacSha256Hex(secret, `${kvKey}|${exp}`);
  return timingSafeEqualHex(expected, sig.toLowerCase());
}

async function materializeSimulatedOutcomes(
  db: D1Database,
  groupId?: string,
  exerciseId?: string,
): Promise<void> {
  const now = nowMs();
  if (exerciseId) {
    await db
      .prepare(
        `UPDATE exercise_messages
         SET outcome = 'clicked', revealed_at = simulated_outcome_at
         WHERE exercise_id = ? AND outcome = 'pending' AND simulated_outcome = 'clicked'
           AND simulated_outcome_at IS NOT NULL AND simulated_outcome_at <= ?`,
      )
      .bind(exerciseId, now)
      .run();
    await db
      .prepare(
        `UPDATE exercise_messages
         SET outcome = 'reported', reported_at = simulated_outcome_at
         WHERE exercise_id = ? AND outcome = 'pending' AND simulated_outcome = 'reported'
           AND simulated_outcome_at IS NOT NULL AND simulated_outcome_at <= ?`,
      )
      .bind(exerciseId, now)
      .run();
    return;
  }

  if (groupId) {
    await db
      .prepare(
        `UPDATE exercise_messages
         SET outcome = 'clicked', revealed_at = simulated_outcome_at
         WHERE exercise_id IN (SELECT id FROM exercises WHERE group_id = ?)
           AND outcome = 'pending' AND simulated_outcome = 'clicked'
           AND simulated_outcome_at IS NOT NULL AND simulated_outcome_at <= ?`,
      )
      .bind(groupId, now)
      .run();
    await db
      .prepare(
        `UPDATE exercise_messages
         SET outcome = 'reported', reported_at = simulated_outcome_at
         WHERE exercise_id IN (SELECT id FROM exercises WHERE group_id = ?)
           AND outcome = 'pending' AND simulated_outcome = 'reported'
           AND simulated_outcome_at IS NOT NULL AND simulated_outcome_at <= ?`,
      )
      .bind(groupId, now)
      .run();
  }
}

async function computeAccountStats(db: D1Database, accountId: string) {
  const spottingRow = await db
    .prepare(
      `SELECT COUNT(*) AS cnt
       FROM exercise_messages em
       JOIN exercises e ON e.id = em.exercise_id
       WHERE em.recipient_id = ? AND em.outcome = 'reported' AND e.is_test_run = 0`,
    )
    .bind(accountId)
    .first<{ cnt: number }>();

  const launcherRow = await db
    .prepare(
      `SELECT COUNT(*) AS cnt
       FROM exercise_messages em
       JOIN exercises e ON e.id = em.exercise_id
       WHERE e.launcher_id = ? AND em.outcome = 'clicked' AND e.is_test_run = 0`,
    )
    .bind(accountId)
    .first<{ cnt: number }>();

  const launchedRow = await db
    .prepare(
      `SELECT COUNT(*) AS cnt FROM exercises WHERE launcher_id = ? AND is_test_run = 0`,
    )
    .bind(accountId)
    .first<{ cnt: number }>();

  const revealedRow = await db
    .prepare(
      `SELECT COUNT(*) AS cnt FROM exercise_messages WHERE recipient_id = ? AND revealed_at IS NOT NULL`,
    )
    .bind(accountId)
    .first<{ cnt: number }>();

  return {
    spottingPoints: spottingRow?.cnt ?? 0,
    launcherPoints: launcherRow?.cnt ?? 0,
    hasLaunchedExercise: (launchedRow?.cnt ?? 0) > 0,
    hasBeenRevealed: (revealedRow?.cnt ?? 0) > 0,
  };
}

function parseMimeExtension(mimeType: string, filename: string): string {
  const lowerMime = mimeType.toLowerCase();
  if (lowerMime.includes("mp4") || lowerMime.includes("m4a") || lowerMime.includes("aac")) {
    return "m4a";
  }
  if (lowerMime.includes("ogg")) return "ogg";
  if (lowerMime.includes("wav")) return "wav";
  if (lowerMime.includes("mpeg") || lowerMime.includes("mp3")) return "mp3";
  const match = /\.([a-z0-9]{2,5})$/i.exec(filename);
  return match?.[1]?.toLowerCase() || "webm";
}

function buildInterviewQuestions(ownerName: string) {
  const q1 = `Hey! Why do you want to join ${ownerName}'s group?`;
  return [
    {
      index: 0,
      id: "why-join",
      text: q1,
      optional: false,
      ttsUrl: `/api/tts?text=${encodeURIComponent(q1)}`,
      audioUrl: `/api/tts?text=${encodeURIComponent(q1)}`,
    },
  ];
}

// ============================================================================
// Public HTML & App Links
// ============================================================================

app.get("/join/:code", async (c) => {
  await ensureSeededIfEmpty(c.env.DB);
  const code = c.req.param("code").trim().toUpperCase();
  const invite = await c.env.DB.prepare(
    `SELECT g.id, g.name, g.description, g.invite_code, a.name AS owner_name
     FROM groups g
     JOIN accounts a ON a.id = g.owner_id
     WHERE UPPER(g.invite_code) = ?`,
  )
    .bind(code)
    .first<{
      id: string;
      name: string;
      description: string;
      invite_code: string;
      owner_name: string;
    }>();

  if (!invite) {
    return c.html(
      `<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width,initial-scale=1" />
  <title>Invite expired · HackYourMates</title>
</head>
<body style="font-family:system-ui,sans-serif;background:#f5f7f6;color:#17242b;padding:32px;text-align:center;">
  <h1>This invite has expired</h1>
  <p>Ask your friend for a fresh HackYourMates group invite link.</p>
</body>
</html>`,
      404,
    );
  }

  const baseUrl = c.env.APP_BASE_URL.replace(/\/+$/, "");
  const title = `Join ${invite.owner_name}'s group: ${invite.name}`;
  const description = "Practice spotting scams with your friends";
  const deepLink = `hackyourmates://join/${encodeURIComponent(invite.invite_code)}`;
  const pageUrl = `${baseUrl}/join/${encodeURIComponent(invite.invite_code)}`;

  return c.html(`<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width,initial-scale=1" />
  <title>${escapeHtml(title)} · HackYourMates</title>
  <meta property="og:title" content="${escapeHtml(title)}" />
  <meta property="og:description" content="${escapeHtml(description)}" />
  <meta property="og:type" content="website" />
  <meta property="og:url" content="${escapeHtml(pageUrl)}" />
</head>
<body style="font-family:system-ui,sans-serif;background:#f5f7f6;color:#17242b;padding:32px;max-width:480px;margin:0 auto;">
  <p style="text-transform:uppercase;letter-spacing:0.08em;font-size:12px;color:#0e5f76;font-weight:700;">HackYourMates Invite</p>
  <h1>${escapeHtml(title)}</h1>
  <p>${escapeHtml(description)}.</p>
  <p style="margin-top:24px;">
    <a href="${escapeHtml(deepLink)}" style="display:inline-block;background:#0e5f76;color:#fff;padding:14px 22px;border-radius:12px;text-decoration:none;font-weight:700;">Open in HackYourMates</a>
  </p>
  <p style="font-size:13px;color:#5c6c73;margin-top:16px;">Invite code: <strong>${escapeHtml(invite.invite_code)}</strong></p>
</body>
</html>`);
});

app.get("/exercise/:token", async (c) => {
  const token = c.req.param("token").trim();
  const row = await c.env.DB.prepare(
    `SELECT em.token, a.name AS launcher_name
     FROM exercise_messages em
     JOIN exercises e ON e.id = em.exercise_id
     JOIN accounts a ON a.id = e.launcher_id
     WHERE em.token = ?`,
  )
    .bind(token)
    .first<{ token: string; launcher_name: string }>();

  if (!row) {
    return c.html(
      `<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width,initial-scale=1" />
  <title>Link not found · HackYourMates</title>
</head>
<body style="font-family:system-ui,sans-serif;background:#0a3b52;color:#fff;padding:32px;text-align:center;">
  <h1>Exercise link not found</h1>
  <p>This simulation link may have been reset or removed.</p>
</body>
</html>`,
      404,
    );
  }

  const deepLink = `hackyourmates://exercise/${encodeURIComponent(token)}`;
  return c.html(`<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width,initial-scale=1" />
  <title>HackYourMates Exercise</title>
</head>
<body style="font-family:system-ui,sans-serif;background:#0a3b52;color:#ffffff;padding:32px;max-width:480px;margin:0 auto;text-align:center;">
  <h1>You got phished!</h1>
  <p>${escapeHtml(row.launcher_name)} sent you a HackYourMates practice simulation.</p>
  <p style="margin-top:24px;">
    <a href="${escapeHtml(deepLink)}" style="display:inline-block;background:#f7b538;color:#17242b;padding:14px 24px;border-radius:12px;text-decoration:none;font-weight:700;">Open HackYourMates Review</a>
  </p>
  <script>
    setTimeout(function() { window.location.href = ${JSON.stringify(deepLink)}; }, 100);
  </script>
</body>
</html>`);
});

app.get("/.well-known/assetlinks.json", (c) => {
  return c.json([
    {
      relation: ["delegate_permission/common.handle_all_urls"],
      target: {
        namespace: "android_app",
        package_name: "com.hackyourmates.app",
        sha256_cert_fingerprints: [
          "FA:C6:17:45:DC:09:03:78:6F:B9:ED:E6:2A:96:2B:39:9F:73:48:F0:BB:6F:89:9B:83:32:66:75:91:03:3B:9C",
        ],
      },
    },
  ]);
});

// ============================================================================
// Health & Auth & Invites
// ============================================================================

app.get("/api/health", async (c) => {
  await ensureSeededIfEmpty(c.env.DB);
  return c.json({
    ok: true,
    service: "hackyourmates-backend",
    demoMode: c.env.DEMO_MODE === "1",
    timestamp: nowMs(),
  });
});

app.get("/api/invites/:code", async (c) => {
  await ensureSeededIfEmpty(c.env.DB);
  const code = c.req.param("code").trim().toUpperCase();
  const group = await c.env.DB.prepare(
    `SELECT g.id, g.name, g.description, g.invite_code, a.name AS owner_name
     FROM groups g
     JOIN accounts a ON a.id = g.owner_id
     WHERE UPPER(g.invite_code) = ?`,
  )
    .bind(code)
    .first<{
      id: string;
      name: string;
      description: string;
      invite_code: string;
      owner_name: string;
    }>();

  if (!group) {
    return c.json({ error: "This invite has expired" }, 404);
  }

  const countRow = await c.env.DB.prepare(
    "SELECT COUNT(*) AS cnt FROM group_memberships WHERE group_id = ?",
  )
    .bind(group.id)
    .first<{ cnt: number }>();

  return c.json({
    code: group.invite_code,
    inviteCode: group.invite_code,
    groupId: group.id,
    groupName: group.name,
    description: group.description,
    groupDescription: group.description,
    ownerName: group.owner_name,
    memberCount: countRow?.cnt ?? 0,
    valid: true,
  });
});

app.post("/api/join/:code", async (c) => {
  await ensureSeededIfEmpty(c.env.DB);
  const code = c.req.param("code").trim().toUpperCase();
  const group = await c.env.DB.prepare(
    `SELECT g.id, g.name, g.invite_code, a.name AS owner_name
     FROM groups g
     JOIN accounts a ON a.id = g.owner_id
     WHERE UPPER(g.invite_code) = ?`,
  )
    .bind(code)
    .first<{ id: string; name: string; invite_code: string; owner_name: string }>();

  if (!group) {
    return c.json({ error: "This invite has expired" }, 404);
  }

  const body = await c.req.json<{ name?: string; email?: string; phone?: string; personalContext?: string }>().catch(() => null);
  const name = body?.name?.trim() ?? "";
  const email = normalizeEmail(body?.email ?? "");
  const phone = body?.phone?.trim() || null;

  if (!name) {
    return c.json({ error: "Name is required" }, 400);
  }
  if (!isValidEmail(email)) {
    return c.json({ error: "Valid email is required" }, 400);
  }

  const existing = await c.env.DB.prepare("SELECT id FROM accounts WHERE LOWER(email) = ?")
    .bind(email)
    .first<{ id: string }>();

  if (existing) {
    return c.json({ error: "This email already has an account. Sign in." }, 409);
  }

  const now = nowMs();
  const accountId = generateId();

  await c.env.DB.batch([
    c.env.DB.prepare(
      `INSERT INTO accounts (id, name, email, phone, password_hash, is_simulated, created_at)
       VALUES (?, ?, ?, ?, ?, 0, ?)`,
    ).bind(accountId, name, email, phone, unusablePasswordHash(), now),
    c.env.DB.prepare(
      `INSERT INTO group_memberships (account_id, group_id, joined_at, exercise_consented_at, personal_context)
       VALUES (?, ?, ?, NULL, ?)`,
    ).bind(accountId, group.id, now, body?.personalContext?.trim().slice(0, 500) ?? ""),
  ]);

  const token = await createSession(c.env.DB, accountId);

  const accountSummary = {
    id: accountId,
    name,
    email,
    phone,
    activeGroupId: group.id,
  };

  return c.json(
    {
      token,
      user: accountSummary,
      account: accountSummary,
      groupId: group.id,
      groupName: group.name,
      ownerName: group.owner_name,
      group: {
        id: group.id,
        name: group.name,
        inviteCode: group.invite_code,
        ownerName: group.owner_name,
      },
    },
    201,
  );
});

app.post("/api/auth/login", async (c) => {
  await ensureSeededIfEmpty(c.env.DB);
  const body = await c.req.json<{ email?: unknown }>().catch(() => null);
  const email = normalizeEmail(typeof body?.email === "string" ? body.email : "");

  if (!isValidEmail(email)) {
    return c.json({ error: "A valid email is required" }, 400);
  }

  const account = await c.env.DB.prepare(
    "SELECT id, name, email, phone, password_hash, is_simulated, created_at FROM accounts WHERE LOWER(email) = ?",
  )
    .bind(email)
    .first<AccountRow>();

  if (!account || account.is_simulated === 1) {
    return c.json({ error: "Account not found" }, 401);
  }

  const token = await createSession(c.env.DB, account.id);
  const firstGroup = await c.env.DB.prepare(
    `SELECT g.id, g.name, a.name AS owner_name
     FROM group_memberships gm
     JOIN groups g ON g.id = gm.group_id
     JOIN accounts a ON a.id = g.owner_id
     WHERE gm.account_id = ?
     ORDER BY gm.joined_at ASC
     LIMIT 1`,
  )
    .bind(account.id)
    .first<{ id: string; name: string; owner_name: string }>();

  const accountSummary = {
    id: account.id,
    name: account.name,
    email: account.email,
    phone: account.phone,
    activeGroupId: firstGroup?.id ?? null,
  };

  return c.json({
    token,
    user: accountSummary,
    account: accountSummary,
    groupId: firstGroup?.id ?? null,
    groupName: firstGroup?.name ?? null,
    ownerName: firstGroup?.owner_name ?? null,
  });
});

app.get("/api/me", async (c) => {
  const auth = await requireAuth(c);
  if (!auth) {
    return c.json({ error: "Authentication required" }, 401);
  }

  const groupsRes = await c.env.DB.prepare(
    `SELECT g.id, g.name, g.description, g.invite_code, g.owner_id,
            a.name AS owner_name, gm.joined_at, gm.exercise_consented_at
     FROM group_memberships gm
     JOIN groups g ON g.id = gm.group_id
     JOIN accounts a ON a.id = g.owner_id
     WHERE gm.account_id = ?
     ORDER BY gm.joined_at ASC`,
  )
    .bind(auth.account.id)
    .all<{
      id: string;
      name: string;
      description: string;
      invite_code: string;
      owner_id: string;
      owner_name: string;
      joined_at: number;
      exercise_consented_at: number | null;
    }>();

  const consentsRes = await c.env.DB.prepare(
    `SELECT id, group_id, consented_at, text_version
     FROM voice_consents
     WHERE account_id = ? AND revoked_at IS NULL`,
  )
    .bind(auth.account.id)
    .all<{ id: string; group_id: string; consented_at: number; text_version: string }>();

  const voiceConsentByGroup = new Map<string, { consentedAt: number; textVersion: string }>();
  for (const row of consentsRes.results) {
    voiceConsentByGroup.set(row.group_id, {
      consentedAt: row.consented_at,
      textVersion: row.text_version,
    });
  }

  const voiceClone = await getLatestVoiceClone(c.env.DB, auth.account.id);
  const avatarClone = await getLatestAvatarClone(c.env.DB, auth.account.id);
  const videoConsentsRes = await c.env.DB.prepare(
    `SELECT group_id FROM video_consents WHERE account_id = ? AND revoked_at IS NULL`,
  )
    .bind(auth.account.id)
    .all<{ group_id: string }>();
  const videoConsentGroups = new Set(videoConsentsRes.results.map((r) => r.group_id));
  const latestInterview = await c.env.DB.prepare(
    `SELECT id, group_id, context_json, created_at
     FROM interviews
     WHERE account_id = ?
     ORDER BY created_at DESC
     LIMIT 1`,
  )
    .bind(auth.account.id)
    .first<{ id: string; group_id: string; context_json: string; created_at: number }>();

  const groups = groupsRes.results.map((g) => {
    const vc = voiceConsentByGroup.get(g.id);
    return {
      id: g.id,
      name: g.name,
      description: g.description,
      inviteCode: g.invite_code,
      ownerId: g.owner_id,
      ownerName: g.owner_name,
      isOwner: g.owner_id === auth.account.id,
      exerciseConsent: g.exercise_consented_at !== null,
      exerciseConsentedAt: g.exercise_consented_at,
      voiceConsent: Boolean(vc),
      voiceConsentedAt: vc?.consentedAt ?? null,
      videoConsent: videoConsentGroups.has(g.id),
    };
  });

  return c.json({
    id: auth.account.id,
    name: auth.account.name,
    email: auth.account.email,
    phone: auth.account.phone,
    hasVoiceClone: Boolean(voiceClone && voiceClone.status === "ready"),
    voiceCloneStatus: voiceClone?.status ?? "none",
    voiceId: voiceClone?.voice_id || null,
    hasAvatarClone: Boolean(avatarClone && avatarClone.status === "ready"),
    avatarCloneStatus: avatarClone?.status ?? "none",
    activeGroupId: groups[0]?.id ?? null,
    account: {
      id: auth.account.id,
      name: auth.account.name,
      email: auth.account.email,
      phone: auth.account.phone,
    },
    voiceClone: voiceClone
      ? {
          id: voiceClone.id,
          provider: voiceClone.provider,
          voiceId: voiceClone.voice_id,
          status: voiceClone.status,
          createdAt: voiceClone.created_at,
        }
      : null,
    interviewContext: latestInterview
      ? safeJsonParse<InterviewContext | null>(latestInterview.context_json, null)
      : null,
    groups,
  });
});

// ============================================================================
// Onboarding: Consent, Voice Delete, Interview, TTS
// ============================================================================

type VoiceCloneStartResult = {
  status: string;
  voiceId: string | null;
  error?: string;
};

function executionCtxOrNull(c: { executionCtx: BackgroundCtx }): BackgroundCtx | null {
  try {
    return c.executionCtx;
  } catch {
    return null;
  }
}

// Builds an ElevenLabs clone from the recorded interview answers. Callers must
// check voice consent first. Runs in the background when an execution context
// exists (status "cloning"), otherwise inline.
async function startVoiceCloneFromInterview(
  env: Env,
  execCtx: BackgroundCtx | null,
  account: { id: string; name: string },
  answersJson: string,
  now: number,
): Promise<VoiceCloneStartResult> {
  const answers = safeJsonParse<InterviewAnswerItem[]>(answersJson, []);
  const samples: AudioSampleInput[] = [];

  for (const ans of answers) {
    if (!ans.audioR2Key) continue;
    const obj = await getMedia(env.MEDIA_KV, ans.audioR2Key);
    if (!obj) continue;
    const bytes = obj.data;
    if (bytes.byteLength === 0) continue;
    const mimeType = ans.mimeType || obj.contentType || "audio/webm";
    const ext = parseMimeExtension(mimeType, ans.audioR2Key);
    samples.push({
      bytes,
      filename: `q${ans.questionIndex}.${ext}`,
      mimeType,
    });
  }

  if (samples.length === 0) {
    return { status: "no_audio_samples", voiceId: null };
  }

  const cloneId = generateId();
  await env.DB.prepare(
    `INSERT INTO voice_clones (id, account_id, provider, voice_id, status, created_at, deleted_at)
     VALUES (?, ?, 'elevenlabs', '', 'cloning', ?, NULL)`,
  )
    .bind(cloneId, account.id, now)
    .run();

  const runCloneTask = async (): Promise<VoiceCloneStartResult> => {
    const cloned = await createInstantVoiceClone(
      env.ELEVENLABS_API_KEY,
      `HackYourMates - ${account.name}`,
      samples,
    );
    if (cloned.ok) {
      const prevClones = await env.DB.prepare(
        `SELECT id, voice_id, anam_voice_id FROM voice_clones
         WHERE account_id = ? AND id != ? AND deleted_at IS NULL`,
      )
        .bind(account.id, cloneId)
        .all<{ id: string; voice_id: string; anam_voice_id: string | null }>();

      await env.DB.prepare(
        "UPDATE voice_clones SET voice_id = ?, status = 'ready' WHERE id = ?",
      )
        .bind(cloned.voice_id, cloneId)
        .run();

      for (const prev of prevClones.results) {
        await env.DB.prepare("UPDATE voice_clones SET deleted_at = ? WHERE id = ?")
          .bind(nowMs(), prev.id)
          .run();
        if (prev.voice_id && !prev.voice_id.startsWith("local-")) {
          await deleteVoice(env.ELEVENLABS_API_KEY, prev.voice_id);
        }
        await deleteAnamVoicesFor(env, [prev.anam_voice_id]);
      }
      // Get the voice into Anam early so a first video call waits less.
      if (anamEnabled(env)) await ensureAnamVoice(env, null, account.name, cloneId);
      // Demo: the voice was the last missing piece; prepare the demo call now.
      if (execCtx) await refreshPreparedCalls(env, null, account.id);
      return { status: "ready", voiceId: cloned.voice_id };
    }
    await env.DB.prepare("UPDATE voice_clones SET status = 'failed' WHERE id = ?")
      .bind(cloneId)
      .run();
    return { status: "failed", voiceId: null, error: cloned.error };
  };

  if (execCtx) {
    execCtx.waitUntil(
      runCloneTask().catch((err) => console.error("Background clone failed:", err)),
    );
    return { status: "cloning", voiceId: null };
  }
  return runCloneTask();
}

// Starts a clone from the account's latest interview in this group. Returns
// null when there is no interview to clone from.
async function cloneFromLatestInterview(
  env: Env,
  execCtx: BackgroundCtx | null,
  account: { id: string; name: string },
  groupId: string,
  now: number,
): Promise<string | null> {
  const interview = await env.DB.prepare(
    `SELECT answers_json FROM interviews
     WHERE account_id = ? AND group_id = ?
     ORDER BY created_at DESC LIMIT 1`,
  )
    .bind(account.id, groupId)
    .first<{ answers_json: string }>();
  if (!interview) return null;
  const result = await startVoiceCloneFromInterview(
    env,
    execCtx,
    account,
    interview.answers_json,
    now,
  );
  return result.status;
}

app.post("/api/onboarding/consent", async (c) => {
  const auth = await requireAuth(c);
  if (!auth) {
    return c.json({ error: "Authentication required" }, 401);
  }

  const body = await c.req
    .json<{
      groupId?: string;
      exerciseConsent?: boolean;
      voiceConsent?: boolean;
      videoConsent?: boolean;
      textVersion?: string;
    }>()
    .catch(() => null);

  let groupId = body?.groupId?.trim();
  if (!groupId) {
    const firstMembership = await c.env.DB.prepare(
      "SELECT group_id FROM group_memberships WHERE account_id = ? ORDER BY joined_at DESC LIMIT 1",
    )
      .bind(auth.account.id)
      .first<{ group_id: string }>();
    groupId = firstMembership?.group_id;
  }

  if (!groupId) {
    return c.json({ error: "No group membership found" }, 404);
  }

  const membership = await c.env.DB.prepare(
    "SELECT account_id FROM group_memberships WHERE account_id = ? AND group_id = ?",
  )
    .bind(auth.account.id, groupId)
    .first<{ account_id: string }>();

  if (!membership) {
    return c.json({ error: "You are not a member of this group" }, 403);
  }

  const now = nowMs();
  const exerciseConsent = Boolean(body?.exerciseConsent);
  const voiceConsent = Boolean(body?.voiceConsent);
  const videoConsent = Boolean(body?.videoConsent);
  const textVersion = body?.textVersion?.trim() || DEFAULT_VOICE_CONSENT_VERSION;
  let voiceCloneStatus: string | null = null;

  await c.env.DB.prepare(
    "UPDATE group_memberships SET exercise_consented_at = ? WHERE account_id = ? AND group_id = ?",
  )
    .bind(exerciseConsent ? now : null, auth.account.id, groupId)
    .run();

  if (voiceConsent) {
    await c.env.DB.prepare(
      "UPDATE voice_consents SET revoked_at = ? WHERE account_id = ? AND group_id = ? AND revoked_at IS NULL",
    )
      .bind(now, auth.account.id, groupId)
      .run();
    await c.env.DB.prepare(
      `INSERT INTO voice_consents (id, account_id, group_id, consented_at, text_version, revoked_at)
       VALUES (?, ?, ?, ?, ?, NULL)`,
    )
      .bind(generateId(), auth.account.id, groupId, now, textVersion)
      .run();

    // Consent given after the interview: the interview finish skipped cloning,
    // so build the clone now from the answers already recorded.
    const existingClone = await getLatestVoiceClone(c.env.DB, auth.account.id);
    if (!existingClone || (existingClone.status !== "ready" && existingClone.status !== "cloning")) {
      voiceCloneStatus = await cloneFromLatestInterview(
        c.env,
        executionCtxOrNull(c),
        auth.account,
        groupId,
        now,
      );
    }
  } else {
    await c.env.DB.prepare(
      "UPDATE voice_consents SET revoked_at = ? WHERE account_id = ? AND group_id = ? AND revoked_at IS NULL",
    )
      .bind(now, auth.account.id, groupId)
      .run();
  }

  if (videoConsent) {
    await c.env.DB.prepare(
      "UPDATE video_consents SET revoked_at = ? WHERE account_id = ? AND group_id = ? AND revoked_at IS NULL",
    )
      .bind(now, auth.account.id, groupId)
      .run();
    await c.env.DB.prepare(
      `INSERT INTO video_consents (id, account_id, group_id, consented_at, text_version, revoked_at)
       VALUES (?, ?, ?, ?, ?, NULL)`,
    )
      .bind(generateId(), auth.account.id, groupId, now, textVersion)
      .run();
  } else if (body?.videoConsent === false) {
    await c.env.DB.prepare(
      "UPDATE video_consents SET revoked_at = ? WHERE account_id = ? AND group_id = ? AND revoked_at IS NULL",
    )
      .bind(now, auth.account.id, groupId)
      .run();
  }

  // Withdrawn voice or face consent: drop any call prepared from them.
  if (!voiceConsent || body?.videoConsent === false) {
    await discardPreparedCalls(c.env, { launcherId: auth.account.id, groupId });
  }
  refreshPreparedCallsInBackground(c.env, executionCtxOrNull(c), auth.account.id);

  return c.json({
    ok: true,
    groupId,
    exerciseConsent,
    voiceConsent,
    videoConsent,
    consentedAt: now,
    textVersion,
    voiceCloneStatus,
  });
});

// Grants or revokes ONLY face-video consent for one group. Unlike
// /api/onboarding/consent it never touches exercise or voice consent.
app.post("/api/consent/video", async (c) => {
  const auth = await requireAuth(c);
  if (!auth) {
    return c.json({ error: "Authentication required" }, 401);
  }

  const body = await c.req
    .json<{ groupId?: string; videoConsent?: boolean; textVersion?: string }>()
    .catch(() => null);
  const groupId = body?.groupId?.trim();
  if (!groupId || typeof body?.videoConsent !== "boolean") {
    return c.json({ error: "groupId and videoConsent (boolean) are required" }, 400);
  }

  const membership = await c.env.DB.prepare(
    "SELECT account_id FROM group_memberships WHERE account_id = ? AND group_id = ?",
  )
    .bind(auth.account.id, groupId)
    .first<{ account_id: string }>();
  if (!membership) {
    return c.json({ error: "You are not a member of this group" }, 403);
  }

  const now = nowMs();
  await c.env.DB.prepare(
    "UPDATE video_consents SET revoked_at = ? WHERE account_id = ? AND group_id = ? AND revoked_at IS NULL",
  )
    .bind(now, auth.account.id, groupId)
    .run();
  if (body.videoConsent) {
    await c.env.DB.prepare(
      `INSERT INTO video_consents (id, account_id, group_id, consented_at, text_version, revoked_at)
       VALUES (?, ?, ?, ?, ?, NULL)`,
    )
      .bind(
        generateId(),
        auth.account.id,
        groupId,
        now,
        body.textVersion?.trim() || DEFAULT_VOICE_CONSENT_VERSION,
      )
      .run();
  }

  if (!body.videoConsent) await discardPreparedCalls(c.env, { launcherId: auth.account.id, groupId });
  refreshPreparedCallsInBackground(c.env, executionCtxOrNull(c), auth.account.id);

  return c.json({ ok: true, groupId, videoConsent: body.videoConsent, updatedAt: now });
});

app.post("/api/onboarding/avatar", async (c) => {
  const auth = await requireAuth(c);
  if (!auth) {
    return c.json({ error: "Authentication required" }, 401);
  }

  const form = await c.req.formData().catch(() => null);
  if (!form) {
    return c.json({ error: "Multipart form data with a photo is required" }, 400);
  }

  // Only a photo is used for the face model; no video is requested or accepted.
  const photoEntry = form.get("photo");
  if (
    !photoEntry ||
    typeof photoEntry === "string" ||
    typeof (photoEntry as File).arrayBuffer !== "function" ||
    (photoEntry as File).size === 0
  ) {
    return c.json({ error: "A non-empty photo is required" }, 400);
  }
  const photoFile = photoEntry as File;
  const mimeType = (photoFile.type || "image/jpeg").toLowerCase();
  if (!mimeType.startsWith("image/")) {
    return c.json({ error: "Face sample must be a photo (image file)" }, 400);
  }
  if (photoFile.size > 10 * 1024 * 1024) {
    return c.json({ error: "Photo must be under 10 MB" }, 400);
  }

  const now = nowMs();
  const avatarId = generateId();
  const ext = mimeType === "image/png" ? "png" : mimeType === "image/webp" ? "webp" : "jpg";
  const kvKey = `avatar-samples/${auth.account.id}/${avatarId}.${ext}`;
  const bytes = await photoFile.arrayBuffer();

  await putMedia(c.env.MEDIA_KV, kvKey, bytes, mimeType, {
    accountId: auth.account.id,
  });

  // Calls prepared from the previous face must not outlive it.
  await discardPreparedCalls(c.env, { launcherId: auth.account.id });

  const replaced = await c.env.DB.prepare(
    "SELECT anam_avatar_id FROM avatar_clones WHERE account_id = ? AND deleted_at IS NULL",
  )
    .bind(auth.account.id)
    .all<{ anam_avatar_id: string | null }>();
  await c.env.DB.prepare(
    "UPDATE avatar_clones SET status = 'deleted', deleted_at = ? WHERE account_id = ? AND deleted_at IS NULL",
  )
    .bind(now, auth.account.id)
    .run();

  await c.env.DB.prepare(
    `INSERT INTO avatar_clones (id, account_id, provider, sample_kv_key, mime_type, status, created_at, deleted_at)
     VALUES (?, ?, ?, ?, ?, 'ready', ?, NULL)`,
  )
    .bind(avatarId, auth.account.id, anamEnabled(c.env) ? "anam" : "sync-so", kvKey, mimeType, now)
    .run();

  if (anamEnabled(c.env)) {
    const ctx = executionCtxOrNull(c);
    const account = auth.account;
    const setup = async () => {
      await deleteAnamAvatarsFor(c.env, replaced.results.map((r) => r.anam_avatar_id));
      // Start building this face's Anam avatar (and voice) now, so the first
      // video call does not have to wait for it.
      await ensureAnamAvatar(c.env, null, account.name, avatarId);
      const voice = await getLatestVoiceClone(c.env.DB, account.id);
      if (voice?.status === "ready") await ensureAnamVoice(c.env, null, account.name, voice.id);
    };
    if (ctx) ctx.waitUntil(setup().catch((err) => console.error("[anam] setup failed:", err)));
    else await setup();
  }
  // Demo: start preparing this person's call to the demo owner right away.
  refreshPreparedCallsInBackground(c.env, executionCtxOrNull(c), auth.account.id);

  return c.json({
    ok: true,
    avatarId,
    avatarCloneStatus: "ready",
    hasAvatarClone: true,
    mimeType,
  });
});

app.delete("/api/avatar", async (c) => {
  const auth = await requireAuth(c);
  if (!auth) {
    return c.json({ error: "Authentication required" }, 401);
  }

  const now = nowMs();
  await c.env.DB.prepare(
    "UPDATE video_consents SET revoked_at = ? WHERE account_id = ? AND revoked_at IS NULL",
  )
    .bind(now, auth.account.id)
    .run();

  const activeAvatars = await c.env.DB.prepare(
    "SELECT id, sample_kv_key, anam_avatar_id FROM avatar_clones WHERE account_id = ? AND deleted_at IS NULL",
  )
    .bind(auth.account.id)
    .all<{ id: string; sample_kv_key: string; anam_avatar_id: string | null }>();

  for (const row of activeAvatars.results) {
    await c.env.MEDIA_KV.delete(row.sample_kv_key).catch(() => undefined);
    await deleteAnamAvatarsFor(c.env, [row.anam_avatar_id]);
    await c.env.DB.prepare(
      "UPDATE avatar_clones SET status = 'deleted', deleted_at = ? WHERE id = ?",
    )
      .bind(now, row.id)
      .run();
  }

  // Remove every video generated from this face (lip-sync renders) and turn any
  // of this person's video calls still in the system into plain audio calls.
  const faceCalls = await c.env.DB.prepare(
    `SELECT cl.id, cl.video_kv_key FROM calls cl
     JOIN exercises e ON e.id = cl.exercise_id
     WHERE e.launcher_id = ? AND cl.call_type = 'video'`,
  )
    .bind(auth.account.id)
    .all<{ id: string; video_kv_key: string | null }>();

  for (const row of faceCalls.results) {
    if (row.video_kv_key?.startsWith("call-video-cache/")) {
      await c.env.MEDIA_KV.delete(row.video_kv_key).catch(() => undefined);
    }
    await c.env.DB.prepare(
      `UPDATE calls SET call_type = 'audio', video_kv_key = NULL, video_job_id = NULL,
              video_status = 'none'
       WHERE id = ?`,
    )
      .bind(row.id)
      .run();
  }

  await discardPreparedCalls(c.env, { launcherId: auth.account.id });

  return c.json({
    ok: true,
    deleted: true,
    message: "Face video sample and consent deleted.",
    revokedAt: now,
  });
});

app.delete("/api/voice", async (c) => {
  const auth = await requireAuth(c);
  if (!auth) {
    return c.json({ error: "Authentication required" }, 401);
  }

  const now = nowMs();
  await c.env.DB.prepare(
    "UPDATE voice_consents SET revoked_at = ? WHERE account_id = ? AND revoked_at IS NULL",
  )
    .bind(now, auth.account.id)
    .run();

  const activeClones = await c.env.DB.prepare(
    "SELECT id, voice_id, anam_voice_id FROM voice_clones WHERE account_id = ? AND deleted_at IS NULL",
  )
    .bind(auth.account.id)
    .all<{ id: string; voice_id: string; anam_voice_id: string | null }>();

  let deletedClones = 0;
  for (const clone of activeClones.results) {
    if (clone.voice_id && !clone.voice_id.startsWith("local-")) {
      await deleteVoice(c.env.ELEVENLABS_API_KEY, clone.voice_id);
    }
    await deleteAnamVoicesFor(c.env, [clone.anam_voice_id]);
    await c.env.DB.prepare(
      "UPDATE voice_clones SET status = 'deleted', deleted_at = ? WHERE id = ?",
    )
      .bind(now, clone.id)
      .run();
    deletedClones += 1;
  }

  await discardPreparedCalls(c.env, { launcherId: auth.account.id });

  return c.json({
    ok: true,
    deleted: true,
    message: "Voice data and clone deleted.",
    revokedAt: now,
    deletedClones,
  });
});

app.get("/api/onboarding/interview/questions", async (c) => {
  const auth = await requireAuth(c);
  if (!auth) {
    return c.json({ error: "Authentication required" }, 401);
  }

  const requestedGroupId = c.req.query("groupId")?.trim();
  const groupRow = requestedGroupId
    ? await c.env.DB.prepare(
        `SELECT g.id, g.name, a.name AS owner_name
         FROM groups g
         JOIN group_memberships gm ON gm.group_id = g.id
         JOIN accounts a ON a.id = g.owner_id
         WHERE g.id = ? AND gm.account_id = ?`,
      )
        .bind(requestedGroupId, auth.account.id)
        .first<{ id: string; name: string; owner_name: string }>()
    : await c.env.DB.prepare(
        `SELECT g.id, g.name, a.name AS owner_name
         FROM group_memberships gm
         JOIN groups g ON g.id = gm.group_id
         JOIN accounts a ON a.id = g.owner_id
         WHERE gm.account_id = ?
         ORDER BY gm.joined_at DESC
         LIMIT 1`,
      )
        .bind(auth.account.id)
        .first<{ id: string; name: string; owner_name: string }>();

  const ownerName = groupRow?.owner_name || "Jonas";
  const questions = buildInterviewQuestions(ownerName);

  return c.json({
    groupId: groupRow?.id ?? null,
    groupName: groupRow?.name ?? null,
    ownerName,
    questions,
  });
});

app.get("/api/tts", async (c) => {
  const auth = await requireAuth(c);
  if (!auth) {
    return c.json({ error: "Authentication required" }, 401);
  }

  const text = c.req.query("text")?.trim() ?? "";
  if (!text) {
    return c.json({ error: "text query param is required" }, 400);
  }
  if (text.length > 500) {
    return c.json({ error: "text query param must be 500 characters or fewer" }, 400);
  }

  const requestedVoiceId = c.req.query("voiceId")?.trim() || undefined;
  let allowedVoiceId: string | undefined;
  if (requestedVoiceId) {
    const ownedClone = await c.env.DB.prepare(
      `SELECT voice_id FROM voice_clones
       WHERE account_id = ? AND voice_id = ? AND deleted_at IS NULL AND status = 'ready'
       LIMIT 1`,
    )
      .bind(auth.account.id, requestedVoiceId)
      .first<{ voice_id: string }>();
    if (!ownedClone) {
      return c.json({ error: "Forbidden voiceId" }, 403);
    }
    allowedVoiceId = ownedClone.voice_id;
  }

  const effectiveVoiceId = allowedVoiceId ?? DEFAULT_STOCK_VOICE_ID;
  const cacheKey = `tts-cache/${await sha256Hex(`${effectiveVoiceId}:${text}`)}.mp3`;
  const cached = await getMedia(c.env.MEDIA_KV, cacheKey);
  if (cached) {
    return new Response(cached.data, {
      status: 200,
      headers: {
        "Content-Type": cached.contentType,
        "Cache-Control": "private, max-age=86400",
        "X-TTS-Cache": "HIT",
      },
    });
  }

  const tts = await synthesizeSpeech(c.env.ELEVENLABS_API_KEY, allowedVoiceId, text);
  if (!tts.ok) {
    return new Response(null, {
      status: 204,
      headers: {
        "X-TTS-Fallback": "unconfigured",
      },
    });
  }

  await putMedia(c.env.MEDIA_KV, cacheKey, tts.audio, tts.contentType);

  return new Response(tts.audio, {
    status: 200,
    headers: {
      "Content-Type": tts.contentType,
      "Cache-Control": "private, max-age=86400",
      "X-TTS-Cache": "MISS",
    },
  });
});

app.post("/api/onboarding/interview/answer", async (c) => {
  const auth = await requireAuth(c);
  if (!auth) {
    return c.json({ error: "Authentication required" }, 401);
  }

  const contentType = c.req.header("Content-Type") ?? "";
  let groupId = "";
  let questionIndex = 0;
  let questionText = "";
  let fallbackTranscript = "";
  let audioR2Key: string | null = null;
  let audioMimeType: string | null = null;
  let transcribedText = "";

  if (contentType.includes("multipart/form-data")) {
    const form = await c.req.formData();
    groupId = String(form.get("groupId") ?? "").trim();
    questionIndex = Number.parseInt(String(form.get("questionIndex") ?? "0"), 10) || 0;
    questionText = String(form.get("question") ?? "").trim();
    fallbackTranscript = String(
      form.get("textAnswer") ?? form.get("transcript") ?? form.get("text") ?? "",
    ).trim();

    const maybeFile = form.get("audio") ?? form.get("file");
    if (maybeFile && typeof maybeFile !== "string") {
      const file = maybeFile as File;
      const bytes = await file.arrayBuffer();
      if (bytes.byteLength > 0) {
        audioMimeType = file.type || "audio/webm";
        const ext = parseMimeExtension(audioMimeType, file.name || "answer.webm");
        const resolvedGroup = groupId || "default";
        audioR2Key = `interviews/${auth.account.id}/${resolvedGroup}/q${questionIndex}-${nowMs()}.${ext}`;
        await putMedia(c.env.MEDIA_KV, audioR2Key, bytes, audioMimeType);

        const stt = await transcribeAudio(
          c.env.ELEVENLABS_API_KEY,
          bytes,
          file.name || `answer.${ext}`,
          audioMimeType,
        );
        if (stt.ok && stt.text) {
          transcribedText = stt.text;
        }
      }
    }
  } else {
    const body = await c.req
      .json<{
        groupId?: string;
        questionIndex?: number;
        question?: string;
        textAnswer?: string;
        transcript?: string;
        text?: string;
      }>()
      .catch(() => null);
    groupId = body?.groupId?.trim() ?? "";
    questionIndex = body?.questionIndex ?? 0;
    questionText = body?.question?.trim() ?? "";
    fallbackTranscript = (body?.textAnswer ?? body?.transcript ?? body?.text ?? "").trim();
  }

  if (!groupId) {
    const firstMembership = await c.env.DB.prepare(
      "SELECT group_id FROM group_memberships WHERE account_id = ? ORDER BY joined_at DESC LIMIT 1",
    )
      .bind(auth.account.id)
      .first<{ group_id: string }>();
    groupId = firstMembership?.group_id ?? "";
  }

  if (!groupId) {
    return c.json({ error: "No group membership found" }, 404);
  }

  const interviewMembership = await c.env.DB.prepare(
    "SELECT account_id FROM group_memberships WHERE account_id = ? AND group_id = ?",
  )
    .bind(auth.account.id, groupId)
    .first<{ account_id: string }>();
  if (!interviewMembership) {
    return c.json({ error: "You are not a member of this group" }, 403);
  }

  const finalTranscript = transcribedText || fallbackTranscript;
  if (!finalTranscript && !audioR2Key) {
    return c.json({ error: "Audio recording or text answer is required" }, 400);
  }

  const answerText = finalTranscript || "(voice answer recorded)";

  const existing = await c.env.DB.prepare(
    `SELECT id, answers_json, transcript, context_json, created_at
     FROM interviews
     WHERE account_id = ? AND group_id = ?
     ORDER BY created_at DESC
     LIMIT 1`,
  )
    .bind(auth.account.id, groupId)
    .first<InterviewRow>();

  const now = nowMs();
  const answers = existing
    ? safeJsonParse<InterviewAnswerItem[]>(existing.answers_json, [])
    : [];

  // Starting at questionIndex 0 begins a fresh interview pass so stale clips aren't reused.
  const filtered =
    questionIndex === 0
      ? []
      : answers.filter((a) => a.questionIndex !== questionIndex);
  filtered.push({
    questionIndex,
    question: questionText || `Question ${questionIndex + 1}`,
    transcript: answerText,
    audioR2Key,
    mimeType: audioMimeType,
    createdAt: now,
  });
  filtered.sort((a, b) => a.questionIndex - b.questionIndex);

  const combinedTranscript = filtered.map((a) => a.transcript).join("\n");
  let interviewId = existing?.id;

  if (!interviewId) {
    interviewId = generateId();
    await c.env.DB.prepare(
      `INSERT INTO interviews (id, account_id, group_id, answers_json, transcript, context_json, created_at)
       VALUES (?, ?, ?, ?, ?, '{}', ?)`,
    )
      .bind(interviewId, auth.account.id, groupId, JSON.stringify(filtered), combinedTranscript, now)
      .run();
  } else {
    await c.env.DB.prepare(
      "UPDATE interviews SET answers_json = ?, transcript = ? WHERE id = ?",
    )
      .bind(JSON.stringify(filtered), combinedTranscript, interviewId)
      .run();
  }

  return c.json({
    ok: true,
    interviewId,
    questionIndex,
    transcript: answerText,
    combinedTranscript,
    audioR2Key,
    nextQuestionIndex: null,
    completed: true,
    totalAudioSeconds: filtered.filter((a) => Boolean(a.audioR2Key)).length * 15,
  });
});

app.post("/api/onboarding/interview/finish", async (c) => {
  const auth = await requireAuth(c);
  if (!auth) {
    return c.json({ error: "Authentication required" }, 401);
  }

  const body = await c.req
    .json<{ groupId?: string; transcript?: string }>()
    .catch(() => ({} as { groupId?: string; transcript?: string }));

  let groupId = body?.groupId?.trim();
  if (!groupId) {
    const firstMembership = await c.env.DB.prepare(
      "SELECT group_id FROM group_memberships WHERE account_id = ? ORDER BY joined_at DESC LIMIT 1",
    )
      .bind(auth.account.id)
      .first<{ group_id: string }>();
    groupId = firstMembership?.group_id;
  }

  if (!groupId) {
    return c.json({ error: "No group membership found" }, 404);
  }

  const finishMembership = await c.env.DB.prepare(
    "SELECT account_id FROM group_memberships WHERE account_id = ? AND group_id = ?",
  )
    .bind(auth.account.id, groupId)
    .first<{ account_id: string }>();
  if (!finishMembership) {
    return c.json({ error: "You are not a member of this group" }, 403);
  }

  const now = nowMs();
  let interview = await c.env.DB.prepare(
    `SELECT id, answers_json, transcript, context_json, created_at
     FROM interviews
     WHERE account_id = ? AND group_id = ?
     ORDER BY created_at DESC
     LIMIT 1`,
  )
    .bind(auth.account.id, groupId)
    .first<InterviewRow>();

  const transcript =
    body?.transcript?.trim() ||
    interview?.transcript ||
    "Our university had a big data leak and I want to prepare my friends.";

  const context = await extractInterviewContext(
    {
      apiKey: c.env.LLM_API_KEY,
      apiUrl: c.env.LLM_API_URL,
      model: c.env.LLM_MODEL,
    },
    transcript,
    auth.account.name,
  );

  if (!interview) {
    const id = generateId();
    await c.env.DB.prepare(
      `INSERT INTO interviews (id, account_id, group_id, answers_json, transcript, context_json, created_at)
       VALUES (?, ?, ?, '[]', ?, ?, ?)`,
    )
      .bind(id, auth.account.id, groupId, transcript, JSON.stringify(context), now)
      .run();
    interview = {
      id,
      account_id: auth.account.id,
      group_id: groupId,
      answers_json: "[]",
      transcript,
      context_json: JSON.stringify(context),
      created_at: now,
    };
  } else {
    await c.env.DB.prepare(
      "UPDATE interviews SET transcript = ?, context_json = ? WHERE id = ?",
    )
      .bind(transcript, JSON.stringify(context), interview.id)
      .run();
  }

  // Only create a voice clone if active voice consent exists for this group
  const consent = await hasActiveVoiceConsent(c.env.DB, auth.account.id, groupId);
  const voiceCloneStatus: VoiceCloneStartResult = consent
    ? await startVoiceCloneFromInterview(
        c.env,
        executionCtxOrNull(c),
        auth.account,
        interview.answers_json,
        now,
      )
    : { status: "skipped_no_consent", voiceId: null };

  return c.json({
    ok: true,
    interviewId: interview.id,
    context,
    plan: context,
    transcript,
    voiceCloneStatus: voiceCloneStatus.status,
    voiceId: voiceCloneStatus.voiceId,
    voiceClone: voiceCloneStatus,
  });
});

// ============================================================================
// Learn Endpoints
// ============================================================================

async function buildUserLearnState(db: D1Database, accountId: string) {
  const completionsRes = await db
    .prepare("SELECT lesson_slug FROM lesson_completions WHERE account_id = ?")
    .bind(accountId)
    .all<{ lesson_slug: string }>();
  const completedSlugs = new Set(completionsRes.results.map((r) => r.lesson_slug));

  const clone = await getLatestVoiceClone(db, accountId);
  const hasVoiceClone = Boolean(clone && clone.status === "ready");
  const stats = await computeAccountStats(db, accountId);

  const latestInterview = await db
    .prepare(
      "SELECT context_json FROM interviews WHERE account_id = ? ORDER BY created_at DESC LIMIT 1",
    )
    .bind(accountId)
    .first<{ context_json: string }>();
  const ctx = latestInterview
    ? safeJsonParse<InterviewContext | null>(latestInterview.context_json, null)
    : null;

  return buildLearnPayload({
    completedSlugs,
    hasVoiceClone,
    spottingPoints: stats.spottingPoints,
    launcherPoints: stats.launcherPoints,
    hasLaunchedExercise: stats.hasLaunchedExercise,
    hasBeenRevealed: stats.hasBeenRevealed,
    interviewSummary: ctx?.summary ?? null,
  });
}

app.get("/api/learn", async (c) => {
  const auth = await requireAuth(c);
  if (!auth) {
    return c.json({ error: "Authentication required" }, 401);
  }
  const payload = await buildUserLearnState(c.env.DB, auth.account.id);
  return c.json(payload);
});

app.post("/api/learn/:slug/complete", async (c) => {
  const auth = await requireAuth(c);
  if (!auth) {
    return c.json({ error: "Authentication required" }, 401);
  }

  const slug = c.req.param("slug").trim();
  const lesson = findLessonBySlug(slug);
  if (!lesson) {
    return c.json({ error: "Lesson not found" }, 404);
  }

  if (slug === "msn-02-hack-mates") {
    const mod01 = await c.env.DB.prepare(
      "SELECT lesson_slug FROM lesson_completions WHERE account_id = ? AND lesson_slug = 'mod-01-spot-phishing'",
    )
      .bind(auth.account.id)
      .first<{ lesson_slug: string }>();
    if (!mod01) {
      return c.json({ error: "Complete MOD 01 first to unlock MSN 02" }, 403);
    }
  }

  const completeBody = await c.req
    .json<{ answers?: number[]; correctCount?: number }>()
    .catch(() => null);
  if (
    completeBody &&
    typeof completeBody.correctCount === "number" &&
    lesson.questions.length > 0 &&
    completeBody.correctCount < lesson.questions.length
  ) {
    return c.json(
      { error: "Answer all questions correctly to secure this module." },
      400,
    );
  }

  await c.env.DB.prepare(
    `INSERT INTO lesson_completions (account_id, lesson_slug, completed_at)
     VALUES (?, ?, ?)
     ON CONFLICT(account_id, lesson_slug) DO NOTHING`,
  )
    .bind(auth.account.id, slug, nowMs())
    .run();

  const payload = await buildUserLearnState(c.env.DB, auth.account.id);
  return c.json({
    ok: true,
    slug,
    completedSlug: slug,
    secured: true,
    xpAwarded: 25,
    totalXp: payload.xp,
    unlockedModuleSlug: slug === "mod-01-spot-phishing" ? "msn-02-hack-mates" : null,
    ...payload,
  });
});

// ============================================================================
// Practice, Groups, Exercises, Live Bites
// ============================================================================

app.get("/api/practice", async (c) => {
  const auth = await requireAuth(c);
  if (!auth) {
    return c.json({ error: "Authentication required" }, 401);
  }

  const groupsRes = await c.env.DB.prepare(
    `SELECT g.id, g.name, g.description, g.invite_code, g.owner_id,
            a.name AS owner_name, gm.exercise_consented_at
     FROM group_memberships gm
     JOIN groups g ON g.id = gm.group_id
     JOIN accounts a ON a.id = g.owner_id
     WHERE gm.account_id = ?
     ORDER BY gm.joined_at ASC`,
  )
    .bind(auth.account.id)
    .all<{
      id: string;
      name: string;
      description: string;
      invite_code: string;
      owner_id: string;
      owner_name: string;
      exercise_consented_at: number | null;
    }>();

  const requestedGroupId = c.req.query("groupId")?.trim();
  const activeGroupRow =
    (requestedGroupId
      ? groupsRes.results.find((g) => g.id === requestedGroupId)
      : undefined) ?? groupsRes.results[0];

  if (!activeGroupRow) {
    return c.json({
      groups: [],
      activeGroup: null,
      members: [],
      attackLog: [],
      ranking: [],
      recommendedScenario: "university-account-reverification",
      canUseVoiceCall: false,
    });
  }

  await materializeSimulatedOutcomes(c.env.DB, activeGroupRow.id);

  const membersRes = await c.env.DB.prepare(
    `SELECT a.id, a.name, a.email, a.is_simulated, gm.joined_at, gm.exercise_consented_at
     FROM group_memberships gm
     JOIN accounts a ON a.id = gm.account_id
     WHERE gm.group_id = ?
     ORDER BY a.is_simulated ASC, gm.joined_at ASC`,
  )
    .bind(activeGroupRow.id)
    .all<{
      id: string;
      name: string;
      email: string;
      is_simulated: number;
      joined_at: number;
      exercise_consented_at: number | null;
    }>();

  const voiceConsentsRes = await c.env.DB.prepare(
    `SELECT account_id FROM voice_consents WHERE group_id = ? AND revoked_at IS NULL`,
  )
    .bind(activeGroupRow.id)
    .all<{ account_id: string }>();
  const voiceConsentedIds = new Set(voiceConsentsRes.results.map((r) => r.account_id));

  const members = membersRes.results.map((m) => ({
    id: m.id,
    name: m.name,
    email: m.email,
    firstName: firstNameOf(m.name),
    isSimulated: m.is_simulated === 1,
    isOwner: m.id === activeGroupRow.owner_id,
    isSelf: m.id === auth.account.id,
    exerciseConsent: m.exercise_consented_at !== null,
    exerciseConsented: m.exercise_consented_at !== null,
    voiceConsent: voiceConsentedIds.has(m.id),
    voiceConsented: voiceConsentedIds.has(m.id),
  }));

  // Attack log obeying GLOSSARY privacy rules:
  // Every member sees reported or revealed outcomes (non-test); pending and test runs visible only to launcher.
  const logRes = await c.env.DB.prepare(
    `SELECT e.id AS exercise_id, e.launcher_id, la.name AS launcher_name,
            e.scenario, e.channels, e.is_test_run, e.created_at,
            em.id AS message_id, em.recipient_id, ra.name AS recipient_name,
            em.delivery_status, em.outcome, em.revealed_at, em.reported_at,
            c.status AS call_status
     FROM exercise_messages em
     JOIN exercises e ON e.id = em.exercise_id
     JOIN accounts la ON la.id = e.launcher_id
     JOIN accounts ra ON ra.id = em.recipient_id
     LEFT JOIN calls c ON c.exercise_id = e.id AND c.recipient_id = em.recipient_id
     WHERE e.group_id = ?
       AND (
         e.launcher_id = ?
         OR (e.is_test_run = 0 AND em.outcome IN ('clicked', 'reported'))
       )
     ORDER BY e.created_at DESC, ra.name ASC`,
  )
    .bind(activeGroupRow.id, auth.account.id)
    .all<{
      exercise_id: string;
      launcher_id: string;
      launcher_name: string;
      scenario: string;
      channels: string;
      is_test_run: number;
      created_at: number;
      message_id: string;
      recipient_id: string;
      recipient_name: string;
      delivery_status: string;
      outcome: ExerciseOutcome;
      revealed_at: number | null;
      reported_at: number | null;
      call_status: string | null;
    }>();

  // Compute group ranking from non-test exercise messages
  const groupMessagesRes = await c.env.DB.prepare(
    `SELECT e.launcher_id, em.recipient_id, em.outcome
     FROM exercise_messages em
     JOIN exercises e ON e.id = em.exercise_id
     WHERE e.group_id = ? AND e.is_test_run = 0`,
  )
    .bind(activeGroupRow.id)
    .all<{ launcher_id: string; recipient_id: string; outcome: ExerciseOutcome }>();

  const spottingMap = new Map<string, number>();
  const launcherMap = new Map<string, number>();
  for (const row of groupMessagesRes.results) {
    if (row.outcome === "reported") {
      spottingMap.set(row.recipient_id, (spottingMap.get(row.recipient_id) ?? 0) + 1);
    } else if (row.outcome === "clicked") {
      launcherMap.set(row.launcher_id, (launcherMap.get(row.launcher_id) ?? 0) + 1);
    }
  }

  const ranking = members
    .map((m) => {
      const spottingPoints = spottingMap.get(m.id) ?? 0;
      const launcherPoints = launcherMap.get(m.id) ?? 0;
      const totalPoints = spottingPoints + launcherPoints;
      return {
        accountId: m.id,
        name: m.name,
        isSimulated: m.isSimulated,
        spottingPoints,
        spottedCount: spottingPoints,
        launcherPoints,
        totalPoints,
        xp: totalPoints * 10,
        isMe: m.id === auth.account.id,
      };
    })
    .sort(
      (a, b) =>
        b.totalPoints - a.totalPoints ||
        b.spottingPoints - a.spottingPoints ||
        a.name.localeCompare(b.name),
    );

  let voiceClone = await getLatestVoiceClone(c.env.DB, auth.account.id);
  const myVoiceConsent = voiceConsentedIds.has(auth.account.id);
  // Accounts that consented after their interview (before late consent cloned
  // on its own) have recordings but no clone: build it now. Deleting a voice
  // also revokes consent, so this never brings back a deleted voice.
  if (myVoiceConsent && !voiceClone) {
    const started = await cloneFromLatestInterview(
      c.env,
      executionCtxOrNull(c),
      auth.account,
      activeGroupRow.id,
      nowMs(),
    );
    if (started && started !== "no_audio_samples") {
      voiceClone = await getLatestVoiceClone(c.env.DB, auth.account.id);
    }
  }
  const latestInterview = await c.env.DB.prepare(
    `SELECT context_json FROM interviews WHERE account_id = ? AND group_id = ? ORDER BY created_at DESC LIMIT 1`,
  )
    .bind(auth.account.id, activeGroupRow.id)
    .first<{ context_json: string }>();
  const ctx = latestInterview
    ? safeJsonParse<InterviewContext | null>(latestInterview.context_json, null)
    : null;

  const receivingCount = members.filter((m) => m.exerciseConsent).length;
  const hasVoiceClone = Boolean(voiceClone && voiceClone.status === "ready");
  const avatarClone = await getLatestAvatarClone(c.env.DB, auth.account.id);
  const myVideoConsentRow = await hasActiveVideoConsent(
    c.env.DB,
    auth.account.id,
    activeGroupRow.id,
  );
  const myVideoConsent = Boolean(myVideoConsentRow);
  const hasAvatarClone = Boolean(avatarClone && avatarClone.status === "ready");
  let videoAvatarStatus: "none" | "creating" | "ready" | "failed" = hasAvatarClone ? "ready" : "none";
  if (hasAvatarClone && myVideoConsent && anamEnabled(c.env)) {
    const creds = await resolveAnamCredentials(c.env, executionCtxOrNull(c), auth.account);
    videoAvatarStatus =
      creds.state === "ready" ? "ready" : creds.state === "waiting" ? "creating" : "failed";
  }
  const activeGroupDto = {
    id: activeGroupRow.id,
    name: activeGroupRow.name,
    description: activeGroupRow.description,
    inviteCode: activeGroupRow.invite_code,
    ownerId: activeGroupRow.owner_id,
    ownerName: activeGroupRow.owner_name,
    memberCount: members.length,
    receivingCount,
    isOwner: activeGroupRow.owner_id === auth.account.id,
    exerciseConsent: activeGroupRow.exercise_consented_at !== null,
    voiceConsent: myVoiceConsent,
    videoConsent: myVideoConsent,
  };

  return c.json({
    groups: groupsRes.results.map((g) => ({
      id: g.id,
      name: g.name,
      description: g.description,
      inviteCode: g.invite_code,
      ownerId: g.owner_id,
      ownerName: g.owner_name,
      memberCount: g.id === activeGroupRow.id ? members.length : 1,
      receivingCount: g.id === activeGroupRow.id ? receivingCount : 0,
      isOwner: g.owner_id === auth.account.id,
      exerciseConsent: g.exercise_consented_at !== null,
      voiceConsent: voiceConsentedIds.has(auth.account.id) && g.id === activeGroupRow.id,
      videoConsent: myVideoConsent && g.id === activeGroupRow.id,
    })),
    activeGroup: activeGroupDto,
    members,
    canReceiveExercises: activeGroupRow.exercise_consented_at !== null,
    hasVoiceConsent: myVoiceConsent,
    hasVoiceClone,
    canUseVoiceCall: true,
    voiceCloneStatus: voiceClone?.status ?? "none",
    hasVideoConsent: myVideoConsent,
    hasAvatarClone,
    canUseVideoCall: myVoiceConsent && hasVoiceClone && myVideoConsent && hasAvatarClone,
    avatarCloneStatus: avatarClone?.status ?? "none",
    videoAvatarStatus,
    recommendedScenario:
      ctx?.recommended_scenario ?? "university-account-reverification",
    recommendedChannels: ctx?.recommended_channels ?? ["email", "voice_call"],
    attackLog: logRes.results.map((r) => ({
      id: r.message_id,
      exerciseId: r.exercise_id,
      messageId: r.message_id,
      launcherId: r.launcher_id,
      launcherName: r.launcher_name,
      recipientId: r.recipient_id,
      recipientName: r.recipient_name,
      scenario: r.scenario,
      channels: r.channels,
      isTestRun: r.is_test_run === 1,
      isLauncher: r.launcher_id === auth.account.id,
      deliveryStatus: r.delivery_status,
      callStatus: r.call_status,
      outcome: r.outcome,
      outcomeLabel:
        r.outcome === "clicked"
          ? "Took the bait"
          : r.outcome === "reported"
            ? "Spotted it"
            : "Waiting",
      createdAt: r.created_at,
      timeAgo: "just now",
      revealedAt: r.revealed_at,
      reportedAt: r.reported_at,
    })),
    ranking,
  });
});

app.post("/api/groups", async (c) => {
  const auth = await requireAuth(c);
  if (!auth) {
    return c.json({ error: "Authentication required" }, 401);
  }

  const body = await c.req
    .json<{ name?: string; description?: string; exerciseConsent?: boolean; personalContext?: string }>()
    .catch(() => null);
  const name = body?.name?.trim() ?? "";
  const description = body?.description?.trim() ?? "";
  if (!name) {
    return c.json({ error: "Group name is required" }, 400);
  }

  const now = nowMs();
  const groupId = generateId();
  const inviteCode = generateCode(8);
  const consentedAt = body?.exerciseConsent === false ? null : now;

  await c.env.DB.batch([
    c.env.DB.prepare(
      `INSERT INTO groups (id, name, description, invite_code, owner_id, created_at)
       VALUES (?, ?, ?, ?, ?, ?)`,
    ).bind(groupId, name, description, inviteCode, auth.account.id, now),
    c.env.DB.prepare(
      `INSERT INTO group_memberships (account_id, group_id, joined_at, exercise_consented_at, personal_context)
       VALUES (?, ?, ?, ?, ?)`,
    ).bind(auth.account.id, groupId, now, consentedAt, body?.personalContext?.trim().slice(0, 500) ?? ""),
  ]);

  const createdGroup = {
    id: groupId,
    name,
    description,
    inviteCode,
    ownerId: auth.account.id,
    ownerName: auth.account.name,
    memberCount: 1,
    receivingCount: consentedAt !== null ? 1 : 0,
    exerciseConsent: consentedAt !== null,
  };

  return c.json(
    {
      ok: true,
      ...createdGroup,
      group: createdGroup,
    },
    201,
  );
});

app.post("/api/groups/join", async (c) => {
  const auth = await requireAuth(c);
  if (!auth) {
    return c.json({ error: "Authentication required" }, 401);
  }

  const body = await c.req.json<{ inviteCode?: string; personalContext?: string }>().catch(() => null);
  const code = body?.inviteCode?.trim().toUpperCase() ?? "";
  if (!code) {
    return c.json({ error: "Invite code is required" }, 400);
  }

  const group = await c.env.DB.prepare(
    "SELECT id, name, description, invite_code, owner_id FROM groups WHERE UPPER(invite_code) = ?",
  )
    .bind(code)
    .first<GroupRow>();
  if (!group) {
    return c.json({ error: "Invite code not found" }, 404);
  }

  await c.env.DB.prepare(
    `INSERT INTO group_memberships (account_id, group_id, joined_at, exercise_consented_at, personal_context)
     VALUES (?, ?, ?, NULL, ?)
     ON CONFLICT(account_id, group_id) DO NOTHING`,
  )
    .bind(auth.account.id, group.id, nowMs(), body?.personalContext?.trim().slice(0, 500) ?? "")
    .run();

  const joinedGroup = {
    id: group.id,
    name: group.name,
    description: group.description,
    inviteCode: group.invite_code,
    ownerId: group.owner_id,
  };

  return c.json({
    ok: true,
    ...joinedGroup,
    group: joinedGroup,
  });
});

app.post("/api/exercises", async (c) => {
  const auth = await requireAuth(c);
  if (!auth) {
    return c.json({ error: "Authentication required" }, 401);
  }

  const body = await c.req
    .json<{
      groupId?: string;
      scenario?: string;
      channels?: string[] | string;
      recipientIds?: string[];
      targetIds?: string[];
      isTestRun?: boolean;
    }>()
    .catch(() => null);

  let groupId = body?.groupId?.trim();
  if (!groupId) {
    const firstMembership = await c.env.DB.prepare(
      "SELECT group_id FROM group_memberships WHERE account_id = ? ORDER BY joined_at ASC LIMIT 1",
    )
      .bind(auth.account.id)
      .first<{ group_id: string }>();
    groupId = firstMembership?.group_id;
  }

  if (!groupId) {
    return c.json({ error: "No group found for this account" }, 404);
  }

  const membership = await c.env.DB.prepare(
    `SELECT g.id, g.name
     FROM group_memberships gm
     JOIN groups g ON g.id = gm.group_id
     WHERE gm.account_id = ? AND gm.group_id = ?`,
  )
    .bind(auth.account.id, groupId)
    .first<{ id: string; name: string }>();

  if (!membership) {
    return c.json({ error: "You are not a member of this group" }, 403);
  }

  const scenario = body?.scenario?.trim() || "university-account-reverification";
  const isTestRun = Boolean(body?.isTestRun);
  const rawChannels = Array.isArray(body?.channels)
    ? body.channels
    : typeof body?.channels === "string"
      ? body.channels.split(",")
      : ["email"];
  const normalizedChannelSet = new Set(
    rawChannels.map((ch) => ch.trim().toLowerCase()).filter(Boolean),
  );
  if (normalizedChannelSet.size === 0) {
    normalizedChannelSet.add("email");
  }
  const wantsVideoCall =
    normalizedChannelSet.has("video_call") || normalizedChannelSet.has("video");
  const wantsCall =
    wantsVideoCall ||
    normalizedChannelSet.has("call") ||
    normalizedChannelSet.has("voice_call");
  const channelsString = wantsVideoCall
    ? "email,video_call"
    : wantsCall
      ? "email,call"
      : "email";

  // A clone can only be used with consent for this group; otherwise use the stock voice.
  const voiceConsent = wantsCall
    ? await hasActiveVoiceConsent(c.env.DB, auth.account.id, groupId)
    : null;
  let voiceClone = wantsCall && voiceConsent
    ? await getLatestVoiceClone(c.env.DB, auth.account.id)
    : null;

  // A video call uses the launcher's face, so it always needs explicit consent.
  // Plain voice calls need none: without it they use the stock voice.
  if (wantsVideoCall && !voiceConsent) {
    return c.json(
      { error: "Voice consent is required before launching video-call exercises" },
      400,
    );
  }

  const videoConsent = wantsVideoCall
    ? await hasActiveVideoConsent(c.env.DB, auth.account.id, groupId)
    : null;
  const avatarClone = wantsVideoCall
    ? await getLatestAvatarClone(c.env.DB, auth.account.id)
    : null;

  if (wantsVideoCall && !videoConsent) {
    return c.json(
      { error: "Video consent is required before launching video-call exercises" },
      400,
    );
  }
  if (wantsVideoCall && (!avatarClone || avatarClone.status !== "ready")) {
    return c.json(
      { error: "Upload a short face video sample first before launching a video call." },
      400,
    );
  }

  // Wait briefly if a background voice clone is still finishing
  if (wantsCall && voiceClone?.status === "cloning") {
    for (let attempt = 0; attempt < 10; attempt++) {
      await new Promise((resolve) => setTimeout(resolve, 500));
      voiceClone = await getLatestVoiceClone(c.env.DB, auth.account.id);
      if (!voiceClone || voiceClone.status !== "cloning") {
        break;
      }
    }
  }

  // A video call always speaks in the launcher's own voice, never the stock one.
  if (wantsVideoCall && (voiceClone?.status !== "ready" || !voiceClone.voice_id)) {
    return c.json(
      { error: "Record your voice first: video calls only use your own cloned voice." },
      400,
    );
  }

  // Determine recipients
  type TargetAccount = {
    id: string;
    name: string;
    email: string;
    is_simulated: number;
    personal_context: string;
  };
  let targets: TargetAccount[] = [];

  if (isTestRun) {
    targets = [
      {
        id: auth.account.id,
        name: auth.account.name,
        email: auth.account.email,
        is_simulated: 0,
        personal_context: (await c.env.DB.prepare("SELECT personal_context FROM group_memberships WHERE group_id = ? AND account_id = ?").bind(groupId, auth.account.id).first<{ personal_context: string }>())?.personal_context ?? "",
      },
    ];
  } else {
    const eligibleRes = await c.env.DB.prepare(
      `SELECT a.id, a.name, a.email, a.is_simulated, gm.personal_context
       FROM group_memberships gm
       JOIN accounts a ON a.id = gm.account_id
       WHERE gm.group_id = ?
         AND gm.exercise_consented_at IS NOT NULL
         AND a.id != ?
       ORDER BY a.is_simulated ASC, gm.joined_at ASC`,
    )
      .bind(groupId, auth.account.id)
      .all<TargetAccount>();

    const eligibleMap = new Map(eligibleRes.results.map((r) => [r.id, r]));

    const requestedIds =
      body?.recipientIds && body.recipientIds.length > 0
        ? body.recipientIds
        : body?.targetIds && body.targetIds.length > 0
          ? body.targetIds
          : null;

    if (requestedIds) {
      for (const reqId of requestedIds) {
        const target = eligibleMap.get(reqId);
        if (!target) {
          return c.json(
            {
              error: `Recipient ${reqId} is not a consenting group member`,
            },
            400,
          );
        }
        targets.push(target);
      }
    } else {
      targets = eligibleRes.results;
    }

    if (targets.length === 0) {
      return c.json(
        { error: "No consenting targets available in this group" },
        400,
      );
    }
  }

  const now = nowMs();
  const exerciseId = generateId();

  await c.env.DB.prepare(
    `INSERT INTO exercises (id, group_id, launcher_id, scenario, channels, is_test_run, created_at)
     VALUES (?, ?, ?, ?, ?, ?, ?)`,
  )
    .bind(
      exerciseId,
      groupId,
      auth.account.id,
      scenario,
      channelsString,
      isTestRun ? 1 : 0,
      now,
    )
    .run();

  const groupInfo = await c.env.DB.prepare("SELECT name, description FROM groups WHERE id = ?")
    .bind(groupId)
    .first<{ name: string; description: string }>();
  let simIndex = 0;
  let callCreatedCount = 0;
  const recipientSummaries: Array<{
    messageId: string;
    recipientId: string;
    name: string;
    isSimulated: boolean;
    token: string;
    reportCode: string;
    deliveryStatus: string;
    callStatus: string | null;
  }> = [];

  for (const target of targets) {
    const messageId = generateId();
    const token = generateToken(18);
    const reportCode = generateReportCode();

    // Tailor copy to this group using only the group description (never interview answers).
    let emailCopy: Awaited<ReturnType<typeof generateEmailCopy>> = null;
    if (target.is_simulated !== 1) {
      emailCopy = await generateEmailCopy(
        { apiKey: c.env.DEEPSEEK_API_KEY, model: c.env.DEEPSEEK_EMAIL_MODEL },
        { scenario, groupDescription: groupInfo?.description ?? "", personalContext: target.personal_context },
      );
    }

    const builtEmail = buildExerciseEmail({
      copy: emailCopy,
      fromName: c.env.EMAIL_FROM_NAME,
      fromAddress: c.env.EMAIL_FROM_ADDRESS,
      appBaseUrl: c.env.APP_BASE_URL,
      token,
      reportCode,
      scenario,
      groupDescription: groupInfo?.description ?? "",
    });

    let deliveryStatus: string;
    let simulatedOutcome: ExerciseOutcome | null = null;
    let simulatedOutcomeAt: number | null = null;

    if (target.is_simulated === 1) {
      deliveryStatus = "simulated";
      if (simIndex === 0) {
        simulatedOutcome = "clicked";
        simulatedOutcomeAt = now + SIMULATED_MAYA_DELAY_MS;
      } else if (simIndex === 1) {
        simulatedOutcome = "reported";
        simulatedOutcomeAt = now + SIMULATED_LEO_DELAY_MS;
      }
      simIndex += 1;
    } else {
      const deliveryAddress = await c.env.DB.prepare(
        "SELECT email FROM account_delivery_addresses WHERE account_id = ?",
      )
        .bind(target.id)
        .first<{ email: string }>();
      const sendResult = await sendExerciseEmail(c.env, {
        to: deliveryAddress?.email ?? target.email,
        email: builtEmail,
      });
      deliveryStatus = sendResult.status;
    }

    await c.env.DB.prepare(
      `INSERT INTO exercise_messages (
         id, exercise_id, recipient_id, token, report_code,
         from_name, from_address, subject, body_json, red_flags_json,
         delivery_status, outcome, revealed_at, reported_at,
         simulated_outcome, simulated_outcome_at, found_flags_json
       ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'pending', NULL, NULL, ?, ?, '[]')`,
    )
      .bind(
        messageId,
        exerciseId,
        target.id,
        token,
        reportCode,
        builtEmail.fromName,
        builtEmail.fromAddress,
        builtEmail.subject,
        JSON.stringify(builtEmail.body),
        JSON.stringify(builtEmail.redFlags),
        deliveryStatus,
        simulatedOutcome,
        simulatedOutcomeAt,
      )
      .run();

    let callStatus: string | null = null;

    if (wantsCall && target.is_simulated === 0) {
      const callId = generateId();
      const cloneVoiceId =
        voiceClone && voiceClone.status === "ready" && voiceClone.voice_id
          ? voiceClone.voice_id
          : undefined;
      const effectiveVoiceId = cloneVoiceId ?? DEFAULT_STOCK_VOICE_ID;
      const targetFirstName = firstNameOf(target.name);
      const callHash = await sha256Hex(
        `call-v2|${effectiveVoiceId}|${auth.account.name}|${targetFirstName}|${membership.name}|${scenario}|${groupInfo?.description ?? ""}|${target.personal_context}`,
      );
      const callCacheKey = `call-tts-cache/${effectiveVoiceId}/${callHash}.mp3`;
      // Demo: the call to the demo owner may already be prepared (script, audio
      // and lip-synced video rendered after onboarding), so it can ring at once.
      const prepared = await findPreparedCall(c.env, {
        launcherId: auth.account.id,
        recipientId: target.id,
        groupId,
        avatarCloneId: wantsVideoCall ? (avatarClone?.id ?? null) : null,
        voiceCloneId: cloneVoiceId && voiceClone ? voiceClone.id : null,
        contextHash: await preparedCallContextHash({
          launcherName: auth.account.name,
          targetFirstName,
          groupName: groupInfo?.name ?? membership.name,
          groupDescription: groupInfo?.description ?? "",
          personalContext: target.personal_context ?? "",
        }),
      });
      const cachedCall = prepared ? null : await getMedia(c.env.MEDIA_KV, callCacheKey);

      let script: string;
      let audioR2Key: string | null = null;

      if (prepared?.script) {
        script = prepared.script;
        audioR2Key = prepared.audio_kv_key;
        callStatus = "pending";
      } else if (cachedCall && cachedCall.metadata?.script) {
        script = cachedCall.metadata.script;
        audioR2Key = callCacheKey;
        callStatus = "pending";
      } else {
        script = await generateCallScript(
          {
            apiKey: c.env.LLM_API_KEY,
            apiUrl: c.env.LLM_API_URL,
            model: c.env.LLM_MODEL,
          },
          {
            launcherName: auth.account.name,
            targetFirstName,
            groupName: groupInfo?.name ?? membership.name,
            groupDescription: groupInfo?.description ?? "",
            personalContext: target.personal_context,
          },
        );

        if (c.env.ELEVENLABS_API_KEY?.trim()) {
          const tts = await synthesizeSpeech(
            c.env.ELEVENLABS_API_KEY,
            cloneVoiceId,
            toSpeechWithPauses(script),
          );
          if (tts.ok) {
            audioR2Key = callCacheKey;
            await putMedia(c.env.MEDIA_KV, callCacheKey, tts.audio, tts.contentType, {
              script,
            });
            callStatus = "pending";
          } else {
            // Keep call deliverable with captions even if TTS quota/API errors
            callStatus = "pending";
          }
        } else {
          callStatus = "pending";
        }
      }

      let videoKvKey: string | null = null;
      let videoJobId: string | null = null;
      let videoStatus: "none" | "generating" | "ready" | "failed" | "realtime" = "none";
      let anamAvatarId: string | null = null;
      let anamVoiceId: string | null = null;

      if (wantsVideoCall && avatarClone) {
        if (anamRealtimeEnabled(c.env)) {
          // Real-time WebRTC mode: snapshot the ready Anam avatar + voice ids and ring
          // immediately instead of waiting 45-60s for a batch MP4 render. If avatar or
          // voice setup is still running, the call rings as audio (see callType below).
          const creds = await resolveAnamCredentials(
            c.env,
            executionCtxOrNull(c),
            auth.account,
          );
          if (creds.state === "ready") {
            videoStatus = "realtime";
            anamAvatarId = creds.avatarId;
            anamVoiceId = creds.voiceId;
          } else {
            const reason = creds.state === "waiting" ? "avatar/voice setup still in progress" : creds.reason;
            console.warn(`[anam-realtime] call ${callId}: ${reason}; ringing as audio call`);
          }
        } else {
          // A lip-synced render is the video. If the configured provider can't make
          // one, the call rings as a plain audio call (no video from the face photo).
          // Only with lip-sync switched off is the raw face clip the video by design.
          if (prepared?.video_kv_key) {
            videoKvKey = prepared.video_kv_key;
            videoStatus = "ready";
          } else if (prepared?.status === "rendering" && prepared.video_job_id) {
            // Prepared render still running: ring as soon as it finishes.
            videoJobId = prepared.video_job_id;
            videoStatus = "generating";
          } else if (!lipSyncProviderConfigured(c.env)) {
            console.warn(
              `[lipsync] call ${callId}: skipped, provider not configured (LIPSYNC_PROVIDER=${c.env.LIPSYNC_PROVIDER ?? "unset"}); using raw face clip`,
            );
            videoKvKey = avatarClone.sample_kv_key;
            videoStatus = "ready";
          } else if (getLipSyncProvider(c.env) === "anam") {
            // The launcher's own face photo and voice clone, set up in Anam once.
            // The call rings only after the render is done (or gives up).
            const attempt = await tryStartAnamJob(
              c.env,
              executionCtxOrNull(c),
              { id: callId, script },
              auth.account,
            );
            if (attempt.state === "started") {
              videoJobId = attempt.jobId;
              videoStatus = "generating";
            } else if (attempt.state === "waiting") {
              videoStatus = "generating";
            } else {
              console.warn(`[lipsync] call ${callId}: anam unavailable (${attempt.reason}); ringing as audio call`);
            }
          } else if (!lipSyncAllowedFor(c.env, auth.account.email)) {
            console.warn(
              `[lipsync] call ${callId}: skipped, launcher is not ANAM_OWNER_EMAIL; ringing as audio call`,
            );
          } else {
            let job: Awaited<ReturnType<typeof createLipSyncJob>> | null = null;
            if (lipSyncNeedsPublicMedia(c.env)) {
              // sync / replicate: the provider downloads the face clip + TTS audio
              // from us, so we need public, signed media URLs and real TTS audio.
              const signingSecret = getMediaSigningSecret(c.env);
              if (
                audioR2Key &&
                signingSecret !== null &&
                isPubliclyReachableBaseUrl(c.env.APP_BASE_URL)
              ) {
                const [signedVideoUrl, signedAudioUrl] = await Promise.all([
                  createSignedMediaUrl(c.env, signingSecret, avatarClone.sample_kv_key),
                  createSignedMediaUrl(c.env, signingSecret, audioR2Key),
                ]);
                job = await createLipSyncJob(c.env, {
                  videoUrl: signedVideoUrl,
                  audioUrl: signedAudioUrl,
                });
              } else {
                console.warn(
                  `[lipsync] call ${callId}: skipped, missing prerequisite (tts audio=${Boolean(audioR2Key)}, MEDIA_SIGNING_SECRET=${signingSecret !== null}, public base url=${isPubliclyReachableBaseUrl(c.env.APP_BASE_URL)}); ringing as audio call`,
                );
              }
            } else {
              // anam: renders from the script against a pre-created avatar + voice
              // and never fetches from us — works even on a non-public backend.
              job = await createLipSyncJob(c.env, {
                script,
                idempotencyKey: callId,
              });
            }
            if (job?.ok) {
              videoJobId = job.jobId;
              videoStatus = "generating";
            } else if (job) {
              console.error(`[lipsync] call ${callId}: job creation failed: ${job.error}; ringing as audio call`);
            }
          }
        }
      }

      // A video call that got no video (and none on the way) rings as audio.
      const callType =
        wantsVideoCall && (videoKvKey || videoStatus === "generating" || videoStatus === "realtime")
          ? "video"
          : "audio";

      await c.env.DB.prepare(
        `INSERT INTO calls (
           id, exercise_id, recipient_id, caller_name, script, audio_r2_key,
           call_type, video_kv_key, video_job_id, video_status, anam_avatar_id, anam_voice_id,
           status, created_at, answered_at
         ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NULL)`,
      )
        .bind(
          callId,
          exerciseId,
          target.id,
          auth.account.name,
          script,
          audioR2Key,
          callType,
          videoKvKey,
          videoJobId,
          videoStatus,
          anamAvatarId,
          anamVoiceId,
          callStatus,
          nowMs(),
        )
        .run();

      callCreatedCount += 1;
      // A call that is still rendering rings (and pushes) once its video resolves.
      if (videoStatus !== "generating") {
        await notifyIncomingCall(c.env, target.id, callId);
      }
    }

    recipientSummaries.push({
      messageId,
      recipientId: target.id,
      name: target.name,
      isSimulated: target.is_simulated === 1,
      token,
      reportCode,
      deliveryStatus,
      callStatus,
    });
  }

  const firstDelivery = recipientSummaries[0]?.deliveryStatus ?? "sent";
  return c.json(
    {
      ok: true,
      exerciseId,
      isTestRun,
      deliveryStatus: firstDelivery,
      recipientCount: recipientSummaries.length,
      testToken: isTestRun ? (recipientSummaries[0]?.token ?? null) : null,
      exercise: {
        id: exerciseId,
        groupId,
        scenario,
        channels: channelsString,
        isTestRun,
        createdAt: now,
      },
      callCreatedCount,
      recipients: recipientSummaries,
    },
    201,
  );
});

app.get("/api/results/:exerciseId/live", async (c) => {
  const auth = await requireAuth(c);
  if (!auth) {
    return c.json({ error: "Authentication required" }, 401);
  }

  const exerciseId = c.req.param("exerciseId").trim();
  const exercise = await c.env.DB.prepare(
    "SELECT id, group_id, launcher_id, scenario, channels, is_test_run, created_at FROM exercises WHERE id = ?",
  )
    .bind(exerciseId)
    .first<ExerciseRow>();

  if (!exercise) {
    return c.json({ error: "Exercise not found" }, 404);
  }
  if (exercise.launcher_id !== auth.account.id) {
    return c.json({ error: "Only the launcher can view live pending results" }, 403);
  }

  await materializeSimulatedOutcomes(c.env.DB, undefined, exerciseId);
  await resolveRenderingVideoCalls(c.env, { exerciseId }, executionCtxOrNull(c));

  const rows = await c.env.DB.prepare(
    `SELECT em.id, em.recipient_id, a.name, a.is_simulated, em.outcome,
            em.delivery_status, em.revealed_at, em.reported_at,
            c.status AS call_status
     FROM exercise_messages em
     JOIN accounts a ON a.id = em.recipient_id
     LEFT JOIN calls c ON c.exercise_id = em.exercise_id AND c.recipient_id = em.recipient_id
     WHERE em.exercise_id = ?
     ORDER BY a.is_simulated ASC, a.name ASC`,
  )
    .bind(exerciseId)
    .all<{
      id: string;
      recipient_id: string;
      name: string;
      is_simulated: number;
      outcome: ExerciseOutcome;
      delivery_status: string;
      revealed_at: number | null;
      reported_at: number | null;
      call_status: string | null;
    }>();

  const totalCount = rows.results.length;
  let fellCount = 0;
  let spottedCount = 0;
  let pendingCount = 0;

  const groupRow = await c.env.DB.prepare("SELECT name FROM groups WHERE id = ?")
    .bind(exercise.group_id)
    .first<{ name: string }>();

  const recipients = rows.results.map((r) => {
    if (r.outcome === "clicked") fellCount += 1;
    else if (r.outcome === "reported") spottedCount += 1;
    else pendingCount += 1;

    const statusText =
      r.outcome === "clicked"
        ? "took the bait"
        : r.outcome === "reported"
          ? "spotted it"
          : "waiting...";

    return {
      messageId: r.id,
      accountId: r.recipient_id,
      recipientId: r.recipient_id,
      name: r.name,
      firstName: firstNameOf(r.name),
      isSimulated: r.is_simulated === 1,
      outcome: r.outcome,
      statusText,
      deliveryStatus: r.delivery_status,
      callStatus: r.call_status,
      revealedAt: r.revealed_at,
      reportedAt: r.reported_at,
    };
  });

  return c.json({
    exerciseId,
    groupName: groupRow?.name ?? "Uni crew",
    scenario: exercise.scenario,
    totalCount,
    hookedCount: fellCount,
    fellCount,
    spottedCount,
    pendingCount,
    allFinal: pendingCount === 0,
    headline: `${fellCount} of ${totalCount} friends fell for it`,
    recipients,
  });
});

// ============================================================================
// In-App Incoming Call Polling & Audio
// ============================================================================

app.put("/api/push-device", async (c) => {
  const auth = await requireAuth(c);
  if (!auth) return c.json({ error: "Authentication required" }, 401);
  const body = await c.req.json<{ token?: unknown }>().catch(() => null);
  const token = typeof body?.token === "string" ? body.token.trim() : "";
  if (!token || token.length > 4096) return c.json({ error: "Invalid device token" }, 400);
  await c.env.DB.prepare(
    "INSERT INTO push_devices (token, account_id, updated_at) VALUES (?, ?, ?) ON CONFLICT(token) DO UPDATE SET account_id = excluded.account_id, updated_at = excluded.updated_at",
  ).bind(token, auth.account.id, nowMs()).run();
  return c.json({ ok: true });
});

app.delete("/api/push-device", async (c) => {
  const auth = await requireAuth(c);
  if (!auth) return c.json({ error: "Authentication required" }, 401);
  const body = await c.req.json<{ token?: unknown }>().catch(() => null);
  if (typeof body?.token !== "string" || !body.token.trim()) return c.json({ error: "Invalid device token" }, 400);
  await c.env.DB.prepare("DELETE FROM push_devices WHERE token = ? AND account_id = ?")
    .bind(body.token.trim(), auth.account.id).run();
  return c.json({ ok: true });
});

app.get("/api/calls/pending", async (c) => {
  const auth = await requireAuth(c);
  if (!auth) {
    return c.json({ error: "Authentication required" }, 401);
  }

  const now = nowMs();

  // 1) Resolve renders still in flight. Calls do not ring while rendering.
  await resolveRenderingVideoCalls(c.env, { recipientId: auth.account.id }, executionCtxOrNull(c));
  // The launcher's phone polls here too, which keeps their prepared demo call moving.
  refreshPreparedCallsInBackground(c.env, executionCtxOrNull(c), auth.account.id);

  // 2) Expire stale ringing calls (never ones still rendering).
  const cutoff = now - CALL_EXPIRY_MS;
  await c.env.DB.prepare(
    `UPDATE calls SET status = 'missed'
     WHERE recipient_id = ? AND status = 'pending' AND created_at < ?
       AND NOT (call_type = 'video' AND video_status = 'generating')`,
  )
    .bind(auth.account.id, cutoff)
    .run();

  const call = await c.env.DB.prepare(
    `SELECT id, exercise_id, recipient_id, caller_name, script, audio_r2_key,
            call_type, video_kv_key, video_job_id, video_status, anam_avatar_id, anam_voice_id,
            status, created_at, answered_at
     FROM calls
     WHERE recipient_id = ? AND status = 'pending' AND created_at >= ?
       AND NOT (call_type = 'video' AND video_status = 'generating')
     ORDER BY created_at DESC
     LIMIT 1`,
  )
    .bind(auth.account.id, cutoff)
    .first<CallRow>();

  if (!call) {
    return c.json({ call: null });
  }

  const callGroup = await c.env.DB.prepare(
    `SELECT g.name FROM exercises e JOIN groups g ON g.id = e.group_id WHERE e.id = ?`,
  )
    .bind(call.exercise_id)
    .first<{ name: string }>();

  const isRealtimeVideo =
    call.call_type === "video" &&
    call.video_status === "realtime" &&
    Boolean(call.anam_avatar_id) &&
    Boolean(call.anam_voice_id);
  const isMp4Video = call.call_type === "video" && !isRealtimeVideo && Boolean(call.video_kv_key);
  const deliveryMode: "realtime" | "mp4" | "audio" = isRealtimeVideo
    ? "realtime"
    : isMp4Video
      ? "mp4"
      : "audio";

  return c.json({
    call: {
      id: call.id,
      exerciseId: call.exercise_id,
      callerName: call.caller_name,
      callerInitial: call.caller_name.trim().slice(0, 1).toUpperCase() || "F",
      groupName: callGroup?.name ?? "Uni crew",
      script: call.script,
      callType: isRealtimeVideo || isMp4Video ? "video" : "audio",
      deliveryMode,
      hasAudio: Boolean(call.audio_r2_key),
      audioUrl: call.audio_r2_key ? `/api/calls/${call.id}/audio` : null,
      hasVideo: Boolean(call.video_kv_key),
      videoUrl: call.video_kv_key ? `/api/calls/${call.id}/video` : null,
      videoStatus: call.video_status || "none",
      // A rendered video carries the caller's speech; play its own audio track.
      videoHasVoice: Boolean(call.video_kv_key?.startsWith("call-video-cache/")),
      status: call.status,
      createdAt: call.created_at,
      expiresAt: call.created_at + CALL_EXPIRY_MS,
    },
  });
});

app.post("/api/calls/:id/answer", async (c) => {
  const auth = await requireAuth(c);
  if (!auth) {
    return c.json({ error: "Authentication required" }, 401);
  }

  const callId = c.req.param("id").trim();
  const call = await c.env.DB.prepare(
    `SELECT id, exercise_id, recipient_id, caller_name, script, audio_r2_key,
            call_type, video_status, anam_avatar_id, anam_voice_id, status, created_at, answered_at
     FROM calls WHERE id = ?`,
  )
    .bind(callId)
    .first<CallRow>();

  if (!call) {
    return c.json({ error: "Call not found" }, 404);
  }
  if (call.recipient_id !== auth.account.id) {
    return c.json({ error: "Forbidden" }, 403);
  }

  const now = nowMs();
  if (call.status === "pending" && call.created_at < now - CALL_EXPIRY_MS) {
    await c.env.DB.prepare("UPDATE calls SET status = 'missed' WHERE id = ?")
      .bind(call.id)
      .run();
    return c.json({ error: "Call has expired" }, 409);
  }

  const answered = await c.env.DB.prepare(
    "UPDATE calls SET status = 'answered', answered_at = ? WHERE id = ? AND status = 'pending' AND created_at >= ?",
  )
    .bind(now, call.id, now - CALL_EXPIRY_MS)
    .run();
  if (!answered.meta.changes) return c.json({ error: "Call is no longer pending" }, 409);

  let realtime: { provider: "anam"; sessionToken: string; maxDurationSec: number } | null = null;
  if (
    call.call_type === "video" &&
    call.video_status === "realtime" &&
    call.anam_avatar_id &&
    call.anam_voice_id
  ) {
    const tokenResult = await createAnamSessionToken(c.env, {
      avatarId: call.anam_avatar_id,
      voiceId: call.anam_voice_id,
      personaName: call.caller_name,
    });
    if (tokenResult.ok) {
      realtime = {
        provider: "anam",
        sessionToken: tokenResult.sessionToken,
        maxDurationSec: 45,
      };
    } else {
      console.warn(`[anam-realtime] call ${call.id}: session token failed (${tokenResult.error}); client will fall back to audio`);
    }
  }

  return c.json({
    ok: true,
    id: call.id,
    status: "answered",
    call: {
      id: call.id,
      status: "answered",
      answeredAt: now,
      callerName: call.caller_name,
      script: call.script,
      hasAudio: Boolean(call.audio_r2_key),
      audioUrl: call.audio_r2_key ? `/api/calls/${call.id}/audio` : null,
      realtime,
    },
  });
});

app.post("/api/calls/:id/decline", async (c) => {
  const auth = await requireAuth(c);
  if (!auth) {
    return c.json({ error: "Authentication required" }, 401);
  }

  const callId = c.req.param("id").trim();
  const call = await c.env.DB.prepare(
    "SELECT id, recipient_id FROM calls WHERE id = ?",
  )
    .bind(callId)
    .first<{ id: string; recipient_id: string }>();

  if (!call) {
    return c.json({ error: "Call not found" }, 404);
  }
  if (call.recipient_id !== auth.account.id) {
    return c.json({ error: "Forbidden" }, 403);
  }

  const now = nowMs();
  const declined = await c.env.DB.prepare(
    "UPDATE calls SET status = 'declined', answered_at = ? WHERE id = ? AND status = 'pending' AND created_at >= ?",
  )
    .bind(now, call.id, now - CALL_EXPIRY_MS)
    .run();
  if (!declined.meta.changes) return c.json({ error: "Call is no longer pending" }, 409);

  return c.json({
    ok: true,
    id: call.id,
    status: "declined",
    call: {
      id: call.id,
      status: "declined",
    },
  });
});

app.get("/api/calls/:id/audio", async (c) => {
  const auth = await requireAuth(c);
  if (!auth) {
    return c.json({ error: "Authentication required" }, 401);
  }

  const callId = c.req.param("id").trim();
  const call = await c.env.DB.prepare(
    "SELECT id, recipient_id, audio_r2_key FROM calls WHERE id = ?",
  )
    .bind(callId)
    .first<{ id: string; recipient_id: string; audio_r2_key: string | null }>();

  if (!call) {
    return c.json({ error: "Call not found" }, 404);
  }
  if (call.recipient_id !== auth.account.id) {
    return c.json({ error: "Forbidden" }, 403);
  }
  if (!call.audio_r2_key) {
    return c.json({ error: "No audio stored for this call" }, 404);
  }

  const obj = await getMedia(c.env.MEDIA_KV, call.audio_r2_key);
  if (!obj) {
    return c.json({ error: "Call audio missing from storage" }, 404);
  }

  return new Response(obj.data, {
    status: 200,
    headers: {
      "Content-Type": obj.contentType || "audio/mpeg",
      "Cache-Control": "private, max-age=300",
    },
  });
});

app.get("/api/calls/:id/video", async (c) => {
  const auth = await requireAuth(c);
  if (!auth) {
    return c.json({ error: "Authentication required" }, 401);
  }

  const callId = c.req.param("id").trim();
  const call = await c.env.DB.prepare(
    "SELECT id, recipient_id, video_kv_key FROM calls WHERE id = ?",
  )
    .bind(callId)
    .first<{ id: string; recipient_id: string; video_kv_key: string | null }>();

  if (!call) {
    return c.json({ error: "Call not found" }, 404);
  }
  if (call.recipient_id !== auth.account.id) {
    return c.json({ error: "Forbidden" }, 403);
  }
  if (!call.video_kv_key) {
    return c.json({ error: "No video stored for this call" }, 404);
  }

  const obj = await getMedia(c.env.MEDIA_KV, call.video_kv_key);
  if (!obj) {
    return c.json({ error: "Call video missing from storage" }, 404);
  }

  return new Response(obj.data, {
    status: 200,
    headers: {
      "Content-Type": obj.contentType || "video/mp4",
      "Accept-Ranges": "bytes",
      "Cache-Control": "private, max-age=300",
    },
  });
});

app.get("/api/media/public", async (c) => {
  const kvKey = c.req.query("key")?.trim() || "";
  const exp = c.req.query("exp")?.trim();
  const sig = c.req.query("sig")?.trim();

  const valid = await verifySignedMediaParams(c.env, kvKey, exp, sig);
  if (!valid) {
    return c.json({ error: "Invalid or expired media token" }, 403);
  }

  const obj = await getMedia(c.env.MEDIA_KV, kvKey);
  if (!obj) {
    return c.json({ error: "Media not found" }, 404);
  }

  return new Response(obj.data, {
    status: 200,
    headers: {
      "Content-Type": obj.contentType || "application/octet-stream",
      "Cache-Control": "private, max-age=300",
    },
  });
});

// ============================================================================
// Public Token-Auth Exercise Reveal, Red-Flag Debrief, & Reports
// ============================================================================

app.get("/api/exercise/:token", async (c) => {
  const token = c.req.param("token").trim();
  const row = await c.env.DB.prepare(
    `SELECT em.*, e.group_id, e.launcher_id, e.scenario, e.channels, e.is_test_run,
            la.name AS launcher_name, ra.name AS recipient_name, g.name AS group_name
     FROM exercise_messages em
     JOIN exercises e ON e.id = em.exercise_id
     JOIN accounts la ON la.id = e.launcher_id
     JOIN accounts ra ON ra.id = em.recipient_id
     JOIN groups g ON g.id = e.group_id
     WHERE em.token = ?`,
  )
    .bind(token)
    .first<
      ExerciseMessageRow & {
        group_id: string;
        launcher_id: string;
        scenario: string;
        channels: string;
        is_test_run: number;
        launcher_name: string;
        recipient_name: string;
        group_name: string;
      }
    >();

  if (!row) {
    return c.json({ error: "Exercise not found" }, 404);
  }

  const email = safeJsonParse<EmailBodyStructure | null>(row.body_json, null);
  const redFlags = safeJsonParse<RedFlagItem[]>(row.red_flags_json, []);
  const foundFlags = safeJsonParse<string[]>(row.found_flags_json, []);
  const debrief = getDebriefContent(row.launcher_name);

  const channelsList = row.channels
    .split(",")
    .map((s) => s.trim())
    .filter(Boolean);

  return c.json({
    token: row.token,
    exerciseId: row.exercise_id,
    groupName: row.group_name,
    scenario: row.scenario,
    channels: channelsList,
    channelsRaw: row.channels,
    isTestRun: row.is_test_run === 1,
    launcherName: row.launcher_name,
    recipientName: row.recipient_name,
    outcome: row.outcome,
    alreadyRevealed: row.outcome === "clicked",
    revealedAt: row.revealed_at,
    reportedAt: row.reported_at,
    email,
    redFlags,
    foundFlags,
    foundFlagIds: foundFlags,
    foundCount: foundFlags.length,
    totalFlags: redFlags.length,
    whyItWorked: debrief.cards,
    nextTimeQuestion: debrief.question,
    wrapUpMessage: `+1 point for ${row.launcher_name}, because this fake email fooled you. Now you know what to look for.`,
    debrief,
  });
});

app.post("/api/exercise/:token/reveal", async (c) => {
  const token = c.req.param("token").trim();
  const row = await c.env.DB.prepare(
    `SELECT em.id, em.outcome, em.revealed_at, em.reported_at,
            e.is_test_run, e.channels, la.name AS launcher_name
     FROM exercise_messages em
     JOIN exercises e ON e.id = em.exercise_id
     JOIN accounts la ON la.id = e.launcher_id
     WHERE em.token = ?`,
  )
    .bind(token)
    .first<{
      id: string;
      outcome: ExerciseOutcome;
      revealed_at: number | null;
      reported_at: number | null;
      is_test_run: number;
      channels: string;
      launcher_name: string;
    }>();

  if (!row) {
    return c.json({ error: "Exercise not found" }, 404);
  }

  const now = nowMs();
  let finalOutcome: ExerciseOutcome = row.outcome;
  let revealedAt = row.revealed_at;
  let launcherPointAwarded = false;

  if (row.outcome === "pending") {
    finalOutcome = "clicked";
    revealedAt = now;
    launcherPointAwarded = row.is_test_run === 0;
    await c.env.DB.prepare(
      "UPDATE exercise_messages SET outcome = 'clicked', revealed_at = ? WHERE id = ?",
    )
      .bind(now, row.id)
      .run();
  }

  return c.json({
    ok: true,
    outcome: finalOutcome,
    revealedAt,
    launcherPointAwarded,
    launcherName: row.launcher_name,
    headline: "You got phished!",
    subtitle: row.channels.includes("call")
      ? `${row.launcher_name} got you, with an email and a call in ${row.launcher_name}'s voice.`
      : `${row.launcher_name} got you. No worries, that's what we're here for.`,
    unlockedLessonSlug: "calls-from-friends",
    nextLessonUnlocked: "Calls from friends",
  });
});

app.post("/api/exercise/:token/flag", async (c) => {
  const token = c.req.param("token").trim();
  const body = await c.req
    .json<{ region?: string; regionId?: string }>()
    .catch(() => null);
  const region = (body?.regionId ?? body?.region ?? "").trim();
  if (!region) {
    return c.json({ error: "region is required" }, 400);
  }

  const row = await c.env.DB.prepare(
    "SELECT id, body_json, red_flags_json, found_flags_json FROM exercise_messages WHERE token = ?",
  )
    .bind(token)
    .first<{
      id: string;
      body_json: string;
      red_flags_json: string;
      found_flags_json: string;
    }>();

  if (!row) {
    return c.json({ error: "Exercise not found" }, 404);
  }

  const emailBody = safeJsonParse<EmailBodyStructure | null>(row.body_json, null);
  const redFlags = safeJsonParse<RedFlagItem[]>(row.red_flags_json, []);
  const foundFlags = safeJsonParse<string[]>(row.found_flags_json, []);

  const matchedFlag = redFlags.find((f) => f.region === region);
  if (matchedFlag) {
    if (!foundFlags.includes(region)) {
      foundFlags.push(region);
      await c.env.DB.prepare(
        "UPDATE exercise_messages SET found_flags_json = ? WHERE id = ?",
      )
        .bind(JSON.stringify(foundFlags), row.id)
        .run();
    }
    return c.json({
      ok: true,
      isRedFlag: true,
      region,
      regionId: region,
      reason: matchedFlag.reason,
      foundFlags,
      foundFlagIds: foundFlags,
      foundCount: foundFlags.length,
      totalFlags: redFlags.length,
      canAdvance: foundFlags.length >= Math.min(2, redFlags.length),
    });
  }

  const validNormalRegion = emailBody?.regions?.some((r) => r.id === region);
  if (!validNormalRegion) {
    return c.json({ error: `Unknown email region: ${region}` }, 400);
  }

  return c.json({
    ok: true,
    isRedFlag: false,
    region,
    regionId: region,
    reason: "That one is normal. Keep looking.",
    foundFlags,
    foundFlagIds: foundFlags,
    foundCount: foundFlags.length,
    totalFlags: redFlags.length,
    canAdvance: foundFlags.length >= Math.min(2, redFlags.length),
  });
});

app.post("/api/reports", async (c) => {
  const auth = await requireAuth(c);
  if (!auth) {
    return c.json({ error: "Authentication required" }, 401);
  }

  const body = await c.req
    .json<{ reportCode?: string; code?: string }>()
    .catch(() => null);
  const reportCode = (body?.reportCode ?? body?.code ?? "").trim().toUpperCase();
  if (!reportCode) {
    return c.json({ error: "reportCode is required" }, 400);
  }

  const row = await c.env.DB.prepare(
    `SELECT em.id, em.outcome, em.revealed_at, em.reported_at, e.is_test_run
     FROM exercise_messages em
     JOIN exercises e ON e.id = em.exercise_id
     WHERE UPPER(em.report_code) = ? AND em.recipient_id = ?`,
  )
    .bind(reportCode, auth.account.id)
    .first<{
      id: string;
      outcome: ExerciseOutcome;
      revealed_at: number | null;
      reported_at: number | null;
      is_test_run: number;
    }>();

  if (!row) {
    return c.json({ error: "No exercise found for that report code" }, 404);
  }

  if (row.outcome === "clicked" || row.outcome === "reported") {
    return c.json(
      {
        error:
          row.outcome === "clicked"
            ? "You already opened this exercise before reporting it."
            : "This exercise was already reported.",
        status: row.outcome,
        outcome: row.outcome,
        pointsAwarded: 0,
        spottingPointAwarded: false,
      },
      409,
    );
  }

  const now = nowMs();
  const update = await c.env.DB.prepare(
    "UPDATE exercise_messages SET outcome = 'reported', reported_at = ? WHERE id = ? AND outcome = 'pending'",
  )
    .bind(now, row.id)
    .run();
  if (!update.meta?.changes) {
    return c.json(
      { error: "This exercise was already handled.", pointsAwarded: 0, spottingPointAwarded: false },
      409,
    );
  }

  const awarded = row.is_test_run === 0;
  return c.json({
    ok: true,
    status: "reported",
    outcome: "reported",
    reportedAt: now,
    pointsAwarded: awarded ? 1 : 0,
    spottingPointAwarded: awarded,
    message: awarded
      ? "Nice catch! +1 spotting point."
      : "Test exercise reported (test runs do not award points).",
  });
});

// ============================================================================
// Demo Reset (Operator)
// ============================================================================

app.post("/api/demo/reset", async (c) => {
  if (c.env.DEMO_MODE !== "1") {
    return c.json({ error: "Demo reset is disabled" }, 403);
  }
  const report = await resetDemoState(
    c.env.DB,
    c.env.MEDIA_KV,
    c.env.ELEVENLABS_API_KEY,
  );
  return c.json({
    ok: true,
    message: "Demo reset complete.",
    groupCode: report.inviteCode,
    ...report,
  });
});

// Every minute: advance video calls still rendering. Without this, a call only
// moves on while one of the two phones polls, and the push that wakes the
// recipient is sent only once the video is ready.
export async function resolveAllRenderingVideoCalls(env: Env, ctx: BackgroundCtx | null): Promise<void> {
  const recipients = await env.DB.prepare(
    `SELECT DISTINCT recipient_id FROM calls
     WHERE status = 'pending' AND call_type = 'video' AND video_status = 'generating'
     LIMIT 50`,
  ).all<{ recipient_id: string }>();
  for (const row of recipients.results) {
    try {
      await resolveRenderingVideoCalls(env, { recipientId: row.recipient_id }, ctx);
    } catch (err) {
      console.error("[lipsync] scheduled resolve failed:", err instanceof Error ? err.message : err);
    }
  }
}

export default {
  fetch: app.fetch,
  async scheduled(_controller: unknown, env: Env, ctx: BackgroundCtx) {
    ctx.waitUntil(resolveAllRenderingVideoCalls(env, ctx));
    ctx.waitUntil(
      refreshPreparedCalls(env, ctx).catch((err) =>
        console.error("[prepared-call] scheduled refresh failed:", err instanceof Error ? err.message : err),
      ),
    );
  },
};
