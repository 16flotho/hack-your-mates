import { PhoneMirror } from "./mirror.js";
import { detectScreen } from "./screens.js";

// ---- Rehearsal: replay recorded phone states on the live demo slide -----------
// `S` (on the demo slide) records both phones' screenshot + exact /api/screen state
// as the next step, `X` drops the last one. `.` / `,` step through the recordings;
// `demoStep === -1` is the live view. Recorded states go through the same
// `observe` → `renderPanel` path as live polling, so the panels read identically.
let demoSteps = []; // [{ A: rec | null, B: rec | null }], rec = { id, package, awake, texts, device, width, height }
let demoStep = -1;
const demoActive = () => demoStep >= 0 && !!SLIDES[current]?.demo && !!demoSteps[demoStep];

async function loadDemoSteps() {
  try {
    const res = await fetch("demo-shots/steps.json", { cache: "no-store" });
    const ids = res.ok ? await res.json() : [];
    const recs = new Map();
    const unique = [...new Set(ids.flatMap((s) => [s.A, s.B]).filter(Boolean))];
    await Promise.all(unique.map(async (id) => {
      const r = await fetch(`demo-shots/${id}.json`, { cache: "no-store" });
      if (r.ok) recs.set(id, { id, ...(await r.json()) });
    }));
    demoSteps = ids.map((s) => ({ A: recs.get(s.A) || null, B: recs.get(s.B) || null }));
  } catch (e) {
    console.warn("Could not load demo-shots/steps.json", e);
    demoSteps = [];
  }
  demoStep = Math.min(demoStep, demoSteps.length - 1);
}

// One reducer for live polling and rehearsal replay: a screen nothing matches
// keeps the previous explanation, which covers navigation transitions and system
// screens like the camera. Live polling passes `now`: an in-app screen that
// reports texts but matches nothing for longer than UNMATCHED_MS drops the stale
// explanation instead of showing it forever. Replay keeps it, since recorded
// steps carry no timing.
const UNMATCHED_MS = 2500;
function observe(prev, data, now) {
  const next = { ...prev };
  if (typeof data.awake === "boolean") next.awake = data.awake;
  const detected = detectScreen(data);
  if (detected) {
    next.screen = detected;
    next.unmatchedSince = null;
  } else if (now != null && data.package === "com.hackyourmates.app" && data.texts?.length) {
    next.unmatchedSince ??= now;
    if (now - next.unmatchedSince > UNMATCHED_MS) next.screen = null;
  }
  return next;
}

// Replays steps 0..demoStep for one role; a phone missing from a step resets it.
function replayState(role) {
  let state = {};
  for (let i = 0; i <= demoStep; i++) {
    const rec = demoSteps[i][role];
    state = rec ? observe(state, rec) : {};
  }
  return state;
}

// What a phone unit shows right now: a recording in rehearsal, else the live device.
// null = offline (no device assigned, or none was recorded for this step).
function phoneSource(role) {
  if (demoActive()) {
    const rec = demoSteps[demoStep][role];
    return rec ? { rec, ar: rec.width / rec.height, state: replayState(role) } : null;
  }
  const dev = deviceFor(role);
  return dev ? { dev, ar: dev.width / dev.height, state: phoneState.get(dev.serial) || {} } : null;
}

