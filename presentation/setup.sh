#!/usr/bin/env bash
# One-command setup for the HackYourMates pitch deck (macOS).
#
#   presentation/setup.sh               check everything, then start the deck and open it
#   presentation/setup.sh --check       only run the checks
#   presentation/setup.sh --keep-awake  also keep the phones' screens on for the talk
#   presentation/setup.sh --restore     undo --keep-awake on the connected phones
#
# Other options: --reconnect (re-attach Wi-Fi debugging phones), --no-open, --port N.
# Venue Wi-Fi tends to be shaky: plug the phones in with USB cables where you can.
# The deck switches between USB and Wi-Fi for the same phone automatically.

set -u
cd "$(dirname "$0")/.." || exit 1

PORT=4173
CHECK_ONLY=0
KEEP_AWAKE=0
RESTORE=0
RECONNECT=0
OPEN=1
BACKEND=https://fish.unexcellent.com
APP_ID=com.hackyourmates.app
STATE_DIR="${TMPDIR:-/tmp}/hym-deck"

while [ $# -gt 0 ]; do
  case "$1" in
    --check) CHECK_ONLY=1 ;;
    --keep-awake) KEEP_AWAKE=1 ;;
    --restore) RESTORE=1 ;;
    --reconnect) RECONNECT=1 ;;
    --no-open) OPEN=0 ;;
    --port) PORT="$2"; shift ;;
    -h|--help) sed -n '2,12p' "$0" | sed 's/^# \{0,1\}//'; exit 0 ;;
    *) echo "Unknown option: $1 (try --help)"; exit 2 ;;
  esac
  shift
done

bold=$'\033[1m'; dim=$'\033[2m'; green=$'\033[32m'; yellow=$'\033[33m'; red=$'\033[31m'; reset=$'\033[0m'
ok()   { echo "  ${green}✓${reset} $*"; }
warn() { echo "  ${yellow}!${reset} $*"; WARNINGS=$((WARNINGS + 1)); }
fail() { echo "  ${red}✗${reset} $*"; FAILURES=$((FAILURES + 1)); }
step() { echo; echo "${bold}$*${reset}"; }
WARNINGS=0
FAILURES=0

# ---- Tools -------------------------------------------------------------------
step "Tools"
if command -v node >/dev/null; then
  NODE_MAJOR=$(node -p 'process.versions.node.split(".")[0]')
  if [ "$NODE_MAJOR" -ge 18 ]; then ok "node $(node -v)"; else fail "node $(node -v) is too old (need 18+)"; fi
else
  fail "node not found (brew install node)"
fi

if ! command -v adb >/dev/null; then
  if [ -x "${ANDROID_HOME:-}/platform-tools/adb" ]; then
    export PATH="$ANDROID_HOME/platform-tools:$PATH"
  elif [ -x /opt/homebrew/share/android-commandlinetools/platform-tools/adb ]; then
    export PATH="/opt/homebrew/share/android-commandlinetools/platform-tools:$PATH"
  fi
fi
if command -v adb >/dev/null; then ok "adb $(adb version | sed -n 's/Android Debug Bridge version //p')"; else fail "adb not found (brew install --cask android-platform-tools)"; fi

if command -v scrcpy >/dev/null; then
  ok "$(scrcpy --version 2>/dev/null | head -1 | cut -d' ' -f1-2) (phone sound)"
elif [ "$CHECK_ONLY" -eq 0 ] && command -v brew >/dev/null; then
  echo "  … installing scrcpy for phone sound (brew install scrcpy)"
  if brew install scrcpy >/dev/null 2>&1; then ok "scrcpy installed"; else warn "scrcpy install failed: the deck runs, but without phone sound"; fi
else
  warn "scrcpy not found: the deck runs, but without phone sound (brew install scrcpy)"
fi

[ "$FAILURES" -gt 0 ] && { echo; echo "${red}Fix the tools above first.${reset}"; exit 1; }

# ---- Phones ------------------------------------------------------------------
step "Phones"
adb start-server >/dev/null 2>&1

if [ "$RECONNECT" -eq 1 ]; then
  # Re-attach phones that were paired for wireless debugging but dropped off.
  adb mdns services 2>/dev/null | awk '$2 ~ /_adb-tls-connect/ {print $1, $3}' | while read -r name addr; do
    if ! adb devices | grep -q "^$name"; then
      echo "  … reconnecting $name ($addr)"
      adb connect "$addr" >/dev/null 2>&1
    fi
  done
  sleep 1
fi

while read -r s; do
  warn "$s is unauthorized: unlock it and tap “Allow USB debugging” on the phone"
done < <(adb devices | awk 'NR>1 && $2=="unauthorized" {print $1}')
while read -r s; do
  warn "$s is offline: replug the cable or toggle wireless debugging"
done < <(adb devices | awk 'NR>1 && $2=="offline" {print $1}')

SERIALS=$(adb devices | awk 'NR>1 && $2=="device" {print $1}')
if [ -z "$SERIALS" ]; then
  warn "no phones connected yet (the deck picks them up live once they are)"
fi

