// Screen detectors: map what a phone is showing (the app's visible texts from
// logcat HYM_SCREEN, plus the foreground package) to a short "what is happening"
// explanation for the audience. Live polling and rehearsal recordings both go
// through `detectScreen`, so anchors must be strings the current app renders
// (see android/.../ui/screens/*.kt).
//
// Order matters: the first match wins, so overlays (incoming call, fish animations)
// come before the screens they sit on top of. `has` entries are strings (substring,
// case-sensitive), RegExps, or arrays of those (every entry must match some text).
// `all` requires every entry, `any` at least one.

export const SCREENS = [
  // ---- Overlays ---------------------------------------------------------------
  {
    id: "call-ringing",
    tone: "coral",
    title: "A mate is calling",
    all: ["Accept", "Decline"],
    bullets: [
      "Rings like a real call",
    ],
  },
  {
    id: "call-live",
    tone: "coral",
    title: "Not your mate",
    any: ["Connecting…", /^\d{2}:\d{2}$/],
    bullets: [
      "AI clone of your mate",
      "Pushes the email",
    ],
  },
  {
    id: "call-ended",
    tone: "coral",
    title: "Call ended",
    any: [/^Call ended$/],
    bullets: [
      "Now check the inbox",
      "Voice + email = trust",
    ],
  },
  {
    id: "phished",
    tone: "coral",
    title: "You got phished!",
    any: ["You got phished!"],
    bullets: [
      "No password collected",
      "Playful, never mocking",
    ],
  },
  {
    id: "reported",
    tone: "teal",
    title: "Dodged the hook!",
    any: ["You dodged the hook!", /^Nice catch!/],
    bullets: [
      "Reported before clicking",
      "+1 point",
    ],
  },
  {
    id: "casting",
    tone: "sun",
    title: "Casting the bait",
    any: ["Casting your bait...", "Bait is in the water."],
    bullets: [
      "Group-tailored emails",
      "Personalized per mate",
    ],
  },
  {
    id: "mission-unlocked",
    tone: "sun",
    title: "Mission unlocked",
    any: [/^MSN 02 unlocked/],
    bullets: ["Learn first, attack second"],
  },

  // ---- Onboarding -------------------------------------------------------------
  {
    id: "welcome",
    tone: "navy",
    title: "Welcome",
    any: ["Phish your friends.", "Got an invite?"],
    bullets: [
      "Private friend groups",
      "Join by invite",
    ],
  },
  {
    id: "join",
    tone: "navy",
    title: "Joining the group",
    any: [/^Checking invite /, "Let my mates test me", "This invite doesn't work"],
    bullets: [
      "Join via invite link",
      "Explicit attack consent",
    ],
  },
  {
    id: "interview",
    tone: "teal",
    title: "Talking to the app",
    any: ["Tell us about you", "Tap and talk naturally", "Tap to finish", "Transcribing...", "Use your voice?", "Clone my voice for group calls"],
    bullets: [
      "AI asks about your life",
      "Answer by voice",
      "Voice clone is opt-in",
    ],
  },
  {
    id: "plan",
    tone: "teal",
    title: "Your training plan",
    any: ["YOUR PLAN", "Training focus", "Scammers will pretend to be"],
    bullets: [
      "Built from the interview",
      "Who scammers would fake",
    ],
  },
  {
    id: "avatar",
    tone: "teal",
    title: "Add a face photo",
    any: ["YOUR AVATAR", "Add a face photo", "FACE PHOTO"],
    bullets: [
      "For real deepfakes",
      "Optional, group only",
    ],
  },

  // ---- Learn ------------------------------------------------------------------
  {
    id: "lesson",
    tone: "teal",
    title: "Mission prep",
    any: [/^QUESTION \d+ \/ \d+$/, [/^(Start|Done)$/, /^(MOD|CH) \d+(\.\d+)?$/], "Learn why", "LEARN WHY", "Remember this", "Leave lesson", "Next question", "Finish lesson"],
    bullets: [
      "Learn the trick first",
      "Unlocks the next mission",
    ],
  },
  {
    id: "learn",
    tone: "teal",
    title: "Train your scam radar",
    any: ["Train your scam radar", "SECURITY BRIEFING", "Loading lessons…", "Couldn't load lessons."],
    bullets: [
      "Unlock one step at a time",
      "Real missions in between",
      "Points for every lesson",
    ],
  },

  // ---- Practice / attack ------------------------------------------------------
  {
    id: "attack",
    tone: "coral",
    title: "Picking the bait",
    any: ["Test on me", "Email + call", "Email + your voice", "Email + video", "Account re-verify", "Refund notice"],
    bullets: [
      "Scenario from the interview",
      "Pick email, call or video",
      "Only opted-in mates",
    ],
  },
  {
    id: "bites",
    idle: true,
    tone: "sun",
    title: "Bait is in the water",
    any: ["LIVE BITES", "FINAL RESULTS", "SENDING...", "Casting the line...", "Waiting for bites…"],
    bullets: [
      "Waiting, spotted, hooked",
      "See who fell for it",
    ],
  },
  {
    id: "debrief-flags",
    tone: "teal",
    title: "Find the red flags",
    any: ["Tap what gives it away", "RED FLAG"],
    bullets: [
      "The exact email",
      "Tap what looks off",
      "Each flag explained",
    ],
  },
  {
    id: "debrief-tricks",
    tone: "teal",
    title: "Why it worked",
    any: ["Why it worked on you", /^TRICK \d+ OF \d+/],
    bullets: [
      "Tricks that fooled you",
      "Specific to this attack",
    ],
  },
  {
    id: "debrief-next",
    tone: "teal",
    title: "Next time",
    any: ["What to do next time", "DEBRIEF COMPLETE", "Go to my plan"],
    bullets: [
      "Practice the safe reaction",
      "+1 point for the attacker",
    ],
  },
  {
    id: "practice",
    tone: "coral",
    title: "Group & ranking",
    any: ["Latest attack", "Ranking", "Launch hack", "View live bites", "Invite friends"],
    bullets: [
      "Who hacked whom",
      "Points for spotting scams",
      "Launch the next attack",
    ],
  },
  {
    id: "voice-settings",
    tone: "navy",
    title: "Your voice, your call",
    any: ["VOICE DATA & CLONE", "Delete my voice"],
    bullets: [
      "See your voice clone",
      "Delete it anytime",
    ],
  },

  // ---- Other apps -------------------------------------------------------------
  {
    id: "mail",
    tone: "coral",
    title: "The phishing email",
    pkg: [/^com\.google\.android\.gm$/, /mail/i],
    bullets: [
      "Real email, real inbox",
      "Fits the group's context",
    ],
  },
  {
    id: "chat",
    tone: "navy",
    title: "The invite arrives",
    pkg: [/whatsapp/i, /messaging/i, /^org\.thoughtcrime\.securesms$/],
    bullets: [
      "Invite link from a mate",
      "Tap it to join",
    ],
  },
  {
    id: "browser",
    tone: "navy",
    title: "Web fallback",
    pkg: [/chrome/i, /browser/i],
    bullets: ["Links work in a browser"],
  },
  {
    id: "home",
    idle: true,
    tone: "navy",
    title: "Standing by",
    pkg: [/launcher/i, /nexuslauncher/i],
    bullets: ["Waiting for the next step"],
  },
  {
    id: "other-app",
    idle: true,
    tone: "navy",
    title: "Outside the app",
    pkg: [/^(?!com\.hackyourmates\.app$)./],
    bullets: ["Not part of the demo"],
  },
];

