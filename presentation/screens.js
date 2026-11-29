// Screen detectors: map what a phone is showing (visible texts + foreground app,
// read via uiautomator) to a short "what is happening" explanation for the audience.
//
// Order matters: the first match wins, so overlays (incoming call, fish animations)
// come before the screens they sit on top of. `has` takes strings (substring,
// case-sensitive) or RegExps; `all` requires every entry, `any` at least one.
// `detail(texts)` may return a short live line such as "Question 2 of 3".

const find = (texts, re) => texts.map((t) => t.match(re)).find(Boolean);

export const SCREENS = [
  // ---- Overlays ---------------------------------------------------------------
  {
    id: "call-ringing",
    tone: "coral",
    kicker: "INCOMING PRACTICE CALL",
    title: "A friend is calling",
    all: ["Accept", "Decline"],
    bullets: [
      "The attack just landed: the app rings like a real call",
      "Caller is the friend who launched the hack",
      "Voice is an ElevenLabs clone, made from the 30 s interview",
      "Labelled as a practice call, only inside the consenting group",
    ],
    detail: (t) => find(t, /Practice call from (.+?) ·/)?.[1] && `Caller: ${find(t, /Practice call from (.+?) ·/)[1]}`,
  },
  {
    id: "call-live",
    tone: "coral",
    kicker: "LIVE CALL · CLONED VOICE",
    title: "Your friend's voice, not your friend",
    any: ["LIVE CAPTIONS", "Hang up"],
    bullets: [
      "Claude wrote a short script that references the email",
      "Spoken in the attacker's cloned voice (ElevenLabs TTS)",
      "Live captions so the room can follow along",
      "Social proof: “did you get that uni email as well?”",
    ],
  },
  {
    id: "call-ended",
    tone: "coral",
    kicker: "CALL ENDED",
    title: "Now check the inbox…",
    any: [/^Open your mail app/],
    bullets: [
      "The call pointed the target to an email",
      "Voice + email together are far more convincing",
      "Next: the look-alike university email",
    ],
  },
  {
    id: "phished",
    tone: "coral",
    kicker: "OUTCOME · TOOK THE BAIT",
    title: "You got phished!",
    any: ["You got phished!"],
    bullets: [
      "Tapping “Log in” opened the app via a deep link",
      "No credentials were asked for or stored, ever",
      "The fish bites the hook: playful, never mocking",
      "Next: a debrief on the exact email that fooled them",
    ],
    detail: (t) => find(t, /^(.+ got you, .+)$/)?.[1],
  },
  {
    id: "reported",
    tone: "teal",
    kicker: "OUTCOME · SPOTTED IT",
    title: "You dodged the hook!",
    any: ["You dodged the hook!", /^Nice catch!/],
    bullets: [
      "The target reported the email before taking the bait",
      "The fish jumps over the line: +1 point",
      "Reporting is the behaviour we want to train",
    ],
  },
  {
    id: "casting",
    tone: "sun",
    kicker: "ATTACK LAUNCHED",
    title: "Casting the bait",
    any: ["Casting your bait...", "Sending your exercise to consenting group members."],
    bullets: [
      "Claude writes a tailored phishing email per friend",
      "Sent from a look-alike “Northbridge University IT” address",
      "A call script is voiced with the attacker's cloned voice",
      "Only consenting group members are targeted",
    ],
  },
  {
    id: "mission-unlocked",
    tone: "sun",
    kicker: "MISSION UNLOCKED",
    title: "MSN 02 · Hack your mates",
    any: [/^MSN 02 unlocked/],
    bullets: [
      "Learning first, attacking second",
      "The mission unlocks after the first module is secured",
    ],
  },

  // ---- Onboarding -------------------------------------------------------------
  {
    id: "welcome",
    tone: "navy",
    kicker: "WELCOME",
    title: "Phish your friends. Before scammers do.",
    any: ["Phish your friends.", "Got an invite?"],
    bullets: [
      "Friends invite friends into a private group",
      "Join with an invite code or link, no password",
    ],
  },
  {
    id: "join",
    tone: "navy",
    kicker: "JOIN · INVITE LINK",
    title: "Joining the friend group",
    any: ["No password. Just tell the crew who you are.", /^Checking invite /, "Let my mates test me"],
    bullets: [
      "Opened from a WhatsApp invite (deep link)",
      "Name, email, phone: three fields, no password",
      "Consent to receive practice attacks is explicit",
    ],
    detail: (t) => find(t, /^Join (.+)$/)?.[0],
  },
  {
    id: "consent",
    tone: "teal",
    kicker: "CONSENT · OPT-IN",
    title: "Your rules for the group",
    any: ["STEP 1 OF 2 · CONSENT", "Your rules for ", "Use my voice for practice calls"],
    bullets: [
      "Practice attacks and voice cloning are separate toggles",
      "Both toggles start off by default",
      "Voice clone stays inside the group and can be deleted anytime",
    ],
  },
  {
    id: "interview",
    tone: "teal",
    kicker: "VOICE INTERVIEW",
    title: "Talking to the app",
    any: ["Tell us about you", "Tap and talk naturally", "Tap to finish", "Transcribing...", "You said", "Clone my voice for group calls"],
    bullets: [
      "Questions are spoken (ElevenLabs TTS) and captioned",
      "Answers are transcribed with ElevenLabs Scribe",
      "Voice cloning is a separate opt-in toggle",
      "Claude turns the answers into a personal threat context",
    ],
    detail: (t) => {
      const q = find(t, /^Q(\d+) \/ (\d+)$/);
      if (find(t, /^Transcribing/)) return "Transcribing the answer…";
      return q ? `Question ${q[1]} of ${q[2]}` : null;
    },
  },
  {
    id: "plan",
    tone: "teal",
    kicker: "YOUR PLAN",
    title: "A training plan from a 30-second chat",
    any: ["YOUR PLAN", "Training focus", "Scammers will pretend to be"],
    bullets: [
      "Context from the interview, e.g. the uni data leak",
      "Who scammers will pretend to be",
      "Voice sample status for practice calls",
    ],
  },

  // ---- Learn ------------------------------------------------------------------
  {
    id: "lesson",
    tone: "teal",
    kicker: "TRAINING MODULE",
    title: "Micro-lesson",
    any: [/· TRAINING MODULE$/, /^QUICK CHECK/, "KEY TAKEAWAYS"],
    bullets: [
      "Two-minute lessons with a quick check",
      "Wrong answers get highlighted, no punishment",
      "Secure the module → shield strength goes up",
    ],
    detail: (t) => find(t, /^(MOD \d+) · TRAINING MODULE$/)?.[1],
  },
  {
    id: "learn",
    tone: "teal",
    kicker: "LEARN TAB",
    title: "Train your scam radar",
    any: ["Train your scam radar", "SECURITY BRIEFING"],
    bullets: [
      "Numbered modules that turn “Secured”",
      "Shield strength shows overall progress",
      "MSN 02 “Hack your mates” sits on the path",
    ],
  },

  // ---- Practice / attack ------------------------------------------------------
  {
    id: "attack",
    tone: "coral",
    kicker: "LAUNCH AN ATTACK",
    title: "Picking the bait",
    any: ["Pick the bait & channel", "Choose targets", "Timing & launch"],
    bullets: [
      "Scenario pre-selected from the interview",
      "Channel: email only, or email + voice call",
      "Targets: only friends who opted in",
      "AI-written copy is disclosed before sending",
    ],
  },
  {
    id: "bites",
    idle: true,
    tone: "sun",
    kicker: "LIVE BITES",
    title: "Bait is in the water",
    any: ["RECIPIENT STATUS", /^Bait is in the water/],
    bullets: [
      "Live status per friend: waiting, spotted, phished",
      "Updates the moment someone clicks or reports",
      "The launcher sees how many friends fell for it",
    ],
  },
  {
    id: "debrief-flags",
    tone: "teal",
    kicker: "DEBRIEF · 1 / 3",
    title: "Find the red flags",
    any: ["Tap what gives it away", "RED FLAG"],
    bullets: [
      "The exact email that fooled them, rendered in-app",
      "Tap the sender, subject, deadline, button…",
      "Each find explains why it gives the scam away",
    ],
    detail: (t) => {
      const f = find(t, /^(\d+) \/ (\d+)$/);
      return f ? `${f[1]} of ${f[2]} red flags found` : null;
    },
  },
  {
    id: "debrief-tricks",
    tone: "teal",
    kicker: "DEBRIEF · 2 / 3",
    title: "Why it worked on you",
    any: ["Why it worked on you", /^TRICK \d+ OF \d+/],
    bullets: [
      "The psychological tricks behind this drill",
      "Urgency, authority, and a trusted friend's voice",
    ],
    detail: (t) => find(t, /^TRICK (\d+) OF (\d+) · (.+)$/)?.[0],
  },
  {
    id: "debrief-next",
    tone: "teal",
    kicker: "DEBRIEF · 3 / 3",
    title: "What to do next time",
    any: ["What to do next time", "DEBRIEF COMPLETE", "Go to my plan"],
    bullets: [
      "Concrete habits: check the domain, call back, report",
      "Feeds back into the learning plan",
    ],
  },
  {
    id: "practice",
    tone: "coral",
    kicker: "PRACTICE TAB",
    title: "Your group & attack log",
    any: ["Latest attack", "Ranking", "Launch hack", "View live bites", "Invite friends"],
    bullets: [
      "Who attacked whom, and how it ended",
      "Ranking: points for spotting and for landing hacks",
      "Launch the next attack on your mates",
    ],
  },
  {
    id: "voice-settings",
    tone: "navy",
    kicker: "VOICE DATA & CLONE",
    title: "Your voice, your call",
    any: ["VOICE DATA & CLONE", "Delete my voice"],
    bullets: [
      "See whether a voice clone exists",
      "Delete it anytime: removed at ElevenLabs too",
    ],
  },

  // ---- Other apps -------------------------------------------------------------
  {
    id: "mail",
    tone: "coral",
    kicker: "MAIL APP",
    title: "The phishing email",
    pkg: [/^com\.google\.android\.gm$/, /mail/i],
    bullets: [
      "From “Northbridge University IT Services”",
      "Real email, sent through Cloudflare Email Service",
      "Urgent subject, look-alike domain, big “Log in” button",
    ],
  },
  {
    id: "chat",
    tone: "navy",
    kicker: "MESSENGER",
    title: "The invite arrives",
    pkg: [/whatsapp/i, /messaging/i, /^org\.thoughtcrime\.securesms$/],
    bullets: [
      "A friend shares the group invite link",
      "Tapping it opens HackYourMates directly",
    ],
  },
  {
    id: "browser",
    tone: "navy",
    kicker: "BROWSER",
    title: "Web fallback",
    pkg: [/chrome/i, /browser/i],
    bullets: ["Links also work in a browser via the Worker's web pages"],
  },
  {
    id: "home",
    idle: true,
    tone: "navy",
    kicker: "HOME SCREEN",
    title: "Standing by",
    pkg: [/launcher/i, /nexuslauncher/i],
    bullets: ["Waiting for the next step of the demo"],
  },
  {
    id: "other-app",
    idle: true,
    tone: "navy",
    kicker: "OTHER APP",
    title: "Outside HackYourMates",
    pkg: [/^(?!com\.hackyourmates\.app$)./],
    bullets: ["Not part of the demo flow right now"],
  },
];

function matches(entry, text) {
  return typeof entry === "string" ? text.includes(entry) : entry.test(text);
}

export function detectScreen(screen) {
  if (!screen) return null;
  const texts = screen.texts || [];
  const pkg = screen.package || "";
  for (const s of SCREENS) {
    if (s.pkg) {
      if (s.pkg.some((re) => re.test(pkg))) return withDetail(s, texts);
      continue;
    }
    if (pkg && pkg !== "com.hackyourmates.app") continue;
    const hit = (e) => texts.some((t) => matches(e, t));
    if (s.all && !s.all.every(hit)) continue;
    if (s.any && !s.any.some(hit)) continue;
    return withDetail(s, texts);
  }
  return null;
}

function withDetail(s, texts) {
  let detail = null;
  try { detail = s.detail?.(texts) || null; } catch {}
  return { ...s, detail };
}
