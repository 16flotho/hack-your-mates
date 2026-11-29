import { generateId, hashPassword, nowMs, safeJsonParse } from "./crypto";
import { deleteVoice } from "./elevenlabs";
import { deleteMedia } from "./media";
import type { InterviewAnswerItem } from "./types";

export const DEMO_OWNER_NAME = "Jonas";
export const DEMO_OWNER_EMAIL = "jonashitter@gmail.com";
export const DEMO_OWNER_PASSWORD = "demo-jonas";
/** Earlier seed identity of the demo owner; migrated in place so existing data keeps working. */
const LEGACY_OWNER_EMAILS = ["paul@uni.example"];
export const DEMO_GROUP_NAME = "Uni crew";
export const DEMO_INVITE_CODE = "UNICREW";

const SIMULATED_FRIENDS = [
  { id: "sim-maya", name: "Maya Lind", email: "maya@sim.hackyourmates.local" },
  { id: "sim-leo", name: "Leo Becker", email: "leo@sim.hackyourmates.local" },
  { id: "sim-nina", name: "Nina Patel", email: "nina@sim.hackyourmates.local" },
] as const;

export async function ensureDemoSeeded(db: D1Database): Promise<{
  paulId: string;
  groupId: string;
}> {
  const now = nowMs();

  let owner = await db
    .prepare("SELECT id, name, password_hash FROM accounts WHERE LOWER(email) = ?")
    .bind(DEMO_OWNER_EMAIL)
    .first<{ id: string; name: string; password_hash: string | null }>();

  if (!owner) {
    for (const legacyEmail of LEGACY_OWNER_EMAILS) {
      const legacy = await db
        .prepare("SELECT id, name, password_hash FROM accounts WHERE LOWER(email) = ?")
        .bind(legacyEmail)
        .first<{ id: string; name: string; password_hash: string | null }>();
      if (legacy) {
        await db
          .prepare("UPDATE accounts SET email = ?, name = ?, password_hash = ? WHERE id = ?")
          .bind(DEMO_OWNER_EMAIL, DEMO_OWNER_NAME, await hashPassword(DEMO_OWNER_PASSWORD), legacy.id)
          .run();
        owner = { id: legacy.id, name: DEMO_OWNER_NAME, password_hash: "set" };
        break;
      }
    }
  }

  let paulId: string;
  if (!owner) {
    paulId = "acc-paul";
    const passwordHash = await hashPassword(DEMO_OWNER_PASSWORD);
    await db
      .prepare(
        `INSERT INTO accounts (id, name, email, phone, password_hash, is_simulated, created_at)
         VALUES (?, ?, ?, ?, ?, 0, ?)`,
      )
      .bind(paulId, DEMO_OWNER_NAME, DEMO_OWNER_EMAIL, "+491700000001", passwordHash, now)
      .run();
  } else {
    paulId = owner.id;
    if (!owner.password_hash || owner.name !== DEMO_OWNER_NAME) {
      await db
        .prepare("UPDATE accounts SET name = ?, password_hash = COALESCE(password_hash, ?) WHERE id = ?")
        .bind(DEMO_OWNER_NAME, await hashPassword(DEMO_OWNER_PASSWORD), paulId)
        .run();
    }
  }

  let group = await db
    .prepare("SELECT id FROM groups WHERE invite_code = ?")
    .bind(DEMO_INVITE_CODE)
    .first<{ id: string }>();

  let groupId: string;
  if (!group) {
    groupId = "grp-unicrew";
    await db
      .prepare(
        `INSERT INTO groups (id, name, description, invite_code, owner_id, created_at)
         VALUES (?, ?, ?, ?, ?, ?)`,
      )
      .bind(
        groupId,
        DEMO_GROUP_NAME,
        "TUM university friends practicing against leaked-data phishing and cloned calls.",
        DEMO_INVITE_CODE,
        paulId,
        now,
      )
      .run();
  } else {
    groupId = group.id;
  }

  await db
    .prepare(
      `INSERT INTO group_memberships (account_id, group_id, joined_at, exercise_consented_at)
       VALUES (?, ?, ?, ?)
       ON CONFLICT(account_id, group_id) DO UPDATE SET exercise_consented_at = COALESCE(group_memberships.exercise_consented_at, excluded.exercise_consented_at)`,
    )
    .bind(paulId, groupId, now, now)
    .run();

  for (const friend of SIMULATED_FRIENDS) {
    await db
      .prepare(
        `INSERT INTO accounts (id, name, email, phone, password_hash, is_simulated, created_at)
         VALUES (?, ?, ?, NULL, '!unusable!', 1, ?)
         ON CONFLICT(email) DO UPDATE SET name = excluded.name, is_simulated = 1`,
      )
      .bind(friend.id, friend.name, friend.email, now)
      .run();

    const stored = await db
      .prepare("SELECT id FROM accounts WHERE email = ?")
      .bind(friend.email)
      .first<{ id: string }>();
    const friendId = stored?.id ?? friend.id;

    await db
      .prepare(
        `INSERT INTO group_memberships (account_id, group_id, joined_at, exercise_consented_at)
         VALUES (?, ?, ?, ?)
         ON CONFLICT(account_id, group_id) DO UPDATE SET exercise_consented_at = COALESCE(group_memberships.exercise_consented_at, excluded.exercise_consented_at)`,
      )
      .bind(friendId, groupId, now, now)
      .run();
  }

  return { paulId, groupId };
}