// ---- Icons (inline SVG, stroke = currentColor) --------------------------------
const I = {
  hook: `<svg viewBox="0 0 48 48" fill="none" stroke="currentColor" stroke-width="4" stroke-linecap="round" stroke-linejoin="round"><path d="M30 4v22a10 10 0 1 1-20 0v-4"/><path d="M10 22l-5 5"/><circle cx="30" cy="6" r="2.5" fill="currentColor"/></svg>`,
  logo: `<svg viewBox="0 0 48 48"><rect x="2" y="2" width="44" height="44" rx="12" fill="#23806F" stroke="#1B2A33" stroke-width="3"/><path d="M28 10v16a7 7 0 1 1-14 0v-3" fill="none" stroke="#fff" stroke-width="4" stroke-linecap="round"/><path d="M14 23l-4 4" stroke="#fff" stroke-width="4" stroke-linecap="round"/><circle cx="28" cy="10" r="2.6" fill="#F2B33D"/></svg>`,
  check: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.6" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="10"/><path d="M7.5 12.5l3 3 6-6.5"/></svg>`,
  phone: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><rect x="6" y="2" width="12" height="20" rx="3"/><path d="M11 18h2"/></svg>`,
  mail: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><rect x="3" y="5" width="18" height="14" rx="2"/><path d="M3 7l9 6 9-6"/></svg>`,
  mic: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><rect x="9" y="2" width="6" height="12" rx="3"/><path d="M5 11a7 7 0 0 0 14 0M12 18v4"/></svg>`,
  shield: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M12 2l8 3v6c0 5-3.5 9-8 11-4.5-2-8-6-8-11V5z"/><path d="M8.5 12l2.5 2.5 4.5-5"/></svg>`,
  users: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><circle cx="9" cy="8" r="3.5"/><path d="M2.5 20a6.5 6.5 0 0 1 13 0"/><circle cx="17" cy="9" r="2.5"/><path d="M16 14.5a5 5 0 0 1 5.5 5"/></svg>`,
  call: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M5 3h4l2 5-2.5 1.5a11 11 0 0 0 6 6L16 13l5 2v4a2 2 0 0 1-2 2A16 16 0 0 1 3 5a2 2 0 0 1 2-2z"/></svg>`,
  spark: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M12 3l1.8 5.2L19 10l-5.2 1.8L12 17l-1.8-5.2L5 10l5.2-1.8z"/><path d="M19 16l.8 2.2L22 19l-2.2.8L19 22l-.8-2.2L16 19l2.2-.8z"/></svg>`,
  wave: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><path d="M3 10v4M7 7v10M11 4v16M15 8v8M19 6v12"/></svg>`,
  cloud: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M7 18a5 5 0 1 1 .9-9.9A6 6 0 0 1 19 10a4 4 0 0 1-1 8z"/></svg>`,
  trash: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13"/></svg>`,
  speaker: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><path d="M4 9h4l5-4v14l-5-4H4z"/><path d="M16.5 8.5a5 5 0 0 1 0 7M19 6a8.5 8.5 0 0 1 0 12"/></svg>`,
  speakerOff: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><path d="M4 9h4l5-4v14l-5-4H4z"/><path d="M17 9l5 6M22 9l-5 6"/></svg>`,
  lock: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><rect x="4" y="10" width="16" height="11" rx="2"/><path d="M8 10V7a4 4 0 0 1 8 0v3"/></svg>`,
  book: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M4 5a2 2 0 0 1 2-2h13v16H6a2 2 0 0 0-2 2z"/><path d="M4 21V5M9 7h6"/></svg>`,
  target: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="12" cy="12" r="9"/><circle cx="12" cy="12" r="5"/><circle cx="12" cy="12" r="1.5" fill="currentColor"/></svg>`,
};

const fishSvg = (body, fin) => `
  <svg class="fish-svg" viewBox="-42 -26 76 46" aria-hidden="true">
    <path class="fish-tail" d="M-20.2 0 L-35.8 -12.9 L-29.4 0 L-35.8 12.9 Z" fill="${fin}" stroke="#1B2A33" stroke-width="2" stroke-linejoin="round"/>
    <path d="M-7 -10.5 Q0 -21.7 7.8 -9.1 Z" fill="${fin}" stroke="#1B2A33" stroke-width="2" stroke-linejoin="round"/>
    <ellipse cx="0" cy="0" rx="23.8" ry="14" fill="${body}" stroke="#1B2A33" stroke-width="2.2"/>
    <path d="M10 -7.5 A4.9 9.1 0 0 1 10 7.5" fill="none" stroke="#1B2A33" stroke-opacity="0.65" stroke-width="2" stroke-linecap="round"/>
    <circle cx="12.6" cy="-3.1" r="4" fill="#FFFFFF"/>
    <circle cx="13.4" cy="-3.1" r="2.1" fill="#1B2A33"/>
  </svg>`;

const FISH = [
  { body: "#23806F", fin: "#7FE0C8", bottom: 54, scale: 1.05, swim: 17, swimDelay: -3,  jump: 7.4, jumpDelay: -1.2, peak: 195 },
  { body: "#DD5A44", fin: "#F2B33D", bottom: 42, scale: 0.92, swim: 21, swimDelay: -11, jump: 8.8, jumpDelay: -4.6, peak: 185 },
  { body: "#23806F", fin: "#7FE0C8", bottom: 64, scale: 0.82, swim: 15, swimDelay: -8,  jump: 6.6, jumpDelay: -2.9, peak: 175 },
  { body: "#DD5A44", fin: "#F2B33D", bottom: 48, scale: 1.15, swim: 24, swimDelay: -17, jump: 9.6, jumpDelay: -6.4, peak: 215 },
];

const sea = `
  <div class="sea" aria-hidden="true">
    <svg class="wave w1" viewBox="0 0 2000 230" preserveAspectRatio="none"><path fill="#256E94" d="M0 80 C 83 40 167 40 250 80 S 417 120 500 80 S 667 40 750 80 S 917 120 1000 80 S 1167 40 1250 80 S 1417 120 1500 80 S 1667 40 1750 80 S 1917 120 2000 80 V230 H0z"/></svg>
    <div class="fish-layer">
      ${FISH.map((f) => `
        <div class="fish-track" style="--bottom:${f.bottom}px;--swim:${f.swim}s;--swim-delay:${f.swimDelay}s">
          <div class="fish-arc" style="--scale:${f.scale};--jump:${f.jump}s;--jump-delay:${f.jumpDelay}s;--peak:-${f.peak}px">
            ${fishSvg(f.body, f.fin)}
          </div>
        </div>`).join("")}
    </div>
    <svg class="wave w2" viewBox="0 0 2000 230" preserveAspectRatio="none"><path fill="#3AA6D8" d="M0 130 C 160 100 340 100 500 130 S 840 160 1000 130 S 1340 100 1500 130 S 1840 160 2000 130 V230 H0z"/></svg>
  </div>`;

const hookLine = `
  <div class="hook-line" aria-hidden="true">
    <div class="hook-rig">
      <div class="hook-bob">
        <svg class="hook-svg" viewBox="0 0 90 1220" fill="none">
          <path d="M45 0v1140" stroke="#C4D4DA" stroke-width="3"/>
          <path d="M45 1140v40a18 18 0 1 1-36 0v-10" stroke="#F2B33D" stroke-width="7" stroke-linecap="round"/>
          <path d="M9 1170l-8 9" stroke="#F2B33D" stroke-width="7" stroke-linecap="round"/>
        </svg>
        <div class="caught-fish">${fishSvg("#DD5A44", "#F2B33D")}</div>
      </div>
    </div>
  </div>`;

// ---- Slides -----------------------------------------------------------------
// `phones` on demo slides lists roles (A/B); which device plays which role is set in the D drawer.
const SLIDES = [
  {
    dark: true,
    bare: true,
    html: () => `
      <div class="title-slide">
        <div class="title-meta">
          <span class="meta-brand">${I.logo}<span>HackYourMates</span></span>
          <span class="meta-sep">–</span>
          <span>HackaTUM</span>
        </div>
        <h1>Phish your friends &amp; family<br>before scammers do.</h1>
        <p class="poster-sub">Consent-based phishing training among the people you trust.</p>
      </div>
      ${hookLine}
      ${sea}`,
    notes: "Last month our university leaked the data of every student. Within a week, the first fake 'university' emails arrived. And the next one won't be an email. It will be a call, in your friend's voice.",
  },
  {
    html: () => `
      <div class="problem-slide compact">
        <div class="problem-head">
          <h2>Our universities just leaked the bait.</h2>
        </div>
        <div class="breach-ledger">
          <div class="breach-col">
            <div class="breach-head"><span class="breach-uni">TU München</span></div>
            <div class="breach-stat">~60k</div>
            <div class="breach-unit">student &amp; staff records</div>
            <!-- <p class="breach-desc">myTUM logins &amp; addresses</p> -->
          </div>
          <div class="breach-col">
            <div class="breach-head"><span class="breach-uni">LMU München</span></div>
            <div class="breach-stat">~600k</div>
            <div class="breach-unit">student &amp; alumni records</div>
            <!-- <p class="breach-desc">Names, addresses, IBANs</p> -->
          </div>
          <div class="breach-col">
            <div class="breach-head"><span class="breach-uni">CampusNet</span></div>
            <div class="breach-stat">~1.1M</div>
            <div class="breach-unit">records across 22 unis</div>
            <!-- <p class="breach-desc">Address records exposed</p> -->
          </div>
        </div>
        <div class="problem-takeaway">
          <span class="takeaway-arrow">→</span>
          <span>Phishing emails stop looking fake when they already know you.</span>
        </div>
      </div>`,
    notes: "This isn't hypothetical. In 2026 alone, LMU (~600k), TUM (~60k), and 1.1 million students across 22 German universities in the CampusNet leak had their real details exposed — plus Leipzig, Halle, Tübingen, and HSZ-BW. Fake emails don't look fake when they know your real name, address, and IBAN.",
  },
  {
    html: () => `
      <div class="problem-slide compact">
        <div class="problem-head">
          <h2>Parents &amp; grandparents are already the target.</h2>
        </div>
        <div class="breach-ledger">
          <div class="breach-col">
            <div class="breach-head"><span class="breach-uni">Phone scams<a class="fn-ref" href="https://www.bka.de/DE/AktuelleInformationen/StatistikenLagebilder/PolizeilicheKriminalstatistik/pks_node.html" target="_blank" rel="noopener">1</a></span></div>
            <div class="breach-stat">€98M+</div>
            <div class="breach-unit">lost per year in Germany</div>
            <!-- <p class="breach-desc">Enkeltrick &amp; fake police calls</p> -->
          </div>
          <div class="breach-col">
            <div class="breach-head"><span class="breach-uni">AI fakes<a class="fn-ref" href="https://www.bitkom.org/Presse/Presseinformation" target="_blank" rel="noopener">2</a></span></div>
            <div class="breach-stat">9%</div>
            <div class="breach-unit">of Germans fooled / year</div>
            <!-- <p class="breach-desc">Voice, video &amp; photo (up 3×)</p> -->
          </div>
          <div class="breach-col">
            <div class="breach-head"><span class="breach-uni">Reported cases<a class="fn-ref" href="https://www.bka.de/DE/AktuelleInformationen/StatistikenLagebilder/PolizeilicheKriminalstatistik/pks_node.html" target="_blank" rel="noopener">1</a></span></div>
            <div class="breach-stat">9,400+</div>
            <div class="breach-unit">police cases per year</div>
            <!-- <p class="breach-desc">Shock calls &amp; fake officers</p> -->
          </div>
        </div>
        <div class="problem-takeaway">
          <span class="takeaway-arrow">→</span>
          <span>AI voice cloning already removes the last giveaway: it sounds like you.</span>
        </div>
        <div class="slide-footnotes">
          <a href="https://www.bka.de/DE/AktuelleInformationen/StatistikenLagebilder/PolizeilicheKriminalstatistik/pks_node.html" target="_blank" rel="noopener"><sup>1</sup> BKA · Polizeiliche Kriminalstatistik (PKS)</a>
          <span>·</span>
          <a href="https://www.bitkom.org/Presse/Presseinformation" target="_blank" rel="noopener"><sup>2</sup> Bitkom · Cybercrime &amp; Deepfake Study</a>
        </div>
      </div>`,
    notes: "And it doesn't stop with students. In Germany, Enkeltrick, shock calls and fake police calls already cause nearly 100 million euros in damage every year — mostly hitting seniors. According to Bitkom, AI deepfake scam victims tripled in a single year (3% to 9%). All it takes is a few seconds of audio to clone a relative's voice.",
  },
  {
    html: () => `
      <div class="orbit-stage pal-paper">
        <svg class="orbit-svg" viewBox="0 0 1920 1080" fill="none" aria-hidden="true">
          <circle cx="260" cy="780" r="430" stroke="#23806F" stroke-opacity="0.42" stroke-width="2"/>
          <circle cx="260" cy="780" r="610" stroke="#23806F" stroke-opacity="0.30" stroke-width="1.75" stroke-dasharray="14 10"/>
          <circle cx="260" cy="780" r="790" stroke="#23806F" stroke-opacity="0.32" stroke-width="2.5" stroke-dasharray="1 13" stroke-linecap="round"/>
          <circle cx="260" cy="780" r="970" stroke="#23806F" stroke-opacity="0.24" stroke-width="1.75"/>
        </svg>
        <div class="c1-head">
          <h2>Use the scammers' exact playbook.</h2>
          <p class="orbit-sub">Inside your own circle.</p>
        </div>
        <!-- Dots sit on the rings: (left, top) = centre + r·(cos, sin), rows 160px apart. -->
        <div class="ring-item" style="left:523px;top:440px">
          <span class="node-dot">1</span>
          <span class="ring-label">Private groups with custom context</span>
        </div>
        <div class="ring-item" style="left:843px;top:600px">
          <span class="node-dot">2</span>
          <span class="ring-label">Consent on sign-up</span>
        </div>
        <div class="ring-item" style="left:1050px;top:760px">
          <span class="node-dot">3</span>
          <span class="ring-label">Practice attacks from your mates</span>
        </div>
        <div class="ring-item" style="left:1220px;top:920px">
          <span class="node-dot">4</span>
          <span class="ring-label">Interactive debriefs when you bite</span>
        </div>
      </div>`,
    notes: "Our solution: use the scammers' exact playbook inside your own circle. 1: Create private groups with custom context for your uni crew or family. 2: Everybody consents on sign-up. 3: Your mates send you realistic practice attacks: email, cloned-voice call, video. 4: When someone bites, they get an interactive debrief on the exact red flags.",
  },
  {
    // Live demo: both phones as big as possible, nothing else on the slide.
    demo: true,
    bare: true,
    phones: ["A", "B"],
    notes: "Join: “My friend Paul invited me. Three fields. Consent first. From a 30-second chat the app built my plan — and a voice sample.” · Learn & launch: “Two minutes of learning, then I hack my mates.” · Call: “That's not me talking. That's my voice, cloned a minute ago.” · Phished: (pause) · Debrief: “Paul learns from the exact email that fooled him.”",
  },
  {
    html: () => `
      <div class="arch-paper arch-a">
        <h2>Native Android, serverless backend, real AI.</h2>
        <div class="arch-a-stage">
          <svg class="arch-a-svg" viewBox="0 0 1696 700" fill="none" aria-hidden="true">
            <!-- Android -> Worker -->
            <line x1="440" y1="350" x2="616" y2="350" stroke="#23806f" stroke-width="2.5"/>
            <circle cx="440" cy="350" r="6" fill="#f5f6f4" stroke="#23806f" stroke-width="2.5"/>
            <polygon points="616,350 604,343 604,357" fill="#23806f"/>

            <!-- Worker -> 4 services (clean orthogonal fan-out) -->
            <path d="M 1036 350 H 1126 M 1126 80 V 620 M 1126 80 H 1200 M 1126 260 H 1200 M 1126 440 H 1200 M 1126 620 H 1200" stroke="rgba(24, 48, 61, 0.32)" stroke-width="2.2"/>
            <circle cx="1036" cy="350" r="6" fill="#f5f6f4" stroke="#23806f" stroke-width="2.5"/>
            <circle cx="1200" cy="80" r="5" fill="#23806f"/>
            <circle cx="1200" cy="260" r="5" fill="#23806f"/>
            <circle cx="1200" cy="440" r="5" fill="#23806f"/>
            <circle cx="1200" cy="620" r="5" fill="#dd5a44"/>
          </svg>

          <div class="arch-a-node arch-a-client">
            <div class="arch-zone">CLIENT</div>
            <h3>Android app</h3>
            <p>Kotlin</p>
          </div>

          <div class="arch-a-node arch-a-edge">
            <div class="arch-zone">EDGE BACKEND</div>
            <h3>Cloudflare Worker</h3>
            <p>Hono, D1 &amp; KV cache</p>
          </div>

          <div class="arch-a-services">
            <div class="arch-a-svc">
              <div class="arch-zone">LLM</div>
              <h3>DeepSeek</h3>
              <p>Customized, on-brand emails</p>
            </div>
            <div class="arch-a-svc">
              <div class="arch-zone">VOICE AI</div>
              <h3>ElevenLabs</h3>
              <p>Voice clone, TTS &amp; Scribe</p>
            </div>
            <div class="arch-a-svc">
              <div class="arch-zone">VIDEO AI</div>
              <h3>Anam</h3>
              <p>Lip-synced avatar video calls</p>
            </div>
            <div class="arch-a-svc arch-a-svc-coral">
              <div class="arch-zone">DELIVERY</div>
              <h3>Cloudflare Email</h3>
              <p>Look-alike university mail</p>
            </div>
          </div>
        </div>
      </div>`,
    notes: "Native Android app talks to a Cloudflare Worker. DeepSeek researches the target organisation and writes on-brand phishing emails; ElevenLabs clones the voice and transcribes the interview; Anam turns a face photo into a lip-synced video call; Cloudflare Email delivers real look-alike emails.",
  },
  {
    dark: true,
    bare: true,
    html: () => `
      <div class="closing-sea">
        <div class="closing-brand">${I.logo}<span>HackYourMates</span></div>
        <h2>Meet the scam as a game,<br>not as a loss.</h2>
      </div>
      ${sea}`,
    notes: "Scammers already use leaked data and cloned voices. We use the same tools, with consent, inside your own friend group, so the first time you meet this attack, it's a game, not a loss. (Hit right arrow for the Safe by design backup slide during Q&A.)",
  },
  {
    backup: true,
    html: () => `
      <div class="safe-paper safe-7c">
        <h2>Same tools as scammers. Opposite rules.</h2>
        <div class="guard-ledger">
          <div class="guard-row">
            <span class="guard-idx">1</span>
            <span class="guard-title">Double opt-in</span>
            <span class="guard-desc">Attacks and voice cloning are separate toggles, off by default.</span>
          </div>
          <div class="guard-row">
            <span class="guard-idx">2</span>
            <span class="guard-title">Group only</span>
            <span class="guard-desc">Only consenting friends in your circle can target you.</span>
          </div>
          <div class="guard-row">
            <span class="guard-idx guard-idx-coral">3</span>
            <span class="guard-title">Delete anytime</span>
            <span class="guard-desc">One tap wipes your voice clone, at ElevenLabs too.</span>
          </div>
          <div class="guard-row">
            <span class="guard-idx">4</span>
            <span class="guard-title">Zero credentials</span>
            <span class="guard-desc">Trap links never ask for passwords, only open the debrief.</span>
          </div>
        </div>
      </div>`,
    notes: "Backup slide for Q&A: Everything is consented, scoped to the group, reversible at ElevenLabs, and never collects credentials.",
  },
];

// ---- Roles & devices ----------------------------------------------------------
const ROLE_KEY = "hym-deck-roles";
const defaultRoles = { A: { label: "Sam", serial: "", audio: true }, B: { label: "Jonas", serial: "", audio: true } };
let roles = loadRoles();
let devices = [];
const mirrors = new Map(); // serial -> PhoneMirror
const phoneState = new Map(); // serial -> { screen, awake }, see observe()
let audioState = { available: false, devices: {} }; // from /api/audio
let muted = false; // M key: silence all phones without touching the per-phone switches

function loadRoles() {
  try {
    const saved = JSON.parse(localStorage.getItem(ROLE_KEY) || "null");
    if (saved?.A && saved?.B) return saved;
  } catch {}
  return structuredClone(defaultRoles);
}
function saveRoles() {
  try { localStorage.setItem(ROLE_KEY, JSON.stringify(roles)); } catch {}
}
// roles[r].serial holds a device id; any transport serial of that phone also matches.
const matches = (d, sel) => !!sel && (d.id === sel || d.serial === sel || (d.aliases || []).includes(sel));
const deviceFor = (role) => devices.find((d) => matches(d, roles[role]?.serial));

async function refreshDevices() {
  try {
    const res = await fetch("/api/devices");
    devices = res.ok ? await res.json() : [];
  } catch {
    devices = [];
  }
  // Auto-assign unassigned roles to free devices in serial order.
  for (const role of ["A", "B"]) {
    if (deviceFor(role)) continue;
    const otherSel = roles[role === "A" ? "B" : "A"].serial;
    const free = devices.find((d) => !matches(d, otherSel));
    if (free && !roles[role].serial) { roles[role].serial = free.id; saveRoles(); }
  }
  // Start mirrors for assigned devices, stop the rest.
  const wanted = new Set(["A", "B"].map((r) => deviceFor(r)?.serial).filter(Boolean));
  for (const serial of wanted) {
    if (!mirrors.has(serial)) mirrors.set(serial, new PhoneMirror(serial, { onState: () => updatePhoneStates() }));
  }
  for (const [serial, m] of mirrors) {
    if (!wanted.has(serial)) { m.stop(); mirrors.delete(serial); }
  }
  await syncAudio();
  renderDrawer();
  mountPhones();
}

// ---- Rendering ---------------------------------------------------------------
const stage = document.getElementById("stage");
const slideEls = [];

function demoHtml(s) {
  // Phone A: panel | phone   ·   Phone B: phone | panel  (phones meet in the middle)
  const unit = (role, i) => `
    <div class="phone-unit ${i === 0 ? "left" : "right"}" data-role="${role}">
      <div class="live-panel" data-tone="navy">
        <div class="lp-head">
          <span class="lp-label"><span class="live-dot"></span><span class="lp-who"></span></span>
          <span class="audio-ind" hidden></span>
        </div>
        <div class="lp-body"></div>
      </div>
      <div class="phone"><div class="camera"></div><div class="screen"></div></div>
    </div>`;
  return `<div class="phones-stage">${s.phones.map(unit).join("")}</div>`;
}

function renderSlides() {
  const footer = document.getElementById("footer");
  SLIDES.forEach((s, i) => {
    const el = document.createElement("section");
    el.className = `slide${s.dark ? " dark" : ""}`;
    el.dataset.index = i;
    el.innerHTML = s.demo ? demoHtml(s) : s.html();
    stage.insertBefore(el, footer);
    slideEls.push(el);
  });
  document.getElementById("footer-brand").innerHTML = `${I.logo}<span>HACKYOURMATES</span>`;
}

const placeholder = (role) => `
  <div class="placeholder">${I.phone}
    <b>Phone ${role} not connected</b>
    <span>Start an emulator or plug in a phone<br>with USB debugging. Press D to assign.</span>
  </div>`;

function mountPhones() {
  const slide = slideEls[current];
  if (!slide) return;
  slide.querySelectorAll(".phone-unit").forEach((unit) => {
    const role = unit.dataset.role;
    const src = phoneSource(role);
    unit.querySelector(".lp-who").textContent = `${roles[role].label}'s phone`;
    // Size the phone from the device's aspect ratio, at (almost) full slide height.
    const phone = unit.querySelector(".phone");
    const H = 1016;
    const bezel = 18;
    const ar = src?.ar || 1080 / 2400;
    phone.style.height = `${H}px`;
    phone.style.width = `${Math.round((H - bezel) * ar + bezel)}px`;
    const screen = unit.querySelector(".screen");
    if (src?.rec) {
      let img = screen.querySelector("img.demo-shot");
      if (!img) {
        screen.innerHTML = "";
        img = document.createElement("img");
        img.className = "demo-shot";
        img.alt = "";
        screen.appendChild(img);
      }
      const nextSrc = `demo-shots/${src.rec.id}.png`;
      if (img.getAttribute("src") !== nextSrc) img.setAttribute("src", nextSrc);
    } else {
      const mirror = src && mirrors.get(src.dev.serial);
      if (mirror) {
        if (mirror.canvas.parentElement !== screen) { screen.innerHTML = ""; screen.appendChild(mirror.canvas); }
      } else if (!screen.querySelector(".placeholder")) {
        screen.innerHTML = placeholder(role);
      }
    }
    renderPanel(unit);
  });
  updatePhoneStates();
}

