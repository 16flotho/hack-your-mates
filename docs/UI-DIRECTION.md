# UI direction

## Concept: a friendly practice path

Use the clear progression cues of a language-learning app: one visible next step, small milestones, and lightweight rewards. Keep HackYourMates' own navy, teal, and warm paper palette and its calm security-training tone. The interface should feel encouraging without turning real people into targets or making a daily streak the goal.

## Main dashboard

- Put the user's next step first: finish the short lesson, then practice the fictional university email scenario with a consented group.
- Show a five-node path for the lesson, the available group email mission, and future text-message, phone-call, and QR-code missions. Future nodes are visibly locked and have no send action.
- Give earned group points a compact XP treatment. Use badges only for recorded outcomes, such as reporting before opening a message; do not invent progress for uncompleted activities.
- Keep group consent, recipient selection, AI-copy disclosure, and delivery status near the action they affect.

## Mobile layout

- Collapse content to one column and keep forms, lesson answers, and exercise status readable without horizontal page scrolling.
- Use a fixed four-item bottom bar for Home, Learn, Practice, and Report, with safe-area padding for devices with a home indicator.
- Keep buttons and form controls at least 44 pixels high, preserve visible keyboard focus, and use native controls for date/time and selection.
- Allow the path to wrap into two columns, and keep wide score tables in a horizontally scrollable container.

## Interaction and visual language

- Use rounded cards, short status labels, a single strong primary action per card, and a restrained progress highlight.
- Keep the app's existing privacy and consent explanations visible. Do not use timers, streak pressure, public shaming, or surprise delivery.
- Respect reduced-motion preferences. Use text alongside status color and icons so meaning is not color-only.

## Current MVP scope

The lesson and group email mission are active. SMS, phone-call, and QR-code nodes are static "Coming soon" placeholders; they do not submit forms or create deliveries. The path, XP summary, earned badges, mobile navigation, and consent-aware group dashboard are implemented in `hackyourmates/web.py` and `hackyourmates/static/app.css`.
