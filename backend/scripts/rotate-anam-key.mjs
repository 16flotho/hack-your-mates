#!/usr/bin/env node
// Switches the production Worker to a new ANAM_API_KEY.
// See docs/ANAM-KEY-ROTATION.md for what this does and why.
//
// Usage (from the repo root, after putting the new key in your .dev.vars):
//   node backend/scripts/rotate-anam-key.mjs --new-account    # key from another Anam account
//   node backend/scripts/rotate-anam-key.mjs --same-account   # rotated key, same Anam account
// Options:
//   --dry-run        run the checks, change nothing
//   --vars <path>    secrets file to read (default: backend/.dev.vars, then .dev.vars)
//
// Steps:
//   1. checks the new key against the Anam API
//   2. checks the optional fallback ANAM_AVATAR_ID / ANAM_VOICE_ID with that key
//   3. uploads ANAM_API_KEY (and the fallback ids that passed) as Worker secrets
//   4. --new-account only: clears ALL per-user Anam ids in D1 (run it once, right
//      after the switch: later runs also clear ids made with the new key), so avatars and
//      voices are re-created under the new account on the next launch
//   5. checks /api/health
// Secret values are never printed.
import { spawnSync } from "node:child_process";
import { existsSync, readFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

const ACCOUNT_ID = process.env.CLOUDFLARE_ACCOUNT_ID || "1b656205ab6ad6920588f2b70b067015";
const D1_ID = "4bdcf02a-f7e1-4a5f-bd4d-9ff1c7ca93d2";
const WORKER = "hackyourmates-backend";
const BASE_URL = "https://fish.unexcellent.com";
const ANAM = "https://api.anam.ai/v1";

const backendDir = join(dirname(fileURLToPath(import.meta.url)), "..");
const repoDir = join(backendDir, "..");
const cfBin = join(backendDir, "node_modules", ".bin", "cf");

const args = process.argv.slice(2);
const has = (flag) => args.includes(flag);
const argValue = (flag) => {
  const i = args.indexOf(flag);
  return i >= 0 ? args[i + 1] : undefined;
};

const dryRun = has("--dry-run");
const newAccount = has("--new-account");
if (newAccount === has("--same-account")) {
  fail("Pass exactly one of --new-account or --same-account.");
}

function fail(message) {
  console.error(`ERROR: ${message}`);
  process.exit(1);
}

function readVars() {
  const candidates = argValue("--vars")
    ? [argValue("--vars")]
    : [join(backendDir, ".dev.vars"), join(repoDir, ".dev.vars")];
  const path = candidates.find((p) => existsSync(p));
  if (!path) fail(`No secrets file found (looked in: ${candidates.join(", ")}).`);
  const vars = {};
  for (const line of readFileSync(path, "utf8").split("\n")) {
    const m = line.match(/^\s*([A-Z0-9_]+)\s*=\s*(.*)$/);
    if (m) vars[m[1]] = m[2].trim().replace(/^(["'])(.*)\1$/, "$2");
  }
  console.log(`Secrets file: ${path}`);
  return vars;
}

async function anamGet(key, path) {
  const res = await fetch(`${ANAM}${path}`, { headers: { Authorization: `Bearer ${key}` } });
  return res.status;
}

function cf(cfArgs, secret) {
  const r = spawnSync(cfBin, cfArgs, {
    encoding: "utf8",
    env: { ...process.env, CLOUDFLARE_ACCOUNT_ID: ACCOUNT_ID },
  });
  let out = `${r.stdout ?? ""}${r.stderr ?? ""}`;
  if (secret) out = out.split(secret).join("<redacted>");
  if (r.status !== 0) fail(`cf ${cfArgs.slice(0, 3).join(" ")} failed:\n${out.slice(-800)}`);
  return out;
}

function d1(sql) {
  const out = cf(["d1", "query", D1_ID, "--sql", sql]);
  const start = out.indexOf("[");
  return JSON.parse(out.slice(start));
}

if (!existsSync(cfBin)) fail("cf CLI missing: run `pnpm --dir backend install` first.");
const vars = readVars();
const key = vars.ANAM_API_KEY;
if (!key) fail("ANAM_API_KEY is empty in the secrets file.");

// 1. The key itself.
const keyStatus = await anamGet(key, "/avatars?perPage=1");
if (keyStatus !== 200) fail(`Anam rejected the new key (GET /avatars -> ${keyStatus}).`);
console.log("✓ New ANAM_API_KEY accepted by Anam");

// 2. Optional fallback ids: only upload the ones that exist under the new key.
const secrets = { ANAM_API_KEY: key };
for (const [name, path] of [
  ["ANAM_AVATAR_ID", "/avatars/"],
  ["ANAM_VOICE_ID", "/voices/"],
]) {
  const id = vars[name];
  if (!id) {
    console.log(`- ${name} not set (optional fallback, skipped)`);
    continue;
  }
  const status = await anamGet(key, path + encodeURIComponent(id));
  if (status === 200) {
    secrets[name] = id;
    console.log(`✓ ${name} exists under the new key`);
  } else {
    console.warn(`! ${name} not found under the new key (${status}); not uploaded. Optional, safe to drop.`);
  }
}

// 3. Worker secrets (one at a time, so secrets missing from the file stay untouched).
for (const [name, value] of Object.entries(secrets)) {
  if (dryRun) {
    console.log(`[dry-run] would upload secret ${name}`);
    continue;
  }
  cf(["workers", "secrets", "update", name, "--script-name", WORKER, "--type", "secret_text", "--text", value], value);
  console.log(`✓ Uploaded secret ${name}`);
}

// 4. Per-user Anam ids belong to the old account: clear them so they are re-created.
if (newAccount) {
  const before = d1(
    `SELECT (SELECT COUNT(*) FROM avatar_clones WHERE anam_avatar_id IS NOT NULL OR anam_status != 'none') AS avatars,
            (SELECT COUNT(*) FROM voice_clones WHERE anam_voice_id IS NOT NULL OR anam_voice_status != 'none') AS voices;`,
  )[0].results[0];
  console.log(`D1 rows with Anam state (assumed old account): ${before.avatars} avatar(s), ${before.voices} voice(s)`);
  if (dryRun) {
    console.log("[dry-run] would clear them");
  } else {
    d1("UPDATE avatar_clones SET anam_avatar_id = NULL, anam_status = 'none', anam_updated_at = NULL;");
    d1("UPDATE voice_clones SET anam_voice_id = NULL, anam_voice_status = 'none', anam_updated_at = NULL;");
    console.log("✓ Cleared per-user Anam ids (re-created on next launch)");
  }
} else {
  console.log("- Same account: per-user Anam avatars/voices kept");
}

// 5. Health.
const health = await fetch(`${BASE_URL}/api/health`).then((r) => r.json()).catch(() => null);
if (!health?.ok) fail("/api/health did not return ok.");
console.log(`✓ ${BASE_URL}/api/health ok`);
console.log(dryRun ? "Dry run finished, nothing changed." : "Done.");