function prettyName(dev) {
  if (dev.serial.startsWith("emulator-")) return dev.serial;
  return dev.name.replace(/_/g, " ") + (dev.connection === "wifi" ? " · Wi-Fi" : "");
}

function updatePhoneStates() {
  const slide = slideEls[current];
  if (!slide) return;
  slide.querySelectorAll(".phone-unit").forEach((unit) => {
    const src = phoneSource(unit.dataset.role);
    const dev = src?.dev;
    const state = src?.rec ? "live" : dev ? mirrors.get(dev.serial)?.state || "connecting" : "offline";
    unit.querySelectorAll(".live-dot").forEach((d) => { d.className = `live-dot ${state}`; });
    const ind = unit.querySelector(".audio-ind");
    const wantsSound = roles[unit.dataset.role].audio && dev;
    ind.hidden = !wantsSound;
    if (wantsSound) {
      const st = muted ? "muted" : audioState.devices[dev.serial]?.state || (audioState.available ? "starting" : "unavailable");
      ind.className = `audio-ind ${st}`;
      ind.innerHTML = st === "playing" || st === "starting" ? I.speaker : I.speakerOff;
      ind.title = { playing: "Sound plays on this computer", starting: "Starting sound…", muted: "Muted (press M)", error: audioState.devices[dev.serial]?.error || "Sound failed, retrying", unavailable: "scrcpy is not installed" }[st] || st;
    }
  });
}

