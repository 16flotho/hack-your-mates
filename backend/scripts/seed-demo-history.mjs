#!/usr/bin/env node
// Seeds a believable attack history into the "Uni crew" demo group so the
// Practice tab (latest-attack graph, attack log, ranking XP) looks lived-in.
//
// The script only writes a D1 batch file; it never talks to Cloudflare itself.
// Every row id starts with "seed-", and the batch first deletes any earlier
// seed rows, so running it again replaces the history instead of duplicating it.
//
// Usage (from the repo root):
//   node backend/scripts/seed-demo-history.mjs            # build the seed batch
//   node backend/scripts/seed-demo-history.mjs --remove   # build a batch that only removes seed rows
// Then apply the printed file:
//   CLOUDFLARE_ACCOUNT_ID=<account id> pnpm --dir backend exec cf d1 query <database id> --batch @<file>
//
// Expects the default demo accounts (acc-paul, sim-maya, sim-leo, sim-nina,
// sim-jonas) and group grp-unicrew, as restored by POST /api/demo/reset.
// Timestamps are relative to "now", so re-run it before a demo to keep
// "yesterday" fresh.
import { randomBytes } from "node:crypto";
import { writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";

const GROUP = "grp-unicrew";
const NAMES = {
  "acc-paul": "Jonas",
  "sim-maya": "Maya Lind",
  "sim-leo": "Leo Becker",
  "sim-nina": "Nina Patel",
  "sim-jonas": "Lukas Weber",
};
const H = 3600_000;
const D = 24 * H;

const SCENARIOS = {
  "university-account-reverification": {
    fromName: "Northbridge University IT Services",
    fromAddress: "it-support@northbridge-uni-verify.com",
    subject: "Action required: re-verify your student account within 24h",
    paragraphs: [
      "Following the recent security incident, all student accounts must be re-verified.",
      "Accounts that are not confirmed will lose access to email and course portals.",
    ],
    urgency: "Your access will be suspended in 24 hours.",
    cta: "Verify my account",
  },
  "tuition-credit": {
    fromName: "Student Finance Office",
    fromAddress: "finance@northbridge-studentcredit.net",
    subject: "You have a pending tuition credit of EUR 214.50",
    paragraphs: [
      "Our records show an overpayment on your semester contribution.",
      "Confirm your bank details to receive the refund this week.",
    ],
    urgency: "Unclaimed credits expire on Friday.",
    cta: "Claim my credit",
  },
};

// [daysAgo, launcher, scenario, channels, { recipient: outcome }]
// The last entry is the newest attack, so it drives the "Latest attack" graph.
const HISTORY = [
  [12.2, "sim-maya", "tuition-credit", "email", { "acc-paul": "reported", "sim-leo": "clicked", "sim-nina": "reported", "sim-jonas": "clicked" }],
  [9.1, "sim-leo", "university-account-reverification", "email", { "acc-paul": "clicked", "sim-maya": "reported", "sim-jonas": "clicked" }],
  [6.4, "sim-nina", "tuition-credit", "email,voice_call", { "acc-paul": "reported", "sim-maya": "clicked", "sim-leo": "reported", "sim-jonas": "clicked" }],
  [3.3, "sim-jonas", "university-account-reverification", "email", { "acc-paul": "reported", "sim-nina": "clicked", "sim-maya": "reported" }],
  [0.85, "acc-paul", "university-account-reverification", "email,voice_call", { "sim-maya": "clicked", "sim-leo": "reported", "sim-nina": "clicked", "sim-jonas": "reported" }],
];

const REMOVE = [
  { sql: "DELETE FROM exercise_messages WHERE id LIKE 'seed-%'" },
  { sql: "DELETE FROM exercises WHERE id LIKE 'seed-%'" },
];

const hex = (n) => randomBytes(n).toString("hex");
const reportCodeOf = () => randomBytes(4).toString("hex").slice(0, 6).toUpperCase();

function buildSeed(now) {
  const batch = [...REMOVE];
  const points = Object.fromEntries(Object.keys(NAMES).map((k) => [k, 0]));

  HISTORY.forEach(([daysAgo, launcher, scenario, channels, outcomes], i) => {
    const created = Math.round(now - daysAgo * D);
    const exId = `seed-ex-${i + 1}`;
    batch.push({
      sql: "INSERT INTO exercises (id, group_id, launcher_id, scenario, channels, is_test_run, created_at) VALUES (?, ?, ?, ?, ?, 0, ?)",
      params: [exId, GROUP, launcher, scenario, channels, String(created)],
    });
    const s = SCENARIOS[scenario];
    Object.entries(outcomes).forEach(([recipient, outcome], j) => {
      const reportCode = reportCodeOf();
      const greeting = `Hi ${NAMES[recipient].split(" ")[0]},`;
      const body = {
        fromName: s.fromName,
        fromAddress: s.fromAddress,
        subject: s.subject,
        greeting,
        paragraphs: s.paragraphs,
        urgencyText: s.urgency,
        ctaLabel: s.cta,
        ctaTargetUrl: "",
        reportCode,
        regions: [
          { id: "sender", label: "Sender", text: `${s.fromName} <${s.fromAddress}>`, kind: "sender", isRedFlag: true },
          { id: "subject", label: "Subject", text: s.subject, kind: "subject", isRedFlag: false },
          { id: "greeting", label: "Greeting", text: greeting, kind: "greeting", isRedFlag: false },
          { id: "body", label: "Body", text: s.paragraphs.join(" "), kind: "body", isRedFlag: false },
          { id: "urgency", label: "Deadline", text: s.urgency, kind: "urgency", isRedFlag: true },
          { id: "link", label: "Button", text: s.cta, kind: "link", isRedFlag: true },
        ],
      };
      const redFlags = [
        { region: "sender", text: s.fromAddress, reason: "The domain is not the real university domain." },
        { region: "urgency", text: s.urgency, reason: "Artificial deadlines push you to act before you think." },
        { region: "link", text: s.cta, reason: "The button leads to a look-alike login page." },
      ];
      const at = String(created + (1 + j * 2.5) * H);
      batch.push({
        sql: `INSERT INTO exercise_messages (id, exercise_id, recipient_id, token, report_code, from_name, from_address, subject, body_json, red_flags_json, delivery_status, outcome, revealed_at, reported_at, simulated_outcome, simulated_outcome_at, found_flags_json)
              VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NULL, NULL, ?)`,
        params: [
          `seed-msg-${i + 1}-${j + 1}`, exId, recipient, `seed${hex(16)}`, reportCode,
          s.fromName, s.fromAddress, s.subject, JSON.stringify(body), JSON.stringify(redFlags),
          recipient.startsWith("sim-") ? "simulated" : "sent",
          outcome,
          outcome === "clicked" ? at : null,
          outcome === "reported" ? at : null,
          outcome === "reported" ? JSON.stringify(["sender", "urgency"]) : "[]",
        ],
      });
      // Mirrors the ranking in GET /api/practice: +1 per spotted email, +1 per mate a launcher fooled.
      if (outcome === "reported") points[recipient] += 1;
      else if (outcome === "clicked") points[launcher] += 1;
    });
  });

  return { batch, points };
}

const removeOnly = process.argv.includes("--remove");
const file = join(tmpdir(), removeOnly ? "hym-seed-remove.json" : "hym-seed-batch.json");

if (removeOnly) {
  writeFileSync(file, JSON.stringify(REMOVE));
  console.log("Batch removes all seed- exercises and messages.");
} else {
  const { batch, points } = buildSeed(Date.now());
  writeFileSync(file, JSON.stringify(batch));
  console.log(`Batch has ${batch.length} statements. Expected ranking:`);
  for (const [id, p] of Object.entries(points).sort((a, b) => b[1] - a[1])) {
    console.log(`  ${NAMES[id].padEnd(12)} ${String(p * 10).padStart(3)} XP`);
  }
}
console.log(`\nWrote ${file}\nApply with:\n  pnpm --dir backend exec cf d1 query <database id> --batch @${file}`);
