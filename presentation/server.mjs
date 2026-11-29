#!/usr/bin/env node
// Local presentation server: serves the slide deck and mirrors connected Android
// devices (emulators or USB phones) into it via adb. Zero npm dependencies.
//
//   node presentation/server.mjs            -> http://localhost:4173
//   PORT=5000 ADB=/path/to/adb node presentation/server.mjs
//
// Endpoints
//   GET /api/devices          connected devices with name + screen size
//   GET /api/h264/:serial     raw H.264 (Annex B) stream from `screenrecord`
//   GET /api/frame/:serial    single PNG screenshot (fallback mirror mode)
//   GET /api/screen/:serial   visible texts + foreground package (uiautomator)
//   GET /api/audio            sound status per device (scrcpy, audio only)
//   POST /api/audio           {"serials": [...]} which devices play sound on this computer

import { spawn, execFile } from "node:child_process";
import { watch as fsWatch } from "node:fs";
import { createServer } from "node:http";
import { readFile } from "node:fs/promises";
import { extname, join, normalize } from "node:path";
import { fileURLToPath } from "node:url";

const ROOT = fileURLToPath(new URL(".", import.meta.url));
const PORT = Number(process.env.PORT || 4173);
const ADB = process.env.ADB || "adb";
const STREAM_WIDTH = Number(process.env.STREAM_WIDTH || 720);
// Phones on wireless debugging share the (possibly shaky) venue Wi-Fi, so they get a
// lighter video stream and a bigger audio buffer than USB phones and emulators.
const WIFI_STREAM_WIDTH = Number(process.env.WIFI_STREAM_WIDTH || 540);
const WIFI_STREAM_BITRATE = process.env.WIFI_STREAM_BITRATE || "2000000";
const WIFI_AUDIO_BUFFER_MS = Number(process.env.WIFI_AUDIO_BUFFER_MS || 200);
const isWifi = (serial) => /\._adb-tls-connect\._tcp$|^\d{1,3}(\.\d{1,3}){3}:\d+$/.test(serial);
const SCRCPY = process.env.SCRCPY || "scrcpy";
const AUDIO_BUFFER_MS = Number(process.env.AUDIO_BUFFER_MS || 60);

const MIME = {
  ".html": "text/html; charset=utf-8",
  ".js": "text/javascript; charset=utf-8",
  ".mjs": "text/javascript; charset=utf-8",
  ".css": "text/css; charset=utf-8",
  ".svg": "image/svg+xml",
  ".png": "image/png",
  ".json": "application/json",
};

function adb(args, { timeout = 8000, encoding = "utf8" } = {}) {
  return new Promise((resolve, reject) => {
    execFile(ADB, args, { timeout, encoding, maxBuffer: 32 * 1024 * 1024 }, (err, stdout, stderr) => {
      if (err) reject(Object.assign(err, { stderr }));
      else resolve(stdout);
    });
  });
}

const SERIAL_RE = /^[\w.:-]+$/;
const deviceInfoCache = new Map();

async function deviceInfo(serial) {
  if (deviceInfoCache.has(serial)) return deviceInfoCache.get(serial);
  const info = { serial, name: serial, width: 1080, height: 2400, connection: serial.startsWith("emulator-") ? "emulator" : isWifi(serial) ? "wifi" : "usb" };
  try {
    const size = await adb(["-s", serial, "shell", "wm", "size"]);
    // Prefer "Override size" if set, else physical size.
    const m = size.match(/Override size: (\d+)x(\d+)/) || size.match(/Physical size: (\d+)x(\d+)/);
    if (m) Object.assign(info, { width: Number(m[1]), height: Number(m[2]) });
  } catch {}
  try {
    if (serial.startsWith("emulator-")) {
      const avd = (await adb(["-s", serial, "emu", "avd", "name"])).split(/\r?\n/)[0].trim();
      if (avd) info.name = avd;
    } else {
      const model = (await adb(["-s", serial, "shell", "getprop", "ro.product.model"])).trim();
      if (model) info.name = model;
      // Hardware serial: the same phone on USB and Wi-Fi shows up as two adb serials.
      const hw = (await adb(["-s", serial, "shell", "getprop", "ro.serialno"])).trim();
      if (hw) info.hw = hw;
    }
  } catch {}
  deviceInfoCache.set(serial, info);
  return info;
}