// ---- Sound (scrcpy on the server) ---------------------------------------------
async function syncAudio() {
  const serials = muted ? [] : ["A", "B"].filter((r) => roles[r].audio).map((r) => deviceFor(r)?.serial).filter(Boolean);
  try {
    const res = await fetch("/api/audio", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ serials }) });
    if (res.ok) audioState = await res.json();
  } catch {}
  updatePhoneStates();
}

function renderPanel(unit) {
  const role = unit.dataset.role;
  const src = phoneSource(role);
  const panel = unit.querySelector(".live-panel");
  const body = panel.querySelector(".lp-body");
  const scr = src?.state.screen || null;
  const asleep = src?.state.awake === false;
  // Grey the phone out while nothing happens on it: offline, screen off, home
  // screen, another app, or waiting for the bait to land.
  const idle = !src || asleep || !!scr?.idle;
  unit.classList.toggle("idle", idle);
  const key = src ? (asleep ? "asleep" : scr ? scr.id : "watching") : "offline";
  if (body.dataset.key === key) return;

  let html;
  if (asleep) {
    html = `<h4>Screen is off</h4><p class="lp-idle">Waiting for ${roles[role].label}'s next move.</p>`;
  } else if (!src) {
    html = `<h4>Phone ${role} is offline</h4><p class="lp-idle">The slide still works — connect a device any time and it appears here live.</p>`;
  } else if (!scr) {
    html = `<h4>Waiting for ${roles[role].label}</h4><p class="lp-idle">Bullet points follow the screen as the demo moves on.</p>`;
  } else {
    html = `
      <h4>${scr.title}</h4>
      <ul>${scr.bullets.map((b) => `<li>${I.check}<span>${b}</span></li>`).join("")}</ul>`;
  }
  const first = !body.dataset.key;
  body.dataset.key = key;
  panel.dataset.tone = scr?.tone || "navy";
  unit.querySelector(".phone").classList.toggle("calling", scr?.id === "call-ringing");
  if (first) { body.innerHTML = html; return; }
  body.classList.add("swap");
  setTimeout(() => { body.innerHTML = html; body.classList.remove("swap"); }, 200);
}

