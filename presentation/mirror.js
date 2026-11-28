// Live phone mirror: decodes the raw H.264 stream from `adb screenrecord` with
// WebCodecs and paints it on a canvas. Falls back to polling PNG screenshots when
// WebCodecs is unavailable or the stream keeps failing.

export class PhoneMirror {
  constructor(serial, { onState } = {}) {
    this.serial = serial;
    this.onState = onState || (() => {});
    this.canvas = document.createElement("canvas");
    this.canvas.className = "mirror-canvas";
    this.ctx = this.canvas.getContext("2d");
    this.state = "connecting";
    this.failures = 0;
    this.stopped = false;
    this.mode = "VideoDecoder" in window ? "h264" : "png";
    this.run();
  }

  setState(state) {
    if (this.state === state) return;
    this.state = state;
    this.onState(state, this);
  }

  stop() {
    this.stopped = true;
    this.abort?.abort();
    try { this.decoder?.close(); } catch {}
  }

  async run() {
    while (!this.stopped) {
      try {
        if (this.mode === "h264") await this.runH264();
        else await this.runPng();
      } catch (e) {
        if (this.stopped) return;
        console.warn(`[mirror ${this.serial}]`, e);
        this.failures++;
        if (this.mode === "h264" && this.failures >= 4) this.mode = "png";
        this.setState("reconnecting");
      }
      // screenrecord stops after ~3 min; reconnect quickly.
      await sleep(this.state === "live" ? 150 : 900);
    }
  }

  // ---- H.264 ------------------------------------------------------------------
  async runH264() {
    this.abort = new AbortController();
    const res = await fetch(`/api/h264/${encodeURIComponent(this.serial)}`, { signal: this.abort.signal });
    if (!res.ok || !res.body) throw new Error(`stream ${res.status}`);
    const reader = res.body.getReader();

    let buf = new Uint8Array(0);
    let pending = []; // NAL units of the access unit being assembled
    let sawKey = false;
    let configured = false;
    let ts = 0;

    this.decoder = new VideoDecoder({
      output: (frame) => {
        if (this.canvas.width !== frame.displayWidth || this.canvas.height !== frame.displayHeight) {
          this.canvas.width = frame.displayWidth;
          this.canvas.height = frame.displayHeight;
        }
        this.ctx.drawImage(frame, 0, 0);
        frame.close();
        this.failures = 0;
        this.canvas.classList.add("has-frame");
        this.setState("live");
      },
      error: (e) => console.warn(`[decoder ${this.serial}]`, e),
    });

    const flushAU = () => {
      if (!pending.length) return;
      const nals = pending;
      pending = [];
      const types = nals.map((n) => n[0] & 0x1f);
      const isKey = types.includes(5);
      if (!types.some((t) => t === 1 || t === 5)) return;
      if (!configured || (!sawKey && !isKey)) return;
      if (isKey) sawKey = true;
      if (this.decoder.state !== "configured") throw new Error("decoder closed");
      // Drop frames instead of building latency when the decoder falls behind.
      if (!isKey && this.decoder.decodeQueueSize > 3) return;
      const size = nals.reduce((s, n) => s + 4 + n.length, 0);
      const data = new Uint8Array(size);
      let o = 0;
      for (const n of nals) { data.set([0, 0, 0, 1], o); data.set(n, o + 4); o += 4 + n.length; }
      ts += 16666;
      this.decoder.decode(new EncodedVideoChunk({ type: isKey ? "key" : "delta", timestamp: ts, data }));
    };

    const handleNal = (nal) => {
      if (!nal.length) return;
      const type = nal[0] & 0x1f;
      if (type === 7 && !configured) {
        const codec = "avc1." + [nal[1], nal[2], nal[3]].map((b) => b.toString(16).padStart(2, "0")).join("");
        this.decoder.configure({ codec, optimizeForLatency: true });
        configured = true;
      }
      const isVcl = type === 1 || type === 5;
      // A slice with first_mb_in_slice == 0 (first bit after header is 1) starts a new picture.
      const firstSlice = isVcl && (nal[1] & 0x80) !== 0;
      const startsAU = type === 9 || type === 7 || type === 8 || type === 6 || firstSlice;
      if (startsAU && pending.some((n) => { const t = n[0] & 0x1f; return t === 1 || t === 5; })) flushAU();
      pending.push(nal);
    };

    // Split the byte stream on start codes. A NAL is only known to be complete when
    // the next start code arrives; screenrecord sends nothing while the screen is
    // static, so a short idle timer also flushes the trailing NAL (= frame done).
    const parse = (final) => {
      const marks = [];
      for (let i = 0; i + 3 <= buf.length; i++) {
        if (buf[i] === 0 && buf[i + 1] === 0) {
          if (buf[i + 2] === 1) { marks.push([i, 3]); i += 2; }
          else if (buf[i + 2] === 0 && buf[i + 3] === 1) { marks.push([i, 4]); i += 3; }
        }
      }
      if (!marks.length) return;
      for (let k = 0; k < marks.length - 1; k++) handleNal(buf.subarray(marks[k][0] + marks[k][1], marks[k + 1][0]));
      const [lastPos, lastLen] = marks[marks.length - 1];
      if (final) {
        handleNal(buf.subarray(lastPos + lastLen));
        flushAU();
        buf = new Uint8Array(0);
      } else {
        buf = buf.slice(lastPos);
      }
    };

    let idle = null;
    try {
      for (;;) {
        const { value, done } = await reader.read();
        if (done || this.stopped) break;
        clearTimeout(idle);
        const merged = new Uint8Array(buf.length + value.length);
        merged.set(buf); merged.set(value, buf.length);
        buf = merged;
        parse(false);
        idle = setTimeout(() => { try { parse(true); } catch (e) { console.warn(e); } }, 40);
      }
    } finally {
      clearTimeout(idle);
      reader.cancel().catch(() => {});
      try { this.decoder.close(); } catch {}
    }
  }

  // ---- PNG fallback -----------------------------------------------------------
  async runPng() {
    for (let n = 0; n < 200 && !this.stopped && this.mode === "png"; n++) {
      const res = await fetch(`/api/frame/${encodeURIComponent(this.serial)}?t=${Date.now()}`);
      if (!res.ok) throw new Error(`frame ${res.status}`);
      const bmp = await createImageBitmap(await res.blob());
      const w = Math.min(720, bmp.width);
      const h = Math.round((bmp.height * w) / bmp.width);
      if (this.canvas.width !== w) { this.canvas.width = w; this.canvas.height = h; }
      this.ctx.drawImage(bmp, 0, 0, w, h);
      bmp.close();
      this.canvas.classList.add("has-frame");
        this.setState("live");
      await sleep(250);
    }
  }
}

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
