import { afterEach, describe, expect, it, vi } from "vitest";
import type { Env } from "../src/types";
import {
  createLipSyncJob,
  getLipSyncJobStatus,
  getLipSyncProvider,
  lipSyncNeedsPublicMedia,
  lipSyncProviderConfigured,
} from "../src/video";

function makeEnv(overrides: Partial<Env>): Env {
  // Only the fields video.ts reads matter here; cast the rest.
  return {
    SYNC_API_KEY: undefined,
    LIPSYNC_PROVIDER: undefined,
    REPLICATE_API_TOKEN: undefined,
    REPLICATE_LIPSYNC_VERSION: undefined,
    REPLICATE_VIDEO_FIELD: undefined,
    REPLICATE_AUDIO_FIELD: undefined,
    ANAM_API_KEY: undefined,
    ANAM_AVATAR_ID: undefined,
    ANAM_VOICE_ID: undefined,
    ...overrides,
  } as Env;
}

interface Captured {
  url: string;
  method: string;
  headers: Record<string, string>;
  body: unknown;
}

function stubFetch(handler: (c: Captured) => { status: number; json: unknown }) {
  const calls: Captured[] = [];
  vi.stubGlobal(
    "fetch",
    vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = typeof input === "string" ? input : input.toString();
      const headers: Record<string, string> = {};
      if (init?.headers) {
        new Headers(init.headers).forEach((v, k) => (headers[k.toLowerCase()] = v));
      }
      let body: unknown = init?.body ?? null;
      if (typeof init?.body === "string") {
        try {
          body = JSON.parse(init.body);
        } catch {
          body = init.body;
        }
      }
      const captured: Captured = { url, method: init?.method ?? "GET", headers, body };
      calls.push(captured);
      const { status, json } = handler(captured);
      return new Response(JSON.stringify(json), {
        status,
        headers: { "Content-Type": "application/json" },
      });
    }),
  );
  return calls;
}

afterEach(() => {
  vi.unstubAllGlobals();
});

describe("lip-sync provider selection", () => {
  it("is off by default and detects sync / replicate / anam", () => {
    expect(getLipSyncProvider(makeEnv({}))).toBe("none");
    expect(getLipSyncProvider(makeEnv({ LIPSYNC_PROVIDER: "sync" }))).toBe("sync");
    expect(getLipSyncProvider(makeEnv({ LIPSYNC_PROVIDER: "replicate" }))).toBe("replicate");
    expect(getLipSyncProvider(makeEnv({ LIPSYNC_PROVIDER: "ANAM" }))).toBe("anam");
  });

  it("reports configured only when the selected provider has its keys", () => {
    expect(lipSyncProviderConfigured(makeEnv({}))).toBe(false);
    expect(lipSyncProviderConfigured(makeEnv({ SYNC_API_KEY: "sk" }))).toBe(false);
    expect(
      lipSyncProviderConfigured(makeEnv({ LIPSYNC_PROVIDER: "sync", SYNC_API_KEY: "sk" })),
    ).toBe(true);

    // Replicate needs BOTH a token and a model version
    expect(
      lipSyncProviderConfigured(
        makeEnv({ LIPSYNC_PROVIDER: "replicate", REPLICATE_API_TOKEN: "r8_x" }),
      ),
    ).toBe(false);
    expect(
      lipSyncProviderConfigured(
        makeEnv({
          LIPSYNC_PROVIDER: "replicate",
          REPLICATE_API_TOKEN: "r8_x",
          REPLICATE_LIPSYNC_VERSION: "abc123",
        }),
      ),
    ).toBe(true);

    // Anam needs only a key: avatars and voices are per user
    expect(lipSyncProviderConfigured(makeEnv({ LIPSYNC_PROVIDER: "anam" }))).toBe(false);
    expect(
      lipSyncProviderConfigured(makeEnv({ LIPSYNC_PROVIDER: "anam", ANAM_API_KEY: "a" })),
    ).toBe(true);
    expect(
      lipSyncProviderConfigured(
        makeEnv({
          LIPSYNC_PROVIDER: "anam",
          ANAM_API_KEY: "a",
          ANAM_AVATAR_ID: "av",
          ANAM_VOICE_ID: "vo",
        }),
      ),
    ).toBe(true);
  });

  it("only anam renders without a publicly reachable backend", () => {
    expect(lipSyncNeedsPublicMedia(makeEnv({}))).toBe(true); // sync
    expect(lipSyncNeedsPublicMedia(makeEnv({ LIPSYNC_PROVIDER: "replicate" }))).toBe(true);
    expect(lipSyncNeedsPublicMedia(makeEnv({ LIPSYNC_PROVIDER: "anam" }))).toBe(false);
  });
});