function escapeHtml(s) {
  return String(s).replace(/[&<>"]/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;" })[c]);
}

// ---- Screen polling (only phones on the visible slide) -------------------------
async function pollScreens() {
  const slide = slideEls[current];
  const serials = slide
    ? [...new Set([...slide.querySelectorAll(".phone-unit")].map((u) => deviceFor(u.dataset.role)?.serial).filter(Boolean))]
    : [];
  await Promise.all(serials.map(async (serial) => {
    try {
      const res = await fetch(`/api/screen/${encodeURIComponent(serial)}`);
      if (!res.ok) return;
      const data = await res.json();
      if (data.error) return;
      phoneState.set(serial, observe(phoneState.get(serial) || {}, data, Date.now()));
    } catch {}
  }));
  slideEls[current]?.querySelectorAll(".phone-unit").forEach(renderPanel);
  setTimeout(pollScreens, serials.length ? 300 : 1000);
}

// ---- Navigation ----------------------------------------------------------------
let current = 0;
let catchTimer = null;
let catchResetTimer = null;
const CATCH_MS = 1850;

function clearCatch(keepClass = false) {
  if (catchTimer) { clearTimeout(catchTimer); catchTimer = null; }
  if (catchResetTimer) { clearTimeout(catchResetTimer); catchResetTimer = null; }
  if (!keepClass) slideEls[0]?.classList.remove("catching");
}

