# UI direction

## Concept: a friendly security desk

The app borrows the visual language of security tooling and keeps it approachable. Lessons are numbered training modules (`MOD 01`) that turn **Secured** when finished, and overall progress is shown as **shield strength**. Surfaces are cool grey on a faint dot grid, with a dark navy briefing panel, ink outlines, hard offset shadows on interactive elements, and monospace for IDs, codes, and statuses. Accents stay teal (secured), coral (attacks, next step), and sun (rewards). Avoid hacker clichés such as green-on-black terminals, matrix rain, skulls, and padlock clip art, and avoid language-app clichés such as winding node paths and mascots.

## Two tabs

The signed-in app has two tabs: **Learn** (`/`) and **Practice** (`/practice`). They sit in the top bar on desktop and in a fixed bottom bar on phones.

### Learn

- A dark briefing panel ("Train your scam radar") with one primary action (start or continue training) and a shield-strength ring showing the share of secured modules.
- A grid of module cards in path order: each lesson, with the group email mission second (`MSN 02`, links to Practice). Cards show a module number, an icon, the title, and a status: **Start** for the next module (coral offset shadow), **Secured** for finished ones (teal), **Not started** otherwise. Expert and Mission cards carry a small tag.
- A stat strip (XP, secured modules, badges) and a badges card with hexagon badges. Badges only light up for recorded outcomes; unearned ones stay grey with how to earn them.
- The lesson page shows the module number and status above the lesson; a correct answer offers "Module secured. Back to training".

### Practice

- Group chips to switch groups, plus a "New group" chip that opens `/groups/new` (create or join).
- A slim group header with member and receiving counts and the invite code. The consent opt-in callout appears only when the user is not receiving exercises.
- One coral "Launch an attack" card that opens a separate screen (`/practice/attack?group=…`), with the **Attack log** below it: "A → B" rows color-coded by outcome (coral "Took the bait", teal "Spotted it", grey "Waiting", blue "Scheduled"). Each row also says its outcome in text. The latest six rows show; older ones fold into "Show more".
- A side column with the ranking and the report form ("Got a suspicious email?").
- The attack screen is a three-step form: pick the bait (scenario), choose targets (only consenting members other than the launcher), and choose now or later. The AI-copy disclosure sits just above the send button. A dashed **Test run** card next to it sends the same email to the user's own address.

"Attack" is the user-facing word for launching an **Exercise**; the domain term in code and docs stays "exercise".

## Mobile layout

- Collapse content to one column without horizontal page scrolling. On Learn, stats come first, then the path, then badges.
- Use a fixed two-item bottom bar for Learn and Practice, with safe-area padding for devices with a home indicator.
- Keep buttons and form controls at least 44 pixels high, preserve visible keyboard focus (custom tiles keep their native inputs focusable), and use native controls for date/time.

## Interaction and visual language

- Use flat cards, ink-outlined buttons with a hard offset shadow, short status labels, and a single strong primary action per card. Icons are inline SVG; no emoji or glyph icons.
- Keep the app's existing privacy and consent explanations visible. Do not use timers, streak pressure, or surprise delivery. The attack log shows outcomes within a private, consenting group; keep its wording light ("Took the bait"), never mocking.
- Respect reduced-motion preferences. Use text alongside status color and icons so meaning is not color-only.

## Current MVP scope

The lesson and group email mission are active. SMS, phone-call, and QR-code nodes are static "Coming soon" placeholders; they do not submit forms or create deliveries. The tabs, path, badges, ranking, attack screen, and mobile navigation are implemented in `hackyourmates/web.py` and `hackyourmates/static/app.css`.