describe("Replicate lip-sync provider", () => {
  const env = makeEnv({
    LIPSYNC_PROVIDER: "replicate",
    REPLICATE_API_TOKEN: "r8_test",
    REPLICATE_LIPSYNC_VERSION: "ver-123",
  });

  it("creates a prediction with default Wav2Lip field names and bearer auth", async () => {
    const calls = stubFetch(() => ({ status: 201, json: { id: "pred_1", status: "starting" } }));

    const res = await createLipSyncJob(env, {
      videoUrl: "https://host/v.mp4",
      audioUrl: "https://host/a.mp3",
    });
    expect(res.ok).toBe(true);
    if (res.ok) {
      expect(res.jobId).toBe("pred_1");
      expect(res.status).toBe("PROCESSING");
    }
    expect(calls[0]!.url).toContain("api.replicate.com/v1/predictions");
    expect(calls[0]!.headers["authorization"]).toBe("Bearer r8_test");
    const body = calls[0]!.body as { version: string; input: Record<string, string> };
    expect(body.version).toBe("ver-123");
    expect(body.input.face).toBe("https://host/v.mp4");
    expect(body.input.audio).toBe("https://host/a.mp3");
  });

  it("honors overridden input field names", async () => {
    const calls = stubFetch(() => ({ status: 201, json: { id: "p", status: "processing" } }));
    const customEnv = makeEnv({
      LIPSYNC_PROVIDER: "replicate",
      REPLICATE_API_TOKEN: "r8_test",
      REPLICATE_LIPSYNC_VERSION: "v",
      REPLICATE_VIDEO_FIELD: "face_video",
      REPLICATE_AUDIO_FIELD: "input_audio",
    });
    await createLipSyncJob(customEnv, {
      videoUrl: "https://host/v.mp4",
      audioUrl: "https://host/a.mp3",
    });
    const body = calls[0]!.body as { input: Record<string, string> };
    expect(body.input.face_video).toBe("https://host/v.mp4");
    expect(body.input.input_audio).toBe("https://host/a.mp3");
  });

  it("maps a succeeded prediction to COMPLETED with an output url", async () => {
    stubFetch(() => ({
      status: 200,
      json: { status: "succeeded", output: "https://replicate.delivery/out.mp4" },
    }));
    const res = await getLipSyncJobStatus(env, "pred_1");
    expect(res.ok).toBe(true);
    if (res.ok) {
      expect(res.status).toBe("COMPLETED");
      expect(res.outputUrl).toBe("https://replicate.delivery/out.mp4");
    }
  });

  it("extracts the last url when output is an array", async () => {
    stubFetch(() => ({
      status: 200,
      json: { status: "succeeded", output: ["https://a/first.mp4", "https://a/final.mp4"] },
    }));
    const res = await getLipSyncJobStatus(env, "pred_1");
    expect(res.ok && res.outputUrl).toBe("https://a/final.mp4");
  });

  it("maps failed/canceled to FAILED", async () => {
    stubFetch(() => ({ status: 200, json: { status: "failed", error: "boom" } }));
    const res = await getLipSyncJobStatus(env, "pred_1");
    expect(res.ok && res.status).toBe("FAILED");
  });

  it("errors clearly when replicate config is missing", async () => {
    const res = await createLipSyncJob(
      makeEnv({ LIPSYNC_PROVIDER: "replicate", REPLICATE_API_TOKEN: "r8_test" }),
      { videoUrl: "https://host/v.mp4", audioUrl: "https://host/a.mp3" },
    );
    expect(res.ok).toBe(false);
    if (!res.ok) expect(res.error).toContain("REPLICATE_LIPSYNC_VERSION");
  });
});