export interface DemoResetReport {
  deletedAccounts: number;
  deletedClones: number;
  deletedExercises: number;
  deletedAudioObjects: number;
  paulId: string;
  groupId: string;
  inviteCode: string;
}

export async function resetDemoState(
  db: D1Database,
  mediaKv: KVNamespace,
  elevenLabsApiKey: string | undefined,
): Promise<DemoResetReport> {
  // Keep only the explicitly seeded accounts, including the simulated friends.
  const defaultEmails = [DEMO_OWNER_EMAIL, ...SIMULATED_FRIENDS.map((friend) => friend.email)];
  const placeholders = defaultEmails.map(() => "?").join(", ");
  const nonPaulAccounts = await db
    .prepare(`SELECT id FROM accounts WHERE LOWER(email) NOT IN (${placeholders})`)
    .bind(...defaultEmails)
    .all<{ id: string }>();

  const nonPaulIds = nonPaulAccounts.results.map((r) => r.id);

  // 2. Delete remote ElevenLabs voice clones for non-owner users
  let deletedClones = 0;
  const activeClones = await db
    .prepare(
      `SELECT vc.id, vc.account_id, vc.voice_id
       FROM voice_clones vc
       JOIN accounts a ON a.id = vc.account_id
       WHERE vc.deleted_at IS NULL AND LOWER(a.email) NOT IN (${placeholders})`,
    )
    .bind(...defaultEmails)
    .all<{ id: string; account_id: string; voice_id: string }>();

  for (const clone of activeClones.results) {
    if (clone.voice_id && !clone.voice_id.startsWith("local-")) {
      const result = await deleteVoice(elevenLabsApiKey, clone.voice_id);
      if (!result.ok) throw new Error(`Could not delete a voice clone: ${result.error}`);
    }
    deletedClones += 1;
  }

  // 3. Collect non-cached audio keys to remove (and cached call keys belonging to deleted non-owner clones)
  const r2Keys = new Set<string>();
  const allCalls = await db
    .prepare("SELECT audio_r2_key FROM calls WHERE audio_r2_key IS NOT NULL")
    .all<{ audio_r2_key: string }>();
  for (const row of allCalls.results) {
    if (row.audio_r2_key && !row.audio_r2_key.startsWith("call-tts-cache/")) {
      r2Keys.add(row.audio_r2_key);
    }
  }

  for (const clone of activeClones.results) {
    if (!clone.voice_id) continue;
    try {
      const listed = await mediaKv.list({ prefix: `call-tts-cache/${clone.voice_id}/` });
      for (const k of listed.keys) {
        r2Keys.add(k.name);
      }
    } catch {
      // Ignore list failure during reset
    }
  }

  if (nonPaulIds.length > 0) {
    const allInterviews = await db
      .prepare("SELECT account_id, answers_json FROM interviews")
      .all<{ account_id: string; answers_json: string }>();
    const nonPaulSet = new Set(nonPaulIds);
    for (const row of allInterviews.results) {
      if (!nonPaulSet.has(row.account_id)) continue;
      const items = safeJsonParse<InterviewAnswerItem[]>(row.answers_json, []);
      for (const item of items) {
        if (item.audioR2Key) r2Keys.add(item.audioR2Key);
      }
    }
  }

  // Face clips of removed accounts, and every video rendered for a call.
  const avatarSamples = await db
    .prepare(
      `SELECT ac.sample_kv_key FROM avatar_clones ac
       JOIN accounts a ON a.id = ac.account_id
       WHERE ac.deleted_at IS NULL AND LOWER(a.email) NOT IN (${placeholders})`,
    )
    .bind(...defaultEmails)
    .all<{ sample_kv_key: string }>();
  for (const row of avatarSamples.results) r2Keys.add(row.sample_kv_key);
  const callVideos = await db
    .prepare("SELECT video_kv_key FROM calls WHERE video_kv_key LIKE 'call-video-cache/%'")
    .all<{ video_kv_key: string }>();
  for (const row of callVideos.results) r2Keys.add(row.video_kv_key);
  // Demo calls rendered ahead of time.
  const prepared = await db
    .prepare("SELECT audio_kv_key, video_kv_key FROM prepared_calls")
    .all<{ audio_kv_key: string | null; video_kv_key: string | null }>();
  for (const row of prepared.results) {
    if (row.audio_kv_key) r2Keys.add(row.audio_kv_key);
    if (row.video_kv_key) r2Keys.add(row.video_kv_key);
  }

  let deletedAudioObjects = 0;
  for (const key of r2Keys) {
    try {
      await deleteMedia(mediaKv, key);
      deletedAudioObjects += 1;
    } catch (err) {
      console.warn(`Failed to delete media key ${key} during demo reset:`, err);
    }
  }

  // 4. Clear all exercise messages, calls, exercises
  const existingExercises = await db
    .prepare("SELECT COUNT(*) as cnt FROM exercises")
    .first<{ cnt: number }>();
  const deletedExercises = existingExercises?.cnt ?? 0;

  await db.batch([
    db.prepare("DELETE FROM calls"),
    db.prepare("DELETE FROM prepared_calls"),
    db.prepare("DELETE FROM exercise_messages"),
    db.prepare("DELETE FROM exercises"),
  ]);

  // 5. Delete non-owner real user data
  for (const accountId of nonPaulIds) {
    await db.batch([
      db.prepare("DELETE FROM sessions WHERE account_id = ?").bind(accountId),
      db.prepare("DELETE FROM group_memberships WHERE account_id = ?").bind(accountId),
      db.prepare("DELETE FROM voice_consents WHERE account_id = ?").bind(accountId),
      db.prepare("DELETE FROM interviews WHERE account_id = ?").bind(accountId),
      db.prepare("DELETE FROM voice_clones WHERE account_id = ?").bind(accountId),
      db.prepare("DELETE FROM video_consents WHERE account_id = ?").bind(accountId),
      db.prepare("DELETE FROM avatar_clones WHERE account_id = ?").bind(accountId),
      db.prepare("DELETE FROM lesson_completions WHERE account_id = ?").bind(accountId),
      db.prepare("DELETE FROM accounts WHERE id = ?").bind(accountId),
    ]);
  }

  // Remove extra groups and their memberships even when owned by a default user.
  await db.batch([
    db.prepare("DELETE FROM group_memberships WHERE group_id IN (SELECT id FROM groups WHERE invite_code != ?)").bind(DEMO_INVITE_CODE),
    db.prepare("DELETE FROM groups WHERE invite_code != ?").bind(DEMO_INVITE_CODE),
  ]);

  // 6. Re-seed the demo owner + Uni crew + 3 simulated friends
  const seeded = await ensureDemoSeeded(db);

  // Ensure the owner's consent is active and clean
  const now = nowMs();
  await db
    .prepare(
      "UPDATE group_memberships SET exercise_consented_at = COALESCE(exercise_consented_at, ?) WHERE account_id = ? AND group_id = ?",
    )
    .bind(now, seeded.paulId, seeded.groupId)
    .run();

  return {
    deletedAccounts: nonPaulIds.length,
    deletedClones,
    deletedExercises,
    deletedAudioObjects,
    paulId: seeded.paulId,
    groupId: seeded.groupId,
    inviteCode: DEMO_INVITE_CODE,
  };
}

export function createDemoSessionId(): string {
  return generateId();
}
