# Pitch deck with live phones

A browser slide deck in the app's "friendly security desk" style. One live demo slide shows both phones (emulators, USB, or wireless debugging) at full height, with a panel next to each phone that explains what is on its screen right now. A phone where nothing is happening is greyed out: screen off, home screen, another app, or waiting for the bait to land.

## Fast setup

```sh
presentation/setup.sh --keep-awake
```

The script checks node, adb and scrcpy (it installs scrcpy with Homebrew if missing), then lists every connected phone with its connection (USB, Wi-Fi or emulator), Android version, battery, whether HackYourMates is installed, and whether the phone reaches `fish.unexcellent.com`. It also checks the backend from the laptop, then starts the deck and opens it in Chrome. It does not stop on warnings, only when a required tool is missing.

| Option | What it does |
| --- | --- |
| `--check` | Run the checks only, don't start the deck |
| `--keep-awake` | Keep the phones' screens on (30 min timeout, stay on while charging). Recommended for the talk |
| `--restore` | Undo `--keep-awake` on the connected phones |
| `--reconnect` | Re-attach phones paired for wireless debugging that dropped off |
| `--no-open`, `--port N` | Don't open a browser / use another port |

To run the deck without the checks: `node presentation/server.mjs` (→ http://localhost:4173). There are no npm dependencies. Set `ADB=/path/to/adb` or `PORT=5000` when needed. Use Chrome (WebCodecs is used for smooth video) and press `F` for fullscreen.

## Shaky Wi-Fi

- **Plug the phones in with USB cables.** A phone on wireless debugging shares the venue Wi-Fi with the video, the screen reading and the sound.
- The same phone on USB and on Wi-Fi counts as one device: the deck uses USB when the cable is in and falls back to Wi-Fi when it's pulled, keeping its Phone A/B role.
- Wi-Fi phones automatically get a lighter stream (540 px wide, 2 Mbit/s) and a bigger sound buffer (200 ms). Tune with `WIFI_STREAM_WIDTH`, `WIFI_STREAM_BITRATE`, `WIFI_AUDIO_BUFFER_MS`.
- The deck itself needs no internet: no web fonts or CDN scripts. Only the app on the phones needs the backend. If the venue network struggles, put the phones on mobile data or a hotspot; `setup.sh` shows whether each phone reaches the backend.
- Streams and sound reconnect on their own after a drop; `setup.sh --reconnect` re-attaches a Wi-Fi phone that adb lost.

| Key | Action |
| --- | --- |
| `→` `Space` `PageDown` | Next slide (works with presenter clickers) |
| `←` `PageUp` | Previous slide |
| `F` | Fullscreen |
| `D` | Phone setup: pick which device is Phone A / Phone B, the name shown, and whether its sound plays |
| `M` | Mute / unmute all phone sound |
| `N` | Speaker notes (lines from `docs/ DEMO-PITCH.md`) |
| `S` / `X` | On the demo slide: record both phones as the next rehearsal step / drop the last step |
| `.` / `,` | On the demo slide: step forward / back through the recorded steps (back past the first returns to the live phones) |

Phones are assigned automatically in `adb devices` order; use `D` to change it (it is remembered in the browser). Phones can be plugged in or unplugged while the deck runs. A missing phone shows a placeholder, and a phone whose screen is off shows "Waiting for the picture".

## Rehearsal recordings

The demo slide can replay a recorded walk-through when the phones aren't at hand. Recording and replay use the same data as the live demo, so the panels read exactly the same.

1. Connect both phones with a current debug build and open the demo slide.
2. Walk through the demo. At each moment you want to keep, press `S`. The server saves each phone's screenshot plus the exact state `/api/screen` returned (foreground app, screen on/off, the app's logcat texts) to `demo-shots/NN-A.png` / `NN-A.json`, and appends the step to `demo-shots/steps.json`. A phone that didn't change since the last step reuses its files.
3. The toast names the panel each phone will show. "no panel match" means `screens.js` doesn't recognise that screen, so replay (and live) keeps the previous panel. `X` drops the last step if you pressed `S` at the wrong moment.

On the slide, `.` replaces the live phones with step 1, then 2, and so on; `,` goes back, and from step 1 back to the live phones. Leaving the slide returns to live. Replay runs each recorded state through `detectScreen` and the same panel code as live polling. Nothing on the slide marks it as a replay.

Recording refuses while HackYourMates is in front but sends no `HYM_SCREEN` texts (release build), because live would show no panel there either. Re-record after app UI changes: the recordings contain the app's texts from when they were made.

## Sound

Sound is on by default for both phones; untick **Play this phone's sound on this computer** in the `D` panel to turn it off for one. A phone's whole audio output (ringtone, the cloned-voice call, interview questions) then plays on the laptop, so it reaches the venue speakers through the laptop's audio out. A speaker badge next to the phone name shows the state: teal = playing, yellow = starting, grey = muted, coral = failed (hover for the reason; it retries every 3 s).

- While sound is forwarded, the phone's own speaker is silent, so there is no echo between the phone and the hall speakers.
- Needs Android 11 or newer and an unlocked phone when the sound starts.
- Emulators already play their sound through the Mac, so they don't need the switch.
- When sound starts, the server sets the phone's ringer to normal, turns Do Not Disturb off and puts ring and media volume to maximum. Otherwise a phone on silent or vibrate would swallow the ringtone of the simulated call before it reaches the laptop. Set the level on the laptop. The phones keep these settings after the talk.
- Sound keeps playing while the deck tab is in the background (it stays tied to the tab's open connection, not to its timers, which Chrome slows down in hidden tabs). If the tab is closed, the server stops the sound after 20 seconds. Stopping the server stops it too.
- Latency is about 60 ms on USB (`AUDIO_BUFFER_MS`) and 200 ms on Wi-Fi (`WIFI_AUDIO_BUFFER_MS`).

## How it works

- `server.mjs` serves the deck and talks to `adb`:
  - `/api/h264/:serial` streams `screenrecord --output-format=h264`, which `mirror.js` decodes with WebCodecs. If that fails, it falls back to PNG screenshots.
  - `/api/screen/:serial` returns the foreground app and whether the screen is on (`dumpsys activity`, `dumpsys power`, polled every 300 ms), plus the app's visible texts. Those texts come only from logcat: debug builds write them under tag `HYM_SCREEN` (`ScreenTextReporter.kt`) within ~250 ms of a change, and the server streams `adb logcat`. There is no `uiautomator` fallback.
  - `/api/record` saves and drops rehearsal steps (see above).
  - `/api/audio` starts and stops `scrcpy --no-video --no-window` per phone, as the deck asks.
- `screens.js` maps those texts to a screen (incoming call, "You got phished!", debrief, mail app, …) with a title and bullet points. To add or reword a screen, edit its entry; the first match wins.
- `deck.js` has the slide content (`SLIDES`). The live demo slide is the one with `demo: true` (`bare: true` hides the footer).
- A screen entry in `screens.js` with `idle: true` greys its phone out. The server also reports whether the screen is on (`dumpsys power`).

## Limits

- The panels need a debug build: release builds don't write `HYM_SCREEN` texts, so inside the app the panel stays on "Waiting". Screens outside the app (Gmail, launcher) are recognised by package name on any build, within about half a second.
- The deck reads the screens and plays their sound; it never sends input to the phones.