function matches(entry, text) {
  return typeof entry === "string" ? text.includes(entry) : entry.test(text);
}

// An array entry is a group: each of its entries must match some text.
const hasEntry = (texts, entry) =>
  Array.isArray(entry) ? entry.every((e) => hasEntry(texts, e)) : texts.some((t) => matches(entry, t));

// System screens the app opens mid-flow (camera and photo picker for the face
// photo, the mic permission dialog, the "Open with" chooser for an invite link).
// They keep the current explanation instead of greying the phone out.
const HELPER_PKGS = [
  /camera/i,
  /permissioncontroller/,
  /^com\.android\.intentresolver$/,
  /^android$/,
  /^com\.(google\.)?android\.(providers\.media\.module|documentsui)$/,
];

// The matching screen, or null when nothing matches: the caller keeps its previous
// explanation (see `observe` in deck.js).
export function detectScreen(screen) {
  if (!screen) return null;
  const texts = screen.texts || [];
  const pkg = screen.package || "";
  if (HELPER_PKGS.some((re) => re.test(pkg))) return null;
  for (const s of SCREENS) {
    if (s.pkg) {
      if (s.pkg.some((re) => re.test(pkg))) return s;
      continue;
    }
    if (pkg && pkg !== "com.hackyourmates.app") continue;
    const hit = (e) => hasEntry(texts, e);
    if (s.all && !s.all.every(hit)) continue;
    if (s.any && !s.any.some(hit)) continue;
    return s;
  }
  return null;
}
