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

import { spawn, execFile } from "node:child_process";
import { createServer } from "node:http";
import { readFile } from "node:fs/promises";
import { extname, join, normalize } from "node:path";
import { fileURLToPath } from "node:url";

const ROOT = fileURLToPath(new URL(".", import.meta.url));
const PORT = Number(process.env.PORT || 4173);
const ADB = process.env.ADB || "adb";
const STREAM_WIDTH = Number(process.env.STREAM_WIDTH || 720);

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
  const info = { serial, name: serial, width: 1080, height: 2400 };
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
  return Promise.all(serials.map(deviceInfo));
}

function evenSize(info) {
  const w = Math.min(STREAM_WIDTH, info.width);
  const h = Math.round((info.height * w) / info.width / 8) * 8;
  return `${Math.round(w / 8) * 8}x${h}`;
}

// ---- H.264 live stream -------------------------------------------------------
async function streamH264(serial, req, res) {
  const info = await deviceInfo(serial);
  const args = [
    "-s", serial, "exec-out", "screenrecord",
    "--output-format=h264",
    "--bit-rate", process.env.STREAM_BITRATE || "6000000",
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

async function topPackage(serial) {
  const out = await adb(["-s", serial, "shell", "dumpsys activity activities | grep -m1 topResumedActivity"], { timeout: 4000 });
  return out.match(/ u\d+ ([\w.]+)\//)?.[1] || "";
}

function watch(serial) {
  let w = watchers.get(serial);
  if (!w) {
    w = { wantedUntil: 0, dump: null, top: "", running: false };
    watchers.set(serial, w);
  }
  w.wantedUntil = Date.now() + 15000;
  if (!w.running) {
    w.running = true;
    const dumpLoop = async () => {
      while (Date.now() < w.wantedUntil) {
        try { w.dump = await dumpScreen(serial); } catch { await sleep(1000); }
        await sleep(300);
      }
    };
    const topLoop = async () => {
      while (Date.now() < w.wantedUntil) {
        try { w.top = await topPackage(serial); } catch {}
        await sleep(700);
      }
    };
    Promise.all([dumpLoop(), topLoop()]).finally(() => { w.running = false; });
  }
  return w;
}

function screen(serial) {
  const w = watch(serial);
  const dump = w.dump;
  const pkg = w.top || dump?.package || "";
  // If the foreground app changed since the last dump, its texts are stale.
  const fresh = dump && (!w.top || !dump.package || dump.package === w.top);
  return { serial, package: pkg, texts: fresh ? dump.texts : [], age: dump ? Date.now() - dump.at : null };
}

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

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
      if (parts[1] === "devices") return json(res, 200, await listDevices());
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
    console.log(devices.length ? devices.map((d) => `  📱 ${d.serial}  ${d.name}  ${d.width}x${d.height}`).join("\n") : "  (no adb devices yet — they are picked up live)");
  } catch (e) {
    console.log(`  adb not reachable (${e.message}). Set ADB=/path/to/adb.`);
  }
});