function go(n, { animate = false } = {}) {
  const target = Math.max(0, Math.min(SLIDES.length - 1, n));
  if (catchTimer) {
    // Second key press skips straight to the target slide instead of stalling.
    clearCatch(target !== 0);
  } else if (
    animate &&
    current === 0 &&
    target === 1 &&
    !window.matchMedia("(prefers-reduced-motion: reduce)").matches
  ) {
    clearCatch();
    const first = slideEls[0];
    if (first) {
      void first.offsetWidth;
      first.classList.add("catching");
      catchTimer = setTimeout(() => {
        catchTimer = null;
        go(1);
        catchResetTimer = setTimeout(() => {
          catchResetTimer = null;
          first.classList.remove("catching");
        }, 380);
      }, CATCH_MS);
      return;
    }
  } else if (target === 0) {
    clearCatch();
  }

  current = target;
  if (!SLIDES[current]?.demo) demoStep = -1;
  slideEls.forEach((el, i) => {
    el.classList.toggle("active", i === current);
    el.classList.toggle("before", i < current);
  });
  stage.classList.toggle("on-dark", !!SLIDES[current].dark);
  stage.classList.toggle("bare", !!SLIDES[current].bare);
  const mainCount = SLIDES.filter((s) => !s.backup).length;
  document.getElementById("progress").style.width = `${(Math.min(current + 1, mainCount) / mainCount) * 100}%`;
  document.getElementById("notes").innerHTML = `<b>SPEAKER NOTES</b>${SLIDES[current].notes || ""}`;
  history.replaceState(null, "", `#${current + 1}`);
  mountPhones();
}