async function listDevices() {
  const out = await adb(["devices"]);
  const serials = out
    .split(/\r?\n/)
    .slice(1)
    .map((line) => line.trim().split(/\s+/))
    .filter(([serial, state]) => serial && state === "device")
    .map(([serial]) => serial)
    .sort();
  const infos = await Promise.all(serials.map(deviceInfo));
  // Merge transports of the same phone into one device that prefers USB over Wi-Fi.
  // `id` is stable across transports, so the deck keeps its Phone A/B assignment
  // when a cable is plugged in or pulled out mid-talk.
  const rank = { usb: 0, emulator: 0, wifi: 1 };
  const byId = new Map();
  for (const info of infos) {
    const id = info.hw || info.serial;
    const group = byId.get(id) || [];
    group.push(info);
    byId.set(id, group);
  }
  return [...byId.entries()]
    .map(([id, group]) => {
      group.sort((a, b) => rank[a.connection] - rank[b.connection]);
      return { ...group[0], id, aliases: group.map((g) => g.serial).concat(id) };
    })
    .sort((a, b) => a.serial.localeCompare(b.serial));
}

function evenSize(info) {
  const w = Math.min(info.connection === "wifi" ? WIFI_STREAM_WIDTH : STREAM_WIDTH, info.width);
  const h = Math.round((info.height * w) / info.width / 8) * 8;
  return `${Math.round(w / 8) * 8}x${h}`;
}

// ---- H.264 live stream -------------------------------------------------------
async function streamH264(serial, req, res) {
  const info = await deviceInfo(serial);
  const args = [
    "-s", serial, "exec-out", "screenrecord",
    "--output-format=h264",
    "--bit-rate", info.connection === "wifi" ? WIFI_STREAM_BITRATE : process.env.STREAM_BITRATE || "6000000",
    "--size", evenSize(info),
    "-",
  ];
  const child = spawn(ADB, args, { stdio: ["ignore", "pipe", "pipe"] });
  res.writeHead(200, {
    "Content-Type": "application/octet-stream",
    "Cache-Control": "no-store",
    "X-Device-Size": `${info.width}x${info.height}`,
  });
  child.stdout.pipe(res);
  child.stderr.on("data", (d) => process.stderr.write(`[${serial}] ${d}`));
  const stop = () => child.kill("SIGTERM");
  req.on("close", stop);
  child.on("exit", () => res.end());
}

// ---- Screenshot fallback -----------------------------------------------------
async function frame(serial, res) {
  const png = await adb(["-s", serial, "exec-out", "screencap", "-p"], { encoding: "buffer" });
  res.writeHead(200, { "Content-Type": "image/png", "Cache-Control": "no-store" });
  res.end(png);
}

// ---- What is on screen? ------------------------------------------------------
// `uiautomator dump` waits for the UI to go idle, which can take up to ~10 s while
// something animates (blinking cursor, waves). So dumps run in a background loop
// per device and requests get the latest result instantly. A fast second loop
// reads the foreground app, so switching to e.g. the mail app shows up at once.
const watchers = new Map(); // serial -> watcher state