SEEN_HW=" "
PHONES=0
for s in $SERIALS; do
  dsh() { adb -s "$s" shell "$@" 2>/dev/null | tr -d '\r'; }
  if [[ "$s" == emulator-* ]]; then
    conn="emulator"; name=$(adb -s "$s" emu avd name 2>/dev/null | head -1 | tr -d '\r'); hw="$s"
  else
    name=$(dsh getprop ro.product.model); hw=$(dsh getprop ro.serialno)
    if [[ "$s" == *._adb-tls-connect._tcp || "$s" =~ ^[0-9.]+:[0-9]+$ ]]; then conn="Wi-Fi"; else conn="USB"; fi
  fi
  android=$(dsh getprop ro.build.version.release)
  battery=$(dsh dumpsys battery | awk -F': ' '/  level:/ {print $2; exit}')
  app=$(dsh dumpsys package "$APP_ID" | awk -F= '/versionName=/ {print $2; exit}')

  dup=""
  case "$SEEN_HW" in *" $hw "*) dup=" ${dim}(same phone as above, other connection)${reset}" ;; esac
  SEEN_HW="$SEEN_HW$hw "
  [ -z "$dup" ] && PHONES=$((PHONES + 1))

  echo "  ${bold}${name:-$s}${reset} · $conn · Android ${android:-?} · battery ${battery:-?}%$dup"
  echo "    ${dim}$s${reset}"
  [ -n "$dup" ] && continue

  if [ -n "$app" ]; then ok "HackYourMates $app installed"; else warn "HackYourMates is not installed (see AGENTS.md: adb install -r …/app-debug.apk)"; fi
  [ "$conn" = "Wi-Fi" ] && warn "connected over Wi-Fi: on shaky venue Wi-Fi plug in a USB cable (the deck switches over by itself)"
  if [ -n "$battery" ] && [ "$battery" -lt 30 ]; then warn "battery at ${battery}%: charge before the talk"; fi
  if [ "$conn" != "emulator" ]; then
    if dsh "ping -c1 -W3 ${BACKEND#https://} >/dev/null 2>&1 && echo yes" | grep -q yes; then
      ok "phone reaches ${BACKEND#https://}"
    else
      warn "phone cannot reach ${BACKEND#https://}: the app needs internet (try mobile data or a hotspot)"
    fi
  fi

  if [ "$KEEP_AWAKE" -eq 1 ] && [ "$conn" != "emulator" ]; then
    mkdir -p "$STATE_DIR"
    [ -f "$STATE_DIR/$hw.timeout" ] || dsh settings get system screen_off_timeout > "$STATE_DIR/$hw.timeout"
    dsh settings put system screen_off_timeout 1800000 >/dev/null
    dsh svc power stayon true >/dev/null
    ok "screen stays on for 30 min and while charging (undo: --restore)"
  fi
  if [ "$RESTORE" -eq 1 ] && [ "$conn" != "emulator" ]; then
    if [ -f "$STATE_DIR/$hw.timeout" ]; then
      dsh settings put system screen_off_timeout "$(cat "$STATE_DIR/$hw.timeout")" >/dev/null
      rm -f "$STATE_DIR/$hw.timeout"
    fi
    dsh svc power stayon false >/dev/null
    ok "screen timeout restored"
  fi
done
[ "$PHONES" -gt 0 ] && echo "  ${dim}$PHONES phone(s) ready for Phone A / Phone B (press D in the deck to assign)${reset}"

# ---- Backend -----------------------------------------------------------------
step "Backend"
if out=$(curl -s -o /dev/null -m 6 -w '%{http_code} %{time_total}' "$BACKEND/api/health"); then
  code=${out% *}; secs=${out#* }
  ms=$(awk -v t="$secs" 'BEGIN {printf "%d", t * 1000}')
  if [ "$code" = "200" ]; then
    if [ "$ms" -gt 1500 ]; then warn "$BACKEND is up but slow from this laptop (${ms} ms): the network is struggling"; else ok "$BACKEND is up (${ms} ms)"; fi
  else
    warn "$BACKEND answered HTTP $code"
  fi
else
  warn "$BACKEND not reachable from this laptop (the deck itself works offline)"
fi

# ---- Summary & start ---------------------------------------------------------
step "Summary"
if [ "$WARNINGS" -eq 0 ]; then ok "all good"; else echo "  ${yellow}$WARNINGS warning(s)${reset} above; the deck still works"; fi

[ "$CHECK_ONLY" -eq 1 ] && exit 0
[ "$RESTORE" -eq 1 ] && exit 0

URL="http://localhost:$PORT"
open_deck() {
  [ "$OPEN" -eq 1 ] || return 0
  if [ -d "/Applications/Google Chrome.app" ]; then open -a "Google Chrome" "$URL"; else open "$URL"; fi
}

step "Deck"
if curl -s -m 2 "$URL/api/devices" >/dev/null 2>&1; then
  ok "already running at $URL"
  open_deck
  exit 0
fi
echo "  starting at $URL ${dim}(Ctrl+C to stop; F = fullscreen, D = phones, M = mute)${reset}"
( for _ in $(seq 1 40); do curl -s -m 1 "$URL/api/devices" >/dev/null 2>&1 && break; sleep 0.25; done; open_deck ) &
PORT="$PORT" exec node presentation/server.mjs