// ---- Rehearsal recording (S / X on the demo slide) -----------------------------
let toastTimer = null;
function toast(text, error = false) {
  const el = document.getElementById("toast");
  el.textContent = text;
  el.classList.toggle("error", error);
  el.classList.add("open");
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => el.classList.remove("open"), error ? 6000 : 3500);
}

async function recordDemoStep(method) {
  const phones = Object.fromEntries(["A", "B"].map((r) => {
    const dev = deviceFor(r);
    return [r, dev ? { serial: dev.serial, device: prettyName(dev) } : null];
  }));
  try {
    const res = await fetch("/api/record", {
      method,
      headers: { "Content-Type": "application/json" },
      body: method === "POST" ? JSON.stringify({ phones }) : undefined,
    });
    const data = await res.json();
    if (!res.ok) throw new Error(data.error || res.statusText);
    await loadDemoSteps();
    if (method === "POST") {
      const last = demoSteps.at(-1) || {};
      // Unmatched screens keep the previous panel on replay, so flag them here.
      const what = (r) => (last[r] ? detectScreen(last[r])?.title || "no panel match" : "offline");
      toast(`Recorded step ${data.step}: ${roles.A.label} · ${what("A")}  |  ${roles.B.label} · ${what("B")}`);
    } else {
      toast(`Dropped the last step, ${data.step} left`);
    }
  } catch (e) {
    toast(`Recording failed: ${e.message}`, true);
  }
  mountPhones();
}

