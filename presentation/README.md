# Pitch deck with live phones

A browser slide deck in the app's "friendly security desk" style. Demo slides mirror the connected Android phones (emulators, USB, or wireless debugging) live, and a panel next to each phone explains what is on its screen right now.

## Run

```sh
node presentation/server.mjs     # → http://localhost:4173
```

Node 18+ and `adb` on the `PATH`; there are no npm dependencies. Set `ADB=/path/to/adb` or `PORT=5000` when needed. Open the page in Chrome (WebCodecs is used for smooth video) and press `F` for fullscreen.

| Key | Action |
| --- | --- |
| `→` `Space` `PageDown` | Next slide (works with presenter clickers) |
| `←` `PageUp` | Previous slide |
| `F` | Fullscreen |
| `D` | Phone setup: pick which device is Phone A / Phone B and the name shown |
| `N` | Speaker notes (lines from `docs/ DEMO-PITCH.md`) |

Phones are assigned automatically in `adb devices` order; use `D` to change it (it is remembered in the browser). Phones can be plugged in or unplugged while the deck runs. A missing phone shows a placeholder.

## How it works

- `server.mjs` serves the deck and talks to `adb`:
  - `/api/h264/:serial` streams `screenrecord --output-format=h264`, which `mirror.js` decodes with WebCodecs. If that fails, it falls back to PNG screenshots.
  - `/api/screen/:serial` returns the visible texts (`uiautomator dump`) and the foreground app (`dumpsys activity`).
- `screens.js` maps those texts to a screen (incoming call, "You got phished!", debrief, mail app, …) with a title and bullet points. To add or reword a screen, edit its entry; the first match wins.
- `deck.js` has the slide content (`SLIDES`). Demo slides set `phones: ["A"]` or `["A", "B"]`.

## Limits

- `uiautomator dump` waits until the screen stops animating, for up to about 10 seconds. On animated screens (the sea, a ringing call) the bullets can lag by that much. The foreground app (for example switching to Gmail) updates within about a second.
- Only one `uiautomator` can run per device. Don't run other UI-automation tools (Appium, Maestro, `uiautomator dump`) on the same phone while the deck is open.
- The deck reads the screens and never sends input to the phones.