describe("Anam lip-sync provider", () => {
  const env = makeEnv({
    LIPSYNC_PROVIDER: "anam",
    ANAM_API_KEY: "anam_key",
    ANAM_AVATAR_ID: "av_123",
    ANAM_VOICE_ID: "vo_456",
  });

  it("creates an avatar-video from the script with bearer auth and an idempotency key", async () => {
    const calls = stubFetch(() => ({ status: 202, json: { id: "avv_1", status: "pending" } }));

    const res = await createLipSyncJob(env, {
      script: "Hey mate, it's Jonas.",
      idempotencyKey: "call-abc",
    });
    expect(res.ok).toBe(true);
    if (res.ok) {
      expect(res.jobId).toBe("avv_1");
      expect(res.status).toBe("PROCESSING");
    }
    expect(calls[0]!.url).toBe("https://api.anam.ai/v1/avatar-videos");
    expect(calls[0]!.headers["authorization"]).toBe("Bearer anam_key");
    expect(calls[0]!.headers["idempotency-key"]).toBe("call-abc");
    const body = calls[0]!.body as { script: string; avatarId: string; voiceId: string };
    expect(body.script).toBe("Hey mate, it's Jonas.");
    expect(body.avatarId).toBe("av_123");
    expect(body.voiceId).toBe("vo_456");
  });

  it("generates an idempotency key when none is supplied", async () => {
    const calls = stubFetch(() => ({ status: 202, json: { id: "avv_2", status: "pending" } }));
    await createLipSyncJob(env, { script: "hello" });
    expect(calls[0]!.headers["idempotency-key"]).toBeTruthy();
  });

  it("requires a script", async () => {
    const res = await createLipSyncJob(env, { videoUrl: "https://x", audioUrl: "https://y" });
    expect(res.ok).toBe(false);
    if (!res.ok) expect(res.error).toContain("script");
  });

  it("exposes content.url only once the video is available (COMPLETED)", async () => {
    stubFetch(() => ({
      status: 200,
      json: {
        status: "completed",
        content: { available: true, url: "https://anam-cdn/out.mp4" },
      },
    }));
    const res = await getLipSyncJobStatus(env, "avv_1");
    expect(res.ok).toBe(true);
    if (res.ok) {
      expect(res.status).toBe("COMPLETED");
      expect(res.outputUrl).toBe("https://anam-cdn/out.mp4");
    }
  });

  it("holds back the url while content is not yet available", async () => {
    stubFetch(() => ({
      status: 200,
      json: { status: "completed", content: { available: false, url: "https://anam-cdn/out.mp4" } },
    }));
    const res = await getLipSyncJobStatus(env, "avv_1");
    expect(res.ok && res.status).toBe("COMPLETED");
    expect(res.ok && res.outputUrl).toBeUndefined();
  });

  it("maps running to PROCESSING and failed/cancelled to FAILED", async () => {
    stubFetch(() => ({ status: 200, json: { status: "running" } }));
    const running = await getLipSyncJobStatus(env, "avv_1");
    expect(running.ok && running.status).toBe("PROCESSING");

    stubFetch(() => ({ status: 200, json: { status: "cancelled" } }));
    const cancelled = await getLipSyncJobStatus(env, "avv_1");
    expect(cancelled.ok && cancelled.status).toBe("FAILED");
  });

  it("errors clearly when avatar/voice ids are missing", async () => {
    const res = await createLipSyncJob(
      makeEnv({ LIPSYNC_PROVIDER: "anam", ANAM_API_KEY: "anam_key" }),
      { script: "hi" },
    );
    expect(res.ok).toBe(false);
    if (!res.ok) expect(res.error).toContain("ANAM_AVATAR_ID");
  });
});

describe("Sync.so lip-sync provider", () => {
  it("still posts to sync.so with x-api-key when selected", async () => {
    const calls = stubFetch(() => ({ status: 200, json: { id: "job_1", status: "PENDING" } }));
    const res = await createLipSyncJob(makeEnv({ LIPSYNC_PROVIDER: "sync", SYNC_API_KEY: "sk_test" }), {
      videoUrl: "https://host/v.mp4",
      audioUrl: "https://host/a.mp3",
    });
    expect(res.ok && res.jobId).toBe("job_1");
    expect(calls[0]!.url).toContain("api.sync.so");
    expect(calls[0]!.headers["x-api-key"]).toBe("sk_test");
  });

  it("requires video and audio urls", async () => {
    const res = await createLipSyncJob(makeEnv({ LIPSYNC_PROVIDER: "sync", SYNC_API_KEY: "sk_test" }), { script: "x" });
    expect(res.ok).toBe(false);
  });
});
