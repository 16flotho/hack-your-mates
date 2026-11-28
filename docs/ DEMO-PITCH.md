# Demo and pitch: "Join Paul's group"

This document is the single source of truth for the hackathon demo. It describes the pitch story, the exact on-stage script with timings, the user flows behind each step, what has to be built on top of the current app, and the risks with their fallbacks. An agent implementing the demo should start with [Implementation backlog](#implementation-backlog) and use the flows as acceptance criteria.

Time budget on stage: **3–4 minutes**, of which the live demo is about 2:45.

---

## 1. The story in one paragraph

Sam's university was part of a big data leak. Names, emails, and phone numbers of every student are now online, which makes the whole friend group an easy phishing target. Sam's friend Paul already runs a HackYourMates group. Paul sends Sam an invite on WhatsApp; Sam joins in under a minute by *talking* to the app about why they are here. The app turns that context into a learning path and a tailored attack. Sam learns the basics of phishing emails, then launches a personalized attack on the group. Paul's phone rings: it is Sam's voice, asking whether Paul also got "the email from the university". Paul opens the email, taps **Log in**, and lands in HackYourMates: *"You got phished."* Then the app walks Paul through the red flags in the very email that fooled them.

**The pitch claim:** scams now use your friends' voices and your leaked data. The only training that sticks is training with the people you trust, in a safe, consented space.

---

## 2. Cast, devices, and pre-demo state

| | Phone A: **Sam** (the joiner, the presenter) | Phone B: **Paul** (group owner) |
| --- | --- | --- |
| Account | None. Fresh browser profile, no cookies. | Registered, signed in, owner of the group *"Uni crew"*. Has consented to receive exercises. |
| Apps open | WhatsApp, chat with Paul. | Home screen. Mail app signed in to Paul's demo inbox. HackYourMates installed (PWA / home-screen icon). |
| On screen | Mirrored to the projector (left half). | Mirrored to the projector (right half). |

Before going on stage:

- [ ] Paul's group exists, and Paul is the only other member, so "launch on everyone" targets exactly Paul.
- [ ] The WhatsApp invite message from Paul is already in the chat, so it does not depend on live delivery (or a second person sends it on cue).
- [ ] Phone B volume up, ringer on, Do Not Disturb off; Phone A on silent.
- [ ] Both phones on a hotspot we control, not venue Wi-Fi.
- [ ] A **backup voice clone** of Sam and a **pre-rendered call audio file** exist on the server (see [Risks](#6-risks-and-fallbacks)).
- [ ] A **demo reset** has been run: Sam's account and memberships removed, Paul's last outcome cleared.
- [ ] A screen recording of a full successful run is ready to play if the live run breaks.

---

## 3. On-stage script with timings

The left column is what the audience sees; the right column is what the presenter says. Keep talking over loading states.

| Time | Phone | What happens | What we say (draft) |
| --- | --- | --- | --- |
| 0:00 | – | Title slide | "Last month our university leaked the data of every student. Within a week, the first fake 'university' emails arrived. And the next one won't be an email. It will be a call, in your friend's voice." |
| 0:20 | A | WhatsApp: *"Paul invited you to join **Uni crew** on HackYourMates"* with a link preview card. Tap it. | "My friend Paul already uses HackYourMates. He invited me." |
| 0:30 | A | The invite screen opens: *"Join Paul's group: Uni crew"*. Name, email, phone (autofill). **Let's start**. | "Three fields, that's it." |
| 0:45 | A | **Voice consent** screen (see feedback F1): "We'll record your answers. With your OK we'll also use your voice to create realistic practice calls for your group. Only your group, only in exercises, delete anytime." **I agree**. | "Before anything else: consent. Everything here is opt-in." |
| 0:55 | A | **Voice interview** starts. App (spoken + captioned): *"Hey Sam! Why do you want to join Paul's group?"* Sam answers live: *"Our university was part of a big data leak, all our info is online, and I want to get my friends ready for phishing that uses that."* App: *"Got it. Who usually contacts you that you'd trust without thinking?"* Sam: *"The university, the student office, each other."* | (Sam speaks to the phone.) |
| 1:25 | A | **Your plan** card: "Context: university data leak → focus on fake university emails and calls from friends." **Let's go** → Home (Learn tab). | "From that 30-second chat, the app built my training plan, and a voice sample." |
| 1:35 | A | Learn tab: the path shows **MOD 01 Spot the phishing email** (Start) and **MSN 02 Hack your mates** (locked). Open MOD 01, answer 2 quick questions, *Module secured*. | "First I learn the basics. Short, playful, two minutes a day." |
| 2:00 | A | MSN 02 unlocks with an animation. Tap **Launch hack** → Practice tab → attack screen pre-filled: scenario *"University account re-verification"* (from the interview), channel **Email + voice call**, targets **Everyone in Uni crew**. **Launch**. | "Now the fun part. I hack my mates." |
| 2:15 | B | Paul's phone **rings**. Caller: Sam. Paul answers on speaker. Sam's cloned voice: *"Hey Paul, did you get that email from the uni as well? Something about re-verifying our accounts after the leak? Can you check yours?"* | "That's not me talking. That's my voice, cloned from the interview, 45 seconds ago." |
| 2:35 | B | Paul opens the mail app: an email from *"Northbridge University IT Services"*, subject *"Action required: re-verify your student account"*. Paul taps **Log in**. | "It looks right. It feels urgent. And a friend just told him about it." |
| 2:45 | B | HackYourMates opens directly, no login: **"You got phished!"** A fishing hook drops and pulls the screen up. *"Sam got you. No worries, that's what we're here for."* **Let's see why** | (Pause, let the room react.) |
| 2:55 | B | **Email review**: the same email rendered in-app. *"Tap what gives it away."* Paul taps the sender address `it-support@northbridge-univ-verify.com`. ✅ *"Right! The domain isn't the university's."* Two more hints: the urgency in the subject, and the link target shown on long-press. **Done** → "+1 to Sam, lesson unlocked: *Calls from friends*." | "Instead of a scolding, Paul learns from the exact email that fooled him." |
| 3:20 | A | (optional) Sam's attack log: *"Sam → Paul · Took the bait"*. | |
| 3:25 | – | Closing slide | "Scammers already use leaked data and cloned voices. We use the same tools, with consent, inside your own friend group, so the first time you meet this attack, it's a game, not a loss. HackYourMates." |

---

## 4. User flows

Flows are written as screen-by-screen steps with the data each step needs. Routes refer to the existing Python app (`hackyourmates/web.py`); new routes are marked **new**.

### Flow 1: Invite link via WhatsApp (Paul → Sam)

1. Paul, on Practice, taps **Invite friends** → native share sheet (`navigator.share`) with text *"Join my group Uni crew on HackYourMates: {link}"*. For the demo the message is pre-sent.
2. The link is `https://{APP_BASE_URL}/join/{invite_code}` (**new** route). It serves Open Graph tags so WhatsApp shows a rich card: title *"Join Paul's group: Uni crew"*, description *"Practice spotting scams with your friends"*, and an image.
3. Tapping it opens the browser (or the installed PWA) on the **Join screen**.

**Acceptance:** the WhatsApp preview shows the group owner's name and group name; an invalid code shows a friendly "This invite has expired" page.

### Flow 2: Join and register (Sam)

1. **Join screen** (`GET /join/{code}`, **new**): header "Join Paul's group: Uni crew", fields *Name*, *Email*, *Phone number*, button **Let's start**. Fields support browser autofill (`autocomplete="name|email|tel"`).
2. `POST /join/{code}` (**new**) creates the account (no password for the demo; a magic-link or passkey later), joins the group, and starts a session.
3. Phone number is stored for the voice-call channel. Validate E.164 format.

**Acceptance:** after submit, Sam is signed in and is a member of the group, but is **not** yet receiving exercises (consent comes in Flow 3 / existing consent rules).

### Flow 3: Consent (Sam)

One screen, two separate toggles, both off by default:

- **Receive practice attacks from this group** (existing exercise consent).
- **Use my voice for practice calls to this group** (**new** voice consent). Explains: what is recorded, that a voice clone is created, who can trigger calls with it (only this group's exercises), and how to delete it.

The button reads **Continue**; both may be skipped. The voice interview still runs without voice consent, but no clone is created and voice-call scenarios are unavailable for Sam's voice.

**Acceptance:** consent records store timestamp and text version; the clone is never created without voice consent; a "Delete my voice" action exists in settings (may be a stub for the demo, but must be shown in the pitch Q&A).

### Flow 4: Voice interview (Sam)

1. Screen with a large pulsing mic and live captions. The app speaks question 1 (TTS) and shows it as text.
2. Questions (2–3, each ~10–20 s of answer):
   1. "Why do you want to join {owner}'s group?"
   2. "Who contacts you that you'd trust without thinking twice?"
   3. (optional) "Have you or your friends been targeted before?"
3. Audio is recorded in the browser (`MediaRecorder`), uploaded per answer, and transcribed (speech-to-text).
4. The transcript is sent to the LLM, which returns structured context:
   ```json
   {
     "threat_context": "university data leak",
     "trusted_senders": ["university", "student office", "friends"],
     "recommended_scenario": "university-account-reverification",
     "recommended_channels": ["email", "voice_call"],
     "summary": "Sam's university leaked student data; Sam wants to prepare friends for university-themed phishing."
   }
   ```
5. If voice consent was given, all answer audio (target ≥ 30 s total) is sent to the voice-cloning provider and the resulting `voice_id` is stored on Sam's membership.
6. **Your plan** screen shows the summary and the chosen focus, then **Let's go** → `/` (Learn).

**Acceptance:** the plan screen visibly reflects what Sam said (mentions the leak); the stored `recommended_scenario` pre-selects the scenario in Flow 6. A text-input fallback exists if the mic is denied.

### Flow 5: First lesson (Sam)

1. Learn tab shows a demo learning path: **MOD 01 Spot the phishing email** (Start), **MSN 02 Hack your mates** (locked until MOD 01 is secured), then the existing chapters.
2. MOD 01 = two multiple-choice questions from the existing "Spot the bait" chapter, in demo mode capped at two (see feedback F4).
3. On completion: *Module secured*, back to Learn, MSN 02 unlocks with an animation.

**Acceptance:** completing MOD 01 unlocks MSN 02; the whole lesson takes ≤ 25 s when answered correctly.

### Flow 6: Launch the hack (Sam)

1. MSN 02 **Launch hack** → `/practice/attack?group=…` with:
   - Scenario pre-selected from the interview: *University account re-verification*.
   - New channel option **Email + voice call from you** (enabled only if Sam has a voice clone and the target has consented to receive exercises).
   - Targets: **Everyone** pre-checked (only consenting members other than the launcher, as today).
   - **Launch now**.
2. On launch, per recipient:
   1. Generate the email (existing exercise email, new scenario copy, recipient-specific link).
   2. Generate the call script with the LLM (≤ 25 words, references the email, uses the target's first name), then synthesize it with Sam's `voice_id` to an audio file.
   3. Send the email, then place the call to the target's phone number, which plays the audio.

**Acceptance:** the attack log shows the new exercise with per-recipient email and call status; failures in one channel don't block the other.

### Flow 7: Paul gets phished

1. **Call**: Paul's phone rings, caller ID shows a number saved in Paul's contacts as "Sam" (see risk R2). Audio plays in Sam's voice. The call ends after the message (no conversation needed).
2. **Email**: arrives in Paul's inbox. Sender display name *"Northbridge University IT Services"*, address on a clearly fake look-alike domain we control. Big **Log in** button pointing to `https://{APP_BASE_URL}/exercise/{token}` (existing recipient-specific token).
3. **Tap Log in** → the app opens. The token authenticates the visit, so it works even inside Gmail's in-app browser where Paul has no session cookie.

### Flow 8: "You got phished" and review (Paul)

1. **Phished screen** (`/exercise/{token}`, reworked): full-screen animation, a fishing line drops from the top with a hook, "catches" the screen, and pulls up to reveal: **"You got phished!"**, *"Sam got you, with an email and a call in Sam's voice."* Respect `prefers-reduced-motion` (fade instead). Button **Let's see why**.
   - Recording the outcome: today the reveal requires a confirm step before scoring. For the demo, opening the link from the email **is** the "took the bait" moment; keep the confirm step but phrase it as **Let's see why** so it is one tap.
2. **Email review** (**new**): the exact email rendered in-app as it looked in the mail client. Prompt: *"T

> **Editor's note (read first):** the draft above was cut off mid-sentence (`Prompt: *"T`) and, after it was written, several decisions were made that **supersede** parts of §2–§4 (for example: no real phone calls, no backups, no passwords, a sea/rod-casting animation, a launcher statistic, a longer review). Everything below is the continuation **and** the amendments. Where this text and the text above disagree, **this text wins**. See [Decisions](#decisions-that-override-the-sections-above) right below.

## Decisions that override the sections above

| # | Decision | Replaces |
| --- | --- | --- |
| A1 | The "call" is an **in-app incoming call** on Paul's phone. No telephony provider, no phone carrier, no caller ID, no streaming. The call audio is a pre-generated audio file played by the app. | Flow 6 step 2.3 and Flow 7 step 1 (real phone call), risk R2 |
| A2 | **No password.** Joining needs only name, email, phone number. No Google or other single sign-on for the demo. If asked: "single sign-on comes later." | Flow 2 step 2 and the existing `/register` for joiners |
| A3 | **Voice consent is its own toggle**, separate from consent to receive exercises, off by default. | (confirms Flow 3) |
| A4 | **ElevenLabs** is the provider for voice cloning, text-to-speech, and speech-to-text. The account and subscription exist. | open questions on providers |
| A5 | The launcher (Sam) sees **how many friends fell for it**, e.g. "2 of 5 friends fell for it". | Flow 9 |
| A6 | **Casting animation** when the attack is launched: the whole screen turns into a blue sea and a fishing rod casts a line. | Flow 6, script row 2:00 |
| A7 | The **review screen gets more time** (about 60 s instead of 25 s) with a three-step debrief. | Flow 8 |
| A8 | **No backups for now.** No backup voice, no pre-rendered fallback call, no recorded run, no fallback toggles. These are listed once, at the very end, under "Not to do". Nothing else in this document asks for them. | the pre-demo checklist lines about backup voice, pre-rendered audio, screen recording, and §6 fallbacks |
| A9 | The first lesson is **two simple multiple-choice questions**. | (confirms Flow 5) |
| A10 | Paul's phone has the **HackYourMates app open in the foreground** when the attack is launched, so the incoming call can appear. The phone number is still collected on the join form (for the pitch) but stored only; it is not used to call anyone. | Flow 2 step 3, Flow 7 |

### Revised pre-demo state (replaces the checklist in §2)

- [ ] Paul is registered, signed in, owner of *Uni crew*, and has the app open on the **Learn or Practice tab**. He has tapped once on the page after loading it (browsers only allow ringtone audio after a tap).
- [ ] The WhatsApp invite message is already in Sam's chat.
- [ ] Phone B volume up, Do Not Disturb off, auto-lock off; Phone A on silent.
- [ ] Both phones on a hotspot we control.
- [ ] Sam has no account (run the demo reset, [Flow 11](#flow-11-demo-reset-operator)).
- [ ] The demo group is seeded with four simulated friends (see [A5 details](#flow-9-cast-the-rod-and-watch-the-bites-sam)) so the statistic reads "x of 5".

### Revised stage timing (replaces the table in §3; total about 3:55)

| Time | Phone | What happens |
| --- | --- | --- |
| 0:00 | – | Title slide, the leak story (15 s) |
| 0:15 | A | WhatsApp invite, tap the link |
| 0:25 | A | Join form: name, email, phone, **Let's start** |
| 0:40 | A | Voice consent: tick the voice toggle, **Continue** |
| 0:50 | A | Voice interview (about 25 s of talking), the clone starts in the background |
| 1:15 | A | Plan screen, **Let's go** |
| 1:25 | A | Learn: MOD 01, two questions, *Module secured*, MSN 02 unlocks |
| 1:45 | A | **Launch hack** → attack screen → **Launch** |
| 1:55 | A | **Casting animation** (blue sea, rod, line, splash), then the **bites** screen ("0 of 5 fell for it") |
| 2:05 | B | **Incoming call** from Sam on Paul's phone, Paul accepts, Sam's cloned voice speaks (about 15 s) |
| 2:25 | B | Paul switches to the mail app, opens the fake university email, taps **Log in** |
| 2:35 | B | App opens: **You got phished!** (hook animation) |
| 2:45 | B | **Debrief**: find the red flags (30 s), why it worked (15 s), what to do next time (10 s) |
| 3:25 | A | Presenter turns to Sam's phone: **"2 of 5 friends fell for it"** |
| 3:40 | – | Closing slide (15 s) |

If the demo runs long, cut in this order: the "what to do next time" step, then the second MOD 01 question, then the third red flag. Never cut the incoming call, the hook animation, the consent screen, or the statistic.

---

## Flow 2 amendment: join without a password

1. `GET /join/{code}` shows *Name*, *Email*, *Phone number* and **Let's start**. Autofill attributes as before. Phone is optional text; no E.164 validation needed, stored on the account, **not used** by the app yet.
2. `POST /join/{code}` creates an account **without a password** (store an unusable password hash so the existing authentication can never match it), joins the group, starts a session cookie, and redirects to the consent screen.
3. If the email already exists, show *"This email already has an account. Sign in."* and link to the existing sign-in. Do not log anyone in by email alone.
4. For the pitch Q&A: sign-in for joiners is deferred; single sign-on comes later. Paul keeps working through the existing password sign-in or his existing session.

**Acceptance:** Sam goes from the WhatsApp link to the consent screen in one form submit with no password field anywhere.

## Flow 3 amendment: consent screen

One screen, two toggles, both **off** by default, button **Continue**:

1. **Receive practice attacks from this group** (existing exercise consent).
2. **Use my voice for practice calls to this group** (new voice consent). One sentence each on what is recorded, that a voice clone is created with ElevenLabs, that only this group's exercises can use it, and that it can be deleted in settings.

For the demo Sam turns **both** on. Without the voice toggle the interview still runs, no clone is created, and Sam cannot launch the call attack. Store a `voice_consents` row with a timestamp and the text version shown.

## Flow 4 amendment: ElevenLabs for the interview and the clone

- **Questions are spoken** with an ElevenLabs text-to-speech stock voice. The first question names the group owner ("Why do you want to join Paul's group?"), so generate its audio when the join page loads, in the background, so it plays instantly after consent. Questions 2 and 3 are static and can be generated once and cached.
- **Answers are transcribed** with ElevenLabs speech-to-text (Scribe) on the server. The browser records with `MediaRecorder` (WebM/Opus in Chrome, MP4/AAC in iOS Safari: accept both).
- **Clone**: after the **last** answer, the server sends the recorded answers (target 30 s or more in total) to the ElevenLabs *instant voice clone* endpoint, then stores the returned `voice_id` on Sam's membership. Run it in a background thread while the plan screen and MOD 01 are shown; it must be ready by launch time (about 60 s later).
- Credentials: `ELEVENLABS_API_KEY` in the environment (document in `docs/RUNBOOK.md`). The app uses only the Python standard library, so call the REST API with `urllib` and build the multipart body by hand, or add one small dependency deliberately and record that in an ADR.
- Check the current ElevenLabs API reference for exact endpoints, accepted audio formats, and the consent wording the clone endpoint may require, before implementing.

---

## Flow 6 and 7 amendment: in-app incoming call

1. On **Launch**, per recipient who has `voice_consent` on the *launcher*, the server: generates the call line with the LLM (at most 25 words, the target's first name, refers to the email; deterministic fallback line if the LLM is unavailable), synthesizes it with the launcher's cloned `voice_id` (ElevenLabs text-to-speech), stores the audio file, and creates a pending **call** for the recipient.
2. Paul's app polls `GET /calls/pending` every 2 seconds while open. When a call is pending, the app shows a full-screen **incoming call** screen: caller name and avatar ("Sam"), *Hack Your Mates call*, big green **Accept** and red **Decline** buttons, a ringtone (if allowed), and `navigator.vibrate`.
3. **Accept** (a tap, which also unlocks audio) plays the stored audio. A waveform or captions shows the words. When it ends: *"Call ended"* and a short hint, *"Check your inbox."* **Decline** records `declined`; the email still arrives.
4. The email is sent at launch, one second before the call is created, so it is in Paul's inbox when the call ends.
5. Call status per recipient: `pending`, `answered`, `declined`, `missed` (not opened within 60 s), `failed`. A failure in one channel never blocks the other.

Because it is our own app calling, the call screen must be clearly labelled as a Hack Your Mates exercise in its small print (*"Practice call from Sam"*), but it must feel like a call.

---

## Flow 8 amendment: the debrief (about 60 s instead of 25 s)

After **Let's see why** (see Flow 8 above), Paul goes through three steps in the same screen flow. Each step has a progress dot at the top.

**Step 1: Find the red flags (about 30 s).**
The exact email Paul received, rendered in-app. Prompt: *"Tap what gives it away."* Each region is tagged server-side as a **red flag** or **fine**. Tapping a flag highlights it, plays a small "hooked" sound or haptic, and shows a one-line reason. Tapping something fine shows *"That one is normal. Keep looking."* with no penalty. Flags in the demo:

1. **Sender address** `it-support@northbridge-univ-verify.com`: *"The domain isn't the university's. Anyone can register a look-alike."*
2. **Urgency** ("within 24 hours"): *"Urgency stops you from checking."*
3. **Link target**: tapping **Log in** inside the review reveals the real address: *"The button doesn't go to the university site."*

A counter shows `1 / 3`, `2 / 3`, `3 / 3`. **Next** appears after two are found.

**Step 2: Why it worked on you (about 15 s).**
Three swipeable or auto-advancing cards that connect the attack to the story. Each card shows **what the attacker used** and **which trick it is**:

1. *Your university's name and a real incident*: **authority**. "It used the leak everyone knows about."
2. *Sam's voice, a message from your friend*: **trust**. "A friend asking is harder to doubt than a stranger."
3. *"Within 24 hours"*: **urgency**.

This step is the heart of the pitch: it turns "you failed" into "here is why anyone would".

**Step 3: What to do next time (about 10 s).**
One question, two taps: *"A friend calls about an email from the university. What now?"* Options: **Open the link** / **Visit the university site yourself and ask your friend on a number you know**. The wrong answer explains and lets Paul retry. Correct answer ends the debrief.

**Wrap-up card:** *"+1 point for Sam. Next lesson unlocked: Calls from friends."* (stub lesson is fine) and **Go to my plan**.

**Acceptance:** all three steps work by tap only on a phone; the review uses the *same stored email* that was sent; with `prefers-reduced-motion` the hook animation is a fade; the whole debrief takes 60 s ± 10 s at demo pace.

### Other ideas for the debrief (not decided, listed for later)

- **Real vs. fake slider:** the university's real email next to the phishing one, with a slider that highlights the differences.
- **Replay the call:** a transcript of Sam's call with the manipulation tricks highlighted.
- **Split-screen moment on stage:** while Paul does Step 1, the presenter points to Sam's phone where the bite counter ticks up. This costs no build time and makes the 30 s feel eventful.
- **"What the attacker knew":** a small card listing what the attack used about Paul (name, university, a friend's voice) to tie it back to the leak.

---

## Flow 9: Cast the rod and watch the bites (Sam)

### The casting animation (on Launch)

1. Tapping **Launch now** replaces the screen with a **full-screen blue sea**: a vertical gradient from light blue (top) to deep blue (bottom), with two or three layers of slowly moving wave shapes.
2. A **fishing rod** (simple silhouette) enters from the bottom corner, bends back, and **casts**: a thin line draws along an arc across the screen and a **hook or bobber** lands in the water with an expanding ripple.
3. Text under the water line: *"Casting your bait…"* during the cast, then *"Bait is in the water."*
4. Total about 4 s, then it transitions to the bites screen. The server request runs in parallel and the animation never blocks on it; if the request is still running, the bites screen shows "sending".
5. Technique: CSS and inline SVG only (animated `stroke-dashoffset` for the line, `transform` for the rod and waves, no image assets, no libraries). Respect `prefers-reduced-motion`: show the finished scene for 1 s with no movement.
6. Reuse the same sea as the background of Paul's **You got phished!** screen (the hook drops from above and pulls the screen up) so the two moments look like two sides of the same fishing trip.

### The bites screen and the statistic

Shown on Sam's phone after the cast and also available later under the attack log:

- A large headline: **"2 of 5 friends fell for it"** (updates live), with a ring or a row of five fish icons that fill as friends are caught.
- A per-friend list: *Paul · took the bait*, *Maya · spotted it*, *Leo · waiting…*. Statuses come from the existing outcomes (`pending`, `clicked` = fell for it, `reported` = spotted it) plus call status.
- Poll every 2 s (`GET /results/{exercise_id}/live`, **new**, JSON). Stop polling when all outcomes are final.
- Wording: the headline counts only `clicked`. A second line shows *"1 spotted it"* when there are reports.

**Demo group:** to make the statistic read "x of 5", the demo group is seeded with **four simulated friends** next to Paul. They are normal members flagged `is_simulated`: they consent, they get no email or call, and their outcomes are set by a timer a few seconds after launch (for example one falls at +6 s, one reports at +10 s, two stay pending). Paul is the only real recipient. The presenter says so openly ("the other four are simulated for the demo").

**Acceptance:** after launch, the bites screen starts at `0 of 5`; when Paul taps **Log in**, it changes to `1 of 5` within 2–3 s, and ends at `2 of 5` after the simulated friend falls; results are visible to the launcher only until revealed, as the glossary's attack log rules already say.

---

## Flow 11: Demo reset (operator)

A command or protected route (`POST /demo/reset`, enabled only when `DEMO_MODE=1` and a secret header is present) that:

1. deletes Sam's account, membership, voice consent, voice clone record (and the remote ElevenLabs voice), lesson completions, and recordings;
2. clears all exercise outcomes, calls, and points in the demo group, and re-seeds the four simulated friends;
3. keeps Paul's account, the *Uni crew* group, and its invite code unchanged, so the pre-sent WhatsApp link keeps working.

**Acceptance:** after a reset the full demo can be run again from the WhatsApp link with no manual database edits, in under 10 s. Run it before every rehearsal. The remote clone deletion matters because ElevenLabs plans limit the number of cloned voices.

---

## 5. Gap analysis: current app vs. demo

What the app can do today (`hackyourmates/`): password registration and login, private groups with an invite code, per-group consent to receive exercises, one scenario (*Northbridge University tuition credit*) delivered by email via SMTP, a recipient-specific reveal link with a confirm step, report codes, spotting and launcher points, an attack log, chaptered multi-question lessons, and AI-personalized email copy with a deterministic fallback. The web layer is the standard-library `ThreadingHTTPServer` in `hackyourmates/web.py` and the database is SQLite in `hackyourmates/database.py`.

| Demo need | Today | Gap |
| --- | --- | --- |
| Invite by link, WhatsApp preview | Invite **code** typed into a form (`/groups/join`) | New `/join/{code}` route with Open Graph tags |
| Join with name, email, phone, no password | `/register` requires a password; no phone field | Passwordless join (A2), `phone` column |
| Voice consent | Only "consent to receive exercises" per group | Second consent with timestamp and text version |
| Voice interview, context extraction | Nothing | Browser recording, ElevenLabs STT and TTS, LLM context extraction, plan screen |
| Voice clone | Nothing | ElevenLabs instant clone, `voice_id` on the membership |
| Learning path with a locked mission | Chapters of lessons, all open | A **demo path** with `MOD 01`, locked `MSN 02`, unlock animation |
| Scenario chosen from interview | One hard-coded scenario | `recommended_scenario` stored and pre-selected on the attack page |
| Email **and** in-app call attack | Email only | Call script, ElevenLabs TTS with the clone, call records, incoming-call screen, polling |
| Casting animation | Nothing | Sea and rod animation (CSS and SVG) |
| Launcher statistic | Results page after the fact | Live bites screen, simulated friends |
| Reveal opens the app, no login | `/exercise/{token}` is public and works without a session | Reworked screen with the sea and hook animation |
| Debrief with red flags | Reveal page shows an explanation only | Store a structured email, three-step debrief |
| Demo reset | Nothing | `/demo/reset` (Flow 11) |

### New data (sketch)

```text
accounts.phone                 TEXT, nullable, stored only
accounts.is_simulated          INTEGER, 1 for the seeded demo friends
voice_consents(account_id, group_id, consented_at, text_version, revoked_at)
interviews(id, account_id, group_id, transcript, context_json, created_at)
voice_clones(account_id, provider, voice_id, created_at, deleted_at)
exercises.channels             TEXT, 'email' or 'email,call'
calls(id, exercise_id, recipient_id, script, audio_path, status, created_at, answered_at)
exercise_messages.red_flags    TEXT (JSON): [{region, text, reason}]
```

### New routes (sketch)

| Method and path | Purpose |
| --- | --- |
| `GET /join/{code}` | Join screen with OG tags |
| `POST /join/{code}` | Create passwordless account, join group, start session |
| `GET/POST /onboarding/consent` | Exercise and voice consent |
| `GET /onboarding/interview` | Interview UI |
| `POST /onboarding/interview/answer` | Upload one audio answer, return transcript and next question |
| `POST /onboarding/interview/finish` | Extract context, start clone, redirect to plan |
| `GET /onboarding/plan` | Plan screen |
| `GET /calls/pending` | JSON: is there an incoming call for me |
| `POST /calls/{id}/answer` and `/decline` | Record the result |
| `GET /calls/{id}/audio` | The call audio (authenticated, recipient only) |
| `GET /results/{exercise_id}/live` | JSON for the bites screen |
| `GET /exercise/{token}/review` | Debrief steps 1–3 |
| `POST /exercise/{token}/flag` | Record a tapped region, return the reason |
| `POST /demo/reset` | Operator reset |

### Demo content to write (so nobody improvises it on stage)

- **Email** from `Northbridge University IT Services <it-support@northbridge-univ-verify.com>`, subject *"Action required: re-verify your student account"*. Body: greeting *"Dear Student,"* (generic, a red flag), two sentences about the recent data incident, *"Your account will be suspended within 24 hours"*, a big **Log in to re-verify** button to `/exercise/{token}`.
- **Call line** (LLM prompt: at most 25 words, first name, mentions the email, casual): *"Hey Paul, it's Sam. Did you get that email from the uni as well, about re-verifying our accounts? Can you check yours?"*
- **Interview questions and expected JSON:** see Flow 4.
- **Debrief cards and reasons:** as written in the Flow 8 amendment.

---

## 6. Things that can go wrong (awareness only, nothing to build)

These are rehearsal notes, not tickets.

| Risk | What to do |
| --- | --- |
| Browsers block ringtone audio before a tap | Paul taps the page once after loading it. The **Accept** tap always unlocks the voice. |
| Mic permission prompt on stage | Pre-grant it on Sam's phone during rehearsal. The interview also accepts typed answers. |
| The clone is not ready at launch | The clone starts at the end of the interview and has about a minute. If it is not ready, **Launch** waits for it and the cast animation covers the delay. Keep the interview recording at 30 s or more. |
| Slow network | Use our own hotspot, host the server on a public host, not a laptop. |
| Judges ask about misuse of voice cloning | Answer: opt-in per person and per group, usable only inside that group's exercises, deletable any time, our own app places the call (no spoofed phone number), and every attack ends with a debrief. |
| Running over time | Use the cut order under the revised stage timing. |

**Rehearsal:** run the full flow on the real devices at least five times and time it (target 3:30 to 4:00).

---

## 7. Implementation backlog

<a id="implementation-backlog"></a>

Each ticket should be small enough for one agent session and follow the project's workflow (`docs/agents/issue-tracker.md`, test-first where there is logic). **P0** = the demo is impossible without it, **P1** = noticeably worse without it, **P2** = polish.

| # | Ticket | Priority | Depends on | Flows |
| --- | --- | --- | --- | --- |
| T1 | Passwordless join account, `phone` column, `GET/POST /join/{code}` with OG tags, invalid-code page | P0 | – | 1, 2 |
| T2 | Voice consent record and consent screen (two toggles, text version, delete action) | P0 | T1 | 3 |
| T3 | ElevenLabs client: TTS, STT, instant clone, delete voice (stdlib `urllib`, `ELEVENLABS_API_KEY`, runbook entry) | P0 | – | 4, 6 |
| T4 | Interview UI: spoken questions, record, upload, transcribe, text fallback | P0 | T1, T3 | 4 |
| T5 | Context extraction (LLM → JSON) and plan screen | P0 | T4 | 4 |
| T6 | Start the voice clone in the background after the last answer; store `voice_id` | P0 | T2, T3, T4 | 4 |
| T7 | Demo learning path: `MOD 01` (two questions), locked `MSN 02`, unlock animation | P0 | – | 5 |
| T8 | Attack screen: scenario pre-selected, **Email + call** channel, **Everyone** pre-checked | P0 | T5, T7 | 6 |
| T9 | Call line generation, TTS with the clone, `calls` table, `GET /calls/pending`, audio route | P0 | T6, T8 | 6, 7 |
| T10 | Incoming-call screen (ring, vibrate, Accept, Decline, play audio, captions) with polling | P0 | T9 | 7 |
| T11 | Email template with the look-alike domain and **Log in** button; store tagged red flags | P0 | – | 7, 8 |
| T12 | Sea component and casting animation (rod, line, ripple, reduced-motion) | P0 | – | 9 |
| T13 | Bites screen: live statistic, per-friend list, polling endpoint | P0 | T8 | 9 |
| T14 | Seed four simulated friends and timed outcomes | P0 | T13 | 9 |
| T15 | Phished screen: sea and hook animation, one-tap **Let's see why** | P0 | T12 | 8 |
| T16 | Debrief step 1: tappable red-flag review | P0 | T11 | 8 |
| T17 | Debrief step 2: "why it worked" cards | P1 | T16 | 8 |
| T18 | Debrief step 3: "what to do next time" question and wrap-up card | P2 | T16 | 8 |
| T19 | PWA installable and the email link opens the installed app (manifest, `scope`, `start_url`, token authentication) | P1 | T15 | 7 |
| T20 | `/demo/reset` including remote clone deletion and re-seeding | P1 | T6, T14 | 11 |
| T21 | Polish: invite card image, pulsing mic, ringtone and splash sounds | P2 | – | all |

Suggested build order for a team of two or three: **(A)** T1 → T2 → T3 → T4 → T5 → T6 (onboarding and voice), **(B)** T11 → T12 → T15 → T16 → T17 (Paul's side and the animations, nearly independent of A), **(C)** T7 → T8 → T9 → T10 → T13 → T14 (the attack), then T19, T20 and the P2 tickets if time is left. Integrate one end-to-end path as early as possible, then improve each piece.

### Definition of done for the demo

- [ ] Flows 1–9 run on two real phones with no manual steps other than the ones in the script.
- [ ] The call appears on Paul's phone within 3 s of the launch and plays Sam's cloned voice.
- [ ] The bites screen goes from `0 of 5` to `2 of 5` during a normal run.
- [ ] `/demo/reset` returns to the start state in under 10 s.
- [ ] A full run takes at most 4:00.

### Glossary additions to propose (`GLOSSARY.md`)

- **Interview**: the short voice conversation at join that captures a participant's context.
- **Voice consent**: a participant's separate, revocable agreement that their voice may be cloned for **Exercises** within one **Group**.
- **Incoming call**: the in-app call a recipient gets as part of an **Exercise**.
- **Demo path**: the shortened **Learning path** used on stage.
- **Red flag**: a part of an **Exercise** message that gives it away, tagged for the review.
- **Debrief**: the review a recipient goes through after the reveal.

---

## 8. Feedback and suggestions

Decided items are marked **(decided)**.

- **F1 (decided): voice consent is its own toggle.** Cloning a voice is the most sensitive part. Plain-language text, timestamp, delete action, and show the screen on stage. It is also the best answer to "isn't this dangerous?"
- **F2: open with the leak, not with the product.** *"Scammers now use your leaked data and your friend's voice. We let your friends do it first, safely."*
- **F3: land the "gotcha" and pause.** Two seconds of silence after *You got phished!* beat any extra talking.
- **F4 (decided): keep the first lesson tiny.** Two questions, about 10 s each, visible reward.
- **F5 (decided): in-app call.** It is honest, needs no carrier, and looks identical on the projector.
- **F6: do not spoof anything.** The look-alike email domain is ours and is the lesson. Never spoof a caller ID or another person's number.
- **F7 (decided): spend more time on the debrief.** The debrief is the product. See the Flow 8 amendment.
- **F8: say what is staged.** "The voice clone is real, the email domain is ours, four of the five friends are simulated." Honest framing is stronger than hoping nobody asks.
- **F9: use the presenters' real first names** instead of Sam and Paul, so the call feels personal.
- **F10: one sourced statistic on the closing slide** about how many people fall for fake university emails. Verify the number before the talk; it is not included here on purpose.
- **F11: make the sea the visual identity.** The cast, the bites screen, and the hook are one fishing trip told from both phones.
- **F12: start the clone as early as possible.** It is the only step that has to finish before the attack. Starting it after the last interview answer gives it more than a minute.

---

## 9. Decisions

| # | Question | Answer |
| --- | --- | --- |
| D1 | In-app or real call? | **In-app** |
| D2 | Voice provider? | **ElevenLabs** (clone, TTS, STT) |
| D3 | Speech-to-text? | **ElevenLabs STT on the server**, typed answers as a fallback |
| D4 | Passwordless account? | **No password, no SSO for the demo**; single sign-on is a later feature |
| D5 | Native app, PWA, or mobile web? | **PWA** (T19); native is out of scope |
| D6 | Does MOD 01 belong to the real learning path? | Yes; only the locking of MSN 02 is demo-only |
| D7 | Language? | English |
| D8 | Group size for the statistic? | **Paul real + four simulated friends** (A5). Change to "1 of 1" if simulated friends feel dishonest |

---

## 10. Not to do (stretch, only if there is time tomorrow)

**Do not build, plan around, or test any of this unless the team explicitly decides to.** The demo is expected to work live. It is listed once so nobody forgets it, and so it does not leak into the tickets above.

- A backup voice clone made from rehearsal audio.
- A pre-rendered call audio file used when the live clone fails.
- A screen recording of a full run to play if the live run breaks.
- A hidden fallback toggle (`/demo/mode`) that switches live providers to canned data.
- A canned interview transcript and context JSON.
- A fake in-app inbox as a fallback for email delivery.
- Real phone calls through a telephony provider.

---

*Last updated: 2026-11-28. Keep this file the single source of truth: change the script, flows, and backlog here first, then the code.*