function decodeXml(s) {
  return s
    .replace(/&quot;/g, '"')
    .replace(/&apos;/g, "'")
    .replace(/&lt;/g, "<")
    .replace(/&gt;/g, ">")
    .replace(/&#(\d+);/g, (_, n) => String.fromCodePoint(Number(n)))
    .replace(/&amp;/g, "&");
}

async function dumpScreen(serial) {
  const xml = await adb(["-s", serial, "exec-out", "uiautomator", "dump", "/dev/tty"], { timeout: 180000 });
  const texts = [];
  const packages = new Map();
  for (const node of xml.matchAll(/<node\b([^>]*)>/g)) {
    const attrs = node[1];
    const pkg = attrs.match(/\bpackage="([^"]*)"/)?.[1];
    if (pkg) packages.set(pkg, (packages.get(pkg) || 0) + 1);
    for (const key of ["text", "content-desc"]) {
      const v = attrs.match(new RegExp(`\\b${key}="([^"]*)"`))?.[1];
      if (v && v.trim()) texts.push(decodeXml(v.trim()));
    }
  }
  const pkg = [...packages.entries()]
    .filter(([p]) => p !== "com.android.systemui" && !/inputmethod/.test(p))
    .sort((a, b) => b[1] - a[1])[0]?.[0] || "";
  return { package: pkg, texts, at: Date.now() };
}