document.addEventListener("keydown", (e) => {
  if (e.target.closest?.("input, select, textarea")) return;
  const k = e.key;
  if (["ArrowRight", "ArrowDown", "PageDown", " ", "Enter"].includes(k)) { e.preventDefault(); go(current + 1, { animate: true }); }
  else if (["ArrowLeft", "ArrowUp", "PageUp", "Backspace"].includes(k)) { e.preventDefault(); go(current - 1); }
  else if (k === "." && SLIDES[current]?.demo) {
    e.preventDefault();
    if (demoStep < demoSteps.length - 1) { demoStep += 1; mountPhones(); }
  }
  else if (k === "," && SLIDES[current]?.demo) {
    e.preventDefault();
    if (demoStep >= 0) { demoStep -= 1; mountPhones(); }
  }
  else if ((k === "s" || k === "S") && SLIDES[current]?.demo) recordDemoStep("POST");
  else if ((k === "x" || k === "X") && SLIDES[current]?.demo) recordDemoStep("DELETE");
  else if (k === "Home") go(0);
  else if (k === "End") go(SLIDES.length - 1);
  else if (k === "f" || k === "F") document.fullscreenElement ? document.exitFullscreen() : document.documentElement.requestFullscreen();
  else if (k === "d" || k === "D") document.getElementById("drawer").classList.toggle("open");
  else if (k === "m" || k === "M") { muted = !muted; syncAudio(); }
  else if (k === "n" || k === "N") document.getElementById("notes").classList.toggle("open");
  else if (k === "?") document.getElementById("help").classList.toggle("open");
  else if (k === "Escape") ["drawer", "notes", "help"].forEach((id) => document.getElementById(id).classList.remove("open"));
});

function fit() {
  const s = Math.min(window.innerWidth / 1920, window.innerHeight / 1080);
  stage.style.transform = `translate(-50%, -50%) scale(${s})`;
}
window.addEventListener("resize", fit);
window.addEventListener("hashchange", () => {
  const n = (parseInt(location.hash.slice(1), 10) || 1) - 1;
  if (n !== current) go(n);
});

// ---- Device drawer -----------------------------------------------------------
function renderDrawer() {
  const rows = document.getElementById("drawer-rows");
  if (rows.contains(document.activeElement)) return; // don't clobber while editing
  const opts = (sel) => [`<option value="">— none —</option>`, ...devices.map((d) => `<option value="${escapeHtml(d.id)}" ${matches(d, sel) ? "selected" : ""}>${escapeHtml(d.name)} · ${d.connection === "wifi" ? "Wi-Fi" : d.connection === "usb" ? "USB" : d.serial}</option>`)].join("");
  const html = ["A", "B"].map((r) => `
    <div class="row">
      <label>Phone ${r}</label>
      <input data-role="${r}" data-field="label" value="${escapeHtml(roles[r].label)}" placeholder="Name on stage">
      <select data-role="${r}" data-field="serial">${opts(roles[r].serial)}</select>
      <label class="check"><input type="checkbox" data-role="${r}" data-field="audio" ${roles[r].audio ? "checked" : ""} ${audioState.available ? "" : "disabled"}> Play this phone's sound on this computer</label>
    </div>`).join("") +
    (audioState.available ? "" : `<p class="hint">Sound needs scrcpy: <code>brew install scrcpy</code>, then restart the deck server.</p>`) +
    (devices.length ? "" : `<p class="hint">No devices found by <code>adb devices</code> yet.</p>`);
  if (rows.dataset.html !== html) { rows.innerHTML = html; rows.dataset.html = html; }
}
document.getElementById("drawer-rows").addEventListener("change", (e) => {
  const { role, field } = e.target.dataset;
  if (!role) return;
  roles[role][field] = e.target.type === "checkbox" ? e.target.checked : e.target.value;
  if (field === "serial") {
    const other = role === "A" ? "B" : "A";
    const picked = devices.find((d) => d.id === e.target.value);
    if (picked && matches(picked, roles[other].serial)) roles[other].serial = ""; // swap-friendly
    slideEls.forEach((s) => s.querySelectorAll(".lp-body").forEach((b) => delete b.dataset.key));
  }
  saveRoles();
  e.target.blur();
  refreshDevices();
});

// ---- Live reload on deck file edits ------------------------------------------
try {
  const es = new EventSource("/api/reload");
  es.onmessage = () => location.reload();
} catch {}

// ---- Boot ---------------------------------------------------------------------
renderSlides();
fit();
go(Math.max(0, (parseInt(location.hash.slice(1), 10) || 1) - 1));
refreshDevices();
setInterval(refreshDevices, 4000);
pollScreens();
loadDemoSteps();