// Foreground app + whether the screen is on, in one adb round trip.
async function topState(serial) {
  const out = await adb(
    ["-s", serial, "shell", "dumpsys activity activities | grep -m1 topResumedActivity; dumpsys power | grep -m1 mWakefulness="],
    { timeout: 4000 },
  );
  const wake = out.match(/mWakefulness=(\w+)/)?.[1];
  return { top: out.match(/ u\d+ ([\w.]+)\//)?.[1] || "", awake: wake ? wake === "Awake" : null };
}

// Debug builds of the app write their visible texts to logcat (tag HYM_SCREEN, see
// ScreenTextReporter.kt) within ~250 ms of a change, plus a heartbeat every 2 s.
// While those arrive, uiautomator is skipped entirely. Older builds fall back to it.
const APP_PACKAGE = "com.hackyourmates.app";
const APP_TEXTS_FRESH_MS = 5000;
const appTextsFresh = (w) => w.appTexts && Date.now() - w.appTexts.at < APP_TEXTS_FRESH_MS;

async function logcatLoop(serial, w) {
  while (Date.now() < w.wantedUntil) {
    await new Promise((resolve) => {
      const child = spawn(ADB, ["-s", serial, "logcat", "-v", "raw", "-T", "1", "-s", "HYM_SCREEN:I"], { stdio: ["ignore", "pipe", "ignore"] });
      let partial = "";
      let buf = null;
      child.stdout.setEncoding("utf8");
      child.stdout.on("data", (chunk) => {
        const lines = (partial + chunk).split(/\r?\n/);
        partial = lines.pop();
        for (const line of lines) {
          if (line === "B") buf = [];
          else if (line.startsWith("T ") && buf) buf.push(line.slice(2));
          else if (line === "E" && buf) { w.appTexts = { texts: buf, at: Date.now() }; buf = null; }
        }
      });
      const stopTimer = setInterval(() => { if (Date.now() >= w.wantedUntil) child.kill("SIGTERM"); }, 1000);
      child.on("exit", () => { clearInterval(stopTimer); resolve(); });
      child.on("error", () => { clearInterval(stopTimer); resolve(); });
    });
    await sleep(1000);
  }
}

function watch(serial) {
  let w = watchers.get(serial);
  if (!w) {
    w = { wantedUntil: 0, dump: null, appTexts: null, top: "", awake: null, running: false };
    watchers.set(serial, w);
  }
  w.wantedUntil = Date.now() + 15000;
  if (!w.running) {
    w.running = true;
    const dumpLoop = async () => {
      while (Date.now() < w.wantedUntil) {
        // Not needed while the app reports its own texts, or while another app is
        // in front (those screens are detected by package name alone).
        if (appTextsFresh(w) || (w.top && w.top !== APP_PACKAGE)) { await sleep(300); continue; }
        try { w.dump = await dumpScreen(serial); } catch { await sleep(1000); }
        await sleep(300);
      }
    };
    const topLoop = async () => {
      while (Date.now() < w.wantedUntil) {
        try { Object.assign(w, await topState(serial)); } catch {}
        await sleep(300);
      }
    };
    Promise.all([dumpLoop(), topLoop(), logcatLoop(serial, w)]).finally(() => { w.running = false; });
  }
  return w;
}

function screen(serial) {
  const w = watch(serial);
  const dump = w.dump;
  const pkg = w.top || dump?.package || "";
  if (appTextsFresh(w) && (!w.top || w.top === APP_PACKAGE)) {
    return { serial, package: APP_PACKAGE, awake: w.awake, texts: w.appTexts.texts, age: Date.now() - w.appTexts.at, source: "app" };
  }
  // If the foreground app changed since the last dump, its texts are stale.
  const fresh = dump && (!w.top || !dump.package || dump.package === w.top);
  return { serial, package: pkg, awake: w.awake, texts: fresh ? dump.texts : [], age: dump ? Date.now() - dump.at : null, source: "uiautomator" };
}

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

// ---- Sound via scrcpy (audio only) ---------------------------------------------
// `screenrecord` has no audio, so sound comes from scrcpy, which plays the phone's
// whole audio output on this computer (and mutes the phone's own speaker while it
// runs). The deck tells the server which devices should play; if the deck stops
// syncing (tab closed), sound stops after AUDIO_IDLE_MS.
const AUDIO_IDLE_MS = 20000;
const audio = new Map(); // serial -> { child, state, error, stopping }
let audioWanted = new Set();
let audioSyncAt = 0;
let scrcpyVersion; // undefined = unknown, null = not installed

async function scrcpyAvailable() {
  if (scrcpyVersion !== undefined) return scrcpyVersion;
  scrcpyVersion = await new Promise((resolve) => {
    execFile(SCRCPY, ["--version"], { timeout: 5000 }, (err, out) => resolve(err ? null : out.split(/\r?\n/)[0].trim()));
  });
  return scrcpyVersion;
}

function startAudio(serial) {
  const entry = { child: null, state: "starting", error: null, stopping: false };
  audio.set(serial, entry);
  const child = spawn(
    SCRCPY,
    ["-s", serial, "--no-video", "--no-control", "--no-window", "--require-audio", `--audio-buffer=${isWifi(serial) ? WIFI_AUDIO_BUFFER_MS : AUDIO_BUFFER_MS}`],
    { stdio: ["ignore", "pipe", "pipe"], env: { ...process.env, ADB } },
  );
  entry.child = child;
  const onOutput = (d) => {
    for (const line of String(d).split(/\r?\n/)) {
      if (!line.trim()) continue;
      if (/INFO: Device:/.test(line)) entry.state = "playing";
      if (/ERROR|WARN/.test(line)) entry.error = line.replace(/^.*?(ERROR|WARN):\s*/, "");
      if (/ERROR/.test(line)) process.stderr.write(`[audio ${serial}] ${line}\n`);
    }
  };
  child.stdout.on("data", onOutput);
  child.stderr.on("data", onOutput);
  child.on("error", (e) => { entry.error = e.message; });
  child.on("exit", () => {
    if (audio.get(serial) !== entry) return;
    if (entry.stopping || !audioWanted.has(serial)) { audio.delete(serial); return; }
    // Unexpected exit (phone locked, adb hiccup): retry while still wanted.
    entry.state = "error";
    setTimeout(() => {
      if (audio.get(serial) === entry && audioWanted.has(serial)) startAudio(serial);
    }, 3000);
  });
}

function stopAudio(serial) {
  const entry = audio.get(serial);
  if (!entry) return;
  entry.stopping = true;
  entry.child?.kill("SIGTERM");
  audio.delete(serial);
}

async function syncAudio(serials) {
  audioWanted = new Set(serials);
  audioSyncAt = Date.now();
  if (audioWanted.size && !(await scrcpyAvailable())) return;
  for (const serial of audioWanted) if (!audio.has(serial)) startAudio(serial);
  for (const serial of [...audio.keys()]) if (!audioWanted.has(serial)) stopAudio(serial);
}

async function audioStatus() {
  const devices = {};
  for (const [serial, e] of audio) devices[serial] = { state: e.state, error: e.state === "playing" ? null : e.error };
  return { available: !!(await scrcpyAvailable()), version: scrcpyVersion, devices };
}

setInterval(() => {
  if (audio.size && Date.now() - audioSyncAt > AUDIO_IDLE_MS) syncAudio([]);
}, 5000).unref();

for (const sig of ["SIGINT", "SIGTERM"]) {
  process.on(sig, () => {
    for (const serial of [...audio.keys()]) stopAudio(serial);
    process.exit(0);
  });
}

function readJson(req) {
  return new Promise((resolve, reject) => {
    let body = "";
    req.on("data", (c) => { body += c; if (body.length > 1e5) req.destroy(); });
    req.on("end", () => { try { resolve(body ? JSON.parse(body) : {}); } catch (e) { reject(e); } });
    req.on("error", reject);
  });
}

// ---- Live reload (SSE) -------------------------------------------------------
const reloadClients = new Set();
let reloadTimer = null;
try {
  fsWatch(ROOT, (_event, filename) => {
    if (!filename || !/\.(html|css|js)$/i.test(filename)) return;
    clearTimeout(reloadTimer);
    reloadTimer = setTimeout(() => {
      for (const client of reloadClients) client.write("data: reload\n\n");
    }, 80);
  });
} catch {}

// ---- HTTP --------------------------------------------------------------------
function json(res, status, body) {
  res.writeHead(status, { "Content-Type": "application/json", "Cache-Control": "no-store" });
  res.end(JSON.stringify(body));
}

const server = createServer(async (req, res) => {
  const url = new URL(req.url, "http://localhost");
  const parts = url.pathname.split("/").filter(Boolean);
  try {
    if (parts[0] === "api") {
      if (parts[1] === "reload") {
        res.writeHead(200, {
          "Content-Type": "text/event-stream",
          "Cache-Control": "no-store",
          Connection: "keep-alive",
        });
        res.write(": connected\n\n");
        reloadClients.add(res);
        req.on("close", () => reloadClients.delete(res));
        return;
      }
      if (parts[1] === "devices") return json(res, 200, await listDevices());
      if (parts[1] === "audio") {
        if (req.method === "POST") {
          const { serials = [] } = await readJson(req);
          if (!Array.isArray(serials) || !serials.every((s) => typeof s === "string" && SERIAL_RE.test(s))) {
            return json(res, 400, { error: "bad serials" });
          }
          await syncAudio(serials);
        }
        return json(res, 200, await audioStatus());
      }
      const serial = decodeURIComponent(parts[2] || "");
      if (!SERIAL_RE.test(serial)) return json(res, 400, { error: "bad serial" });
      if (parts[1] === "h264") return await streamH264(serial, req, res);
      if (parts[1] === "frame") return await frame(serial, res);
      if (parts[1] === "screen") return json(res, 200, screen(serial));
      return json(res, 404, { error: "not found" });
    }
    const rel = normalize(url.pathname === "/" ? "/index.html" : url.pathname).replace(/^(\.\.[/\\])+/, "");
    const file = join(ROOT, rel);
    if (!file.startsWith(ROOT)) return json(res, 403, { error: "forbidden" });
    const body = await readFile(file);
    res.writeHead(200, { "Content-Type": MIME[extname(file)] || "application/octet-stream", "Cache-Control": "no-store" });
    res.end(body);
  } catch (e) {
    if (e.code === "ENOENT") return json(res, 404, { error: "not found" });
    console.error(e);
    if (!res.headersSent) json(res, 500, { error: String(e.message || e) });
    else res.end();
  }
});

server.listen(PORT, "127.0.0.1", async () => {
  console.log(`HackYourMates deck → http://localhost:${PORT}`);
  try {
    const devices = await listDevices();
    console.log(devices.length ? devices.map((d) => `  📱 ${d.serial}  ${d.name}  ${d.width}x${d.height}  [${d.connection}]`).join("\n") : "  (no adb devices yet — they are picked up live)");
  } catch (e) {
    console.log(`  adb not reachable (${e.message}). Set ADB=/path/to/adb.`);
  }
  const v = await scrcpyAvailable();
  console.log(v ? `  🔊 sound available (${v})` : "  🔇 scrcpy not found: phone sound is off (brew install scrcpy)");
});
