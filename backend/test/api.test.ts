import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import app, { resolveAllRenderingVideoCalls } from "../src/index";
import { refreshPreparedCalls } from "../src/prepared-calls";
import { sendCallPush } from "../src/push";
import * as pushModule from "../src/push";
import * as videoModule from "../src/video";
import { ensureAnamAvatar } from "../src/anam";
import { generateEmailCopy } from "../src/llm";
import type { Env } from "../src/types";
import { NodeSqliteD1Database } from "./d1-adapter";
import { InMemoryKVNamespace, MockSendEmail } from "./mocks";

const MIGRATION_SQL = readFileSync(resolve(process.cwd(), "migrations/0001_init.sql"), "utf8");

interface FetchCallRecord {
  url: string;
  method: string;
  headers: Record<string, string>;
  body: unknown;
}

function createTestEnv(overrides?: Partial<Env>) {
  const deliveryMigration = readFileSync(resolve(process.cwd(), "migrations/0002_delivery_addresses.sql"), "utf8");
  const pushMigration = readFileSync(resolve(process.cwd(), "migrations/0003_push_devices.sql"), "utf8");
  const videoMigration = readFileSync(resolve(process.cwd(), "migrations/0004_video_calls.sql"), "utf8");
  const anamMigration = readFileSync(resolve(process.cwd(), "migrations/0005_anam_per_user.sql"), "utf8");
  const preparedMigration = readFileSync(resolve(process.cwd(), "migrations/0007_prepared_calls.sql"), "utf8");
  const contextMigration = readFileSync(resolve(process.cwd(), "migrations/0008_membership_context.sql"), "utf8");
  const realtimeMigration = readFileSync(resolve(process.cwd(), "migrations/0009_calls_realtime.sql"), "utf8");
  const db = new NodeSqliteD1Database(
    `${MIGRATION_SQL}\n${deliveryMigration}\n${pushMigration}\n${videoMigration}\n${anamMigration}\n${preparedMigration}\n${contextMigration}\n${realtimeMigration}`,
  );
  const kvStore = new InMemoryKVNamespace();
  const mediaKv = kvStore as unknown as KVNamespace;
  const email = new MockSendEmail();

  const env: Env = {
    DB: db,
    MEDIA_KV: mediaKv,
    EMAIL: email,
    APP_BASE_URL: "http://10.0.2.2:8787",
    EMAIL_FROM_ADDRESS: "it-support@northbridge-univ-verify.com",
    EMAIL_FROM_NAME: "Northbridge University IT Services",
    LLM_API_URL:
      "https://llm.hackatum.check24.de/api/v1/proxy/anthropic/auto/v1/messages",
    LLM_MODEL: "claude-haiku-5-5",
    DEMO_MODE: "1",
    ELEVENLABS_API_KEY: "test-elevenlabs-key",
    LLM_API_KEY: "test-llm-key",
    ...overrides,
  };

  return { env, db, mediaKv, kvStore, email };
}

async function req(
  env: Env,
  path: string,
  init: RequestInit = {},
  token?: string,
): Promise<Response> {
  const headers = new Headers(init.headers);
  if (token) {
    headers.set("Authorization", `Bearer ${token}`);
  }
  return app.fetch(new Request(`http://localhost${path}`, { ...init, headers }), env);
}

describe("HackYourMates Cloudflare Worker Backend", () => {
  let fetchCalls: FetchCallRecord[] = [];
  let deletedVoices: string[] = [];

  beforeEach(() => {
    fetchCalls = [];
    deletedVoices = [];

    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = typeof input === "string" ? input : input.toString();
        const method = init?.method ?? "GET";
        const hdrs: Record<string, string> = {};
        if (init?.headers) {
          new Headers(init.headers).forEach((v, k) => {
            hdrs[k.toLowerCase()] = v;
          });
        }
        let parsedBody: unknown = init?.body ?? null;
        if (typeof init?.body === "string") {
          try {
            parsedBody = JSON.parse(init.body);
          } catch {
            parsedBody = init.body;
          }
        }
        fetchCalls.push({ url, method, headers: hdrs, body: parsedBody });

        // Check24 Anthropic LLM proxy
        if (url.includes("llm.hackatum.check24.de")) {
          const bodyObj = (parsedBody ?? {}) as {
            messages?: Array<{ content?: string }>;
          };
          const prompt = bodyObj.messages?.[0]?.content ?? "";
          if (prompt.includes("structured security-training context")) {
            return new Response(
              JSON.stringify({
                content: [
                  {
                    type: "text",
                    text: '```json\n{"threat_context":"university data leak","trusted_senders":["university","student office","friends"],"recommended_scenario":"university-account-reverification","recommended_channels":["email","voice_call"],"summary":"Sam\'s university leaked student data; Sam wants to prepare friends for university-themed phishing."}\n```',
                  },
                ],
              }),
              { status: 200, headers: { "Content-Type": "application/json" } },
            );
          }
          return new Response(
            JSON.stringify({
              content: [
                {
                  type: "text",
                  text: "Hey Paul, it's Sam. Did you get that email from the uni about re-verifying our accounts? Can you check yours?",
                },
              ],
            }),
            { status: 200, headers: { "Content-Type": "application/json" } },
          );
        }

        // ElevenLabs STT
        if (url.includes("api.elevenlabs.io/v1/speech-to-text")) {
          return new Response(
            JSON.stringify({
              text: "Our university had a big data leak and I want to prepare my friends.",
            }),
            { status: 200, headers: { "Content-Type": "application/json" } },
          );
        }

        // ElevenLabs Instant Voice Clone
        if (url.includes("api.elevenlabs.io/v1/voices/add")) {
          return new Response(
            JSON.stringify({ voice_id: "cloned-sam-voice-123" }),
            { status: 200, headers: { "Content-Type": "application/json" } },
          );
        }

        // ElevenLabs Delete Voice
        if (url.includes("api.elevenlabs.io/v1/voices/") && method === "DELETE") {
          const voiceId = url.split("/voices/")[1] ?? "";
          deletedVoices.push(voiceId);
          return new Response(JSON.stringify({ status: "ok" }), {
            status: 200,
            headers: { "Content-Type": "application/json" },
          });
        }

        // ElevenLabs TTS
        if (url.includes("api.elevenlabs.io/v1/text-to-speech/")) {
          const fakeMp3 = new Uint8Array([0x49, 0x44, 0x33, 0x03, 0x00, 0x01]);
          return new Response(fakeMp3, {
            status: 200,
            headers: { "Content-Type": "audio/mpeg" },
          });
        }

        return new Response("Not Found", { status: 404 });
      }),
    );
  });

  afterEach(() => {
    vi.useRealTimers();
    vi.unstubAllGlobals();
  });

  it("registers device tokens for the signed-in account and protects deletion", async () => {
    const { env, db } = createTestEnv();
    await req(env, "/api/health");
    const login = async (email: string, password: string) => {
      const response = await req(env, "/api/auth/login", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ email, password }) });
      return (await response.json()) as { token: string };
    };
    const paul = await login("jonashitter@gmail.com", "demo-jonas");
    const join = await req(env, "/api/join/UNICREW", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ name: "Sam", email: "sam@uni.example" }) });
    const sam = await join.json() as { token: string };
    const request = (method: string) => ({ method, headers: { "Content-Type": "application/json" }, body: JSON.stringify({ token: "device-token" }) });
    expect((await req(env, "/api/push-device", request("PUT"))).status).toBe(401);
    expect((await req(env, "/api/push-device", request("PUT"), paul.token)).status).toBe(200);
    expect((await req(env, "/api/push-device", request("DELETE"), sam.token)).status).toBe(200);
    expect(await db.prepare("SELECT token FROM push_devices WHERE token = ?").bind("device-token").first()).toBeTruthy();
    expect((await req(env, "/api/push-device", request("PUT"), sam.token)).status).toBe(200);
    expect((await req(env, "/api/push-device", request("DELETE"), paul.token)).status).toBe(200);
    expect(await db.prepare("SELECT token FROM push_devices WHERE token = ?").bind("device-token").first()).toBeTruthy();
    expect((await req(env, "/api/push-device", request("DELETE"), sam.token)).status).toBe(200);
    expect(await db.prepare("SELECT token FROM push_devices WHERE token = ?").bind("device-token").first()).toBeNull();
  });

  it("sends a short-lived FCM wakeup without call contents", async () => {
    const keys = await crypto.subtle.generateKey({ name: "RSASSA-PKCS1-v1_5", modulusLength: 2048, publicExponent: new Uint8Array([1, 0, 1]), hash: "SHA-256" }, true, ["sign", "verify"]) as CryptoKeyPair;
    const pkcs8 = new Uint8Array(await crypto.subtle.exportKey("pkcs8", keys.privateKey) as ArrayBuffer);
    const privateKey = `-----BEGIN PRIVATE KEY-----\n${btoa(String.fromCharCode(...pkcs8))}\n-----END PRIVATE KEY-----`;
    const { env } = createTestEnv({ FCM_SERVICE_ACCOUNT: JSON.stringify({ project_id: "test-project", client_email: "service@example.test", private_key: privateKey }) });
    await req(env, "/api/health");
    const login = await req(env, "/api/auth/login", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ email: "jonashitter@gmail.com", password: "demo-jonas" }) });
    const { token } = await login.json() as { token: string };
    await req(env, "/api/push-device", { method: "PUT", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ token: "device-token" }) }, token);
    const account = await env.DB.prepare("SELECT id FROM accounts WHERE email = ?").bind("jonashitter@gmail.com").first<{ id: string }>();
    const fetchMock = vi.fn(async (input: RequestInfo | URL, _init?: RequestInit) => new Response(JSON.stringify(String(input).includes("oauth2.googleapis.com") ? { access_token: "access" } : { name: "sent" }), { status: 200 }));
    vi.stubGlobal("fetch", fetchMock);
    await sendCallPush(env, account!.id, "call-id");
    expect(fetchMock).toHaveBeenCalledTimes(2);
    const sent = JSON.parse(fetchMock.mock.calls[1]![1]!.body as string);
    expect(sent.message).toEqual({ token: "device-token", data: { type: "incoming_call", callId: "call-id" }, android: { priority: "high", ttl: "60s" } });
  });

  it("Flow 1 & 2: Invite OG HTML, metadata, passwordless join, duplicate 409, and Paul login", async () => {
    const { env } = createTestEnv();

    const healthRes = await req(env, "/api/health");
    expect(healthRes.status).toBe(200);
    const health = (await healthRes.json()) as { ok: boolean; demoMode: boolean };
    expect(health.ok).toBe(true);
    expect(health.demoMode).toBe(true);

    // Public OG invite HTML
    const joinHtmlRes = await req(env, "/join/UNICREW");
    expect(joinHtmlRes.status).toBe(200);
    const html = await joinHtmlRes.text();
    expect(html).toContain("Join Jonas&#39;s group: Uni crew");
    expect(html).toContain("hackyourmates://join/UNICREW");

    // Expired invite HTML
    const badJoinHtml = await req(env, "/join/EXPIRED99");
    expect(badJoinHtml.status).toBe(404);
    expect(await badJoinHtml.text()).toContain("This invite has expired");

    // Assetlinks
    const assetLinksRes = await req(env, "/.well-known/assetlinks.json");
    expect(assetLinksRes.status).toBe(200);
    const assetLinks = (await assetLinksRes.json()) as Array<{ relation: string[] }>;
    expect(assetLinks[0]?.relation).toContain("delegate_permission/common.handle_all_urls");

    // Invite metadata API
    const inviteRes = await req(env, "/api/invites/UNICREW");
    expect(inviteRes.status).toBe(200);
    const invite = (await inviteRes.json()) as {
      ownerName: string;
      groupName: string;
      memberCount: number;
    };
    expect(invite.ownerName).toBe("Jonas");
    expect(invite.groupName).toBe("Uni crew");
    expect(invite.memberCount).toBe(4); // Jonas + 3 simulated friends

    // Sam joins without password
    const joinRes = await req(env, "/api/join/UNICREW", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        name: "Sam",
        email: "sam@uni.example",
        phone: "+491701234567",
      }),
    });
    expect(joinRes.status).toBe(201);
    const joined = (await joinRes.json()) as {
      token: string;
      account: { id: string; name: string; email: string; phone: string };
    };
    expect(joined.token).toBeTruthy();
    expect(joined.account.name).toBe("Sam");

    // Duplicate email returns 409
    const dupRes = await req(env, "/api/join/UNICREW", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ name: "Sam 2", email: "SAM@uni.example" }),
    });
    expect(dupRes.status).toBe(409);

    // A member who joined without a password can sign in using their email.
    const samLoginRes = await req(env, "/api/auth/login", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ email: "  SAM@uni.example  " }),
    });
    expect(samLoginRes.status).toBe(200);
    const samLogin = await samLoginRes.json() as { token: string; account: { id: string } };
    expect(samLogin.token).toBeTruthy();
    expect(samLogin.account.id).toBe(joined.account.id);

    // Existing demo accounts also sign in without passwords.
    const paulLoginRes = await req(env, "/api/auth/login", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ email: "jonashitter@gmail.com" }),
    });
    expect(paulLoginRes.status).toBe(200);
    const paulLogin = (await paulLoginRes.json()) as { token: string; account: { name: string } };
    expect(paulLogin.token).toBeTruthy();
    expect(paulLogin.account.name).toBe("Jonas");

    for (const [email, status] of [["", 400], ["bad-email", 400], ["unknown@example.com", 401], ["maya@sim.hackyourmates.local", 401]] as const) {
      const response = await req(env, "/api/auth/login", {
        method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ email }),
      });
      expect(response.status).toBe(status);
    }
  });

  it("marks the mission done after a real launch, but not a self-test", async () => {
    const { env } = createTestEnv();
    const join = await req(env, "/api/join/UNICREW", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ name: "Sam", email: "sam@uni.example" }),
    });
    const { token } = await join.json() as { token: string };
    const mission = async () => {
      const learn = await (await req(env, "/api/learn", {}, token)).json() as {
        demoPath: Array<{ slug: string; status: string; locked: boolean }>;
      };
      return learn.demoPath.find((item) => item.slug === "msn-02-hack-mates");
    };
    const launch = (isTestRun: boolean) => req(env, "/api/exercises", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ channels: ["email"], isTestRun }),
    }, token);

    expect((await launch(true)).status).toBe(201);
    expect(await mission()).toMatchObject({ status: "not_started", locked: true });
    expect((await launch(false)).status).toBe(201);
    expect(await mission()).toMatchObject({ status: "secured", locked: false });
    expect(await mission()).toMatchObject({ status: "secured" });
  });

  it("routes only the configured demo recipient to its delivery address", async () => {
    const { env, db, email } = createTestEnv();
    const join = await req(env, "/api/join/UNICREW", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ name: "Sam", email: "sam@uni.example" }),
    });
    const { token } = (await join.json()) as { token: string };
    await db.prepare("INSERT INTO account_delivery_addresses (account_id, email) VALUES (?, ?)")
      .bind("acc-paul", "inbox@example.com").run();
    const launch = await req(env, "/api/exercises", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ channels: ["email"] }),
    }, token);
    expect(launch.status).toBe(201);
    expect(email.sentMessages).toHaveLength(1);
    expect(email.sentMessages[0]).toMatchObject({ to: "inbox@example.com" });
    const selfTest = await req(env, "/api/exercises", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ channels: ["email"], isTestRun: true }),
    }, token);
    expect(selfTest.status).toBe(201);
    expect(email.sentMessages[1]).toMatchObject({ to: "sam@uni.example" });
  });

  it("generates and sends email copy using the group description", async () => {
    const { env, db, email } = createTestEnv({ DEEPSEEK_API_KEY: "test-deepseek-key" });
    const join = await req(env, "/api/join/UNICREW", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ name: "Sam", email: "sam@uni.example" }),
    });
    const { token } = await join.json() as { token: string };
    await db.prepare("UPDATE groups SET description = ? WHERE invite_code = ?").bind("TUM university friends", "UNICREW").run();
    const llm = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const body = JSON.parse(init?.body as string);
      const result = String(input).endsWith("/v1/tools/search")
        ? body.query.includes("official website")
          ? { results: [{ title: "About TUM", url: "https://www.tum.de/", site_icon: "https://cdn.deepseek.com/site-icons/tum.de", content: "TUM campus services" }] }
          : { results: [{ title: "Campus phishing", snippet: "Beware of fake login requests." }] }
        : { choices: [{ finish_reason: "stop", message: { content: JSON.stringify(body.messages[0].content.startsWith("Extract")
          ? { organization: "TUM" }
          : { senderName: "Campus IT", subject: "Check your account", intro: "Please review your account.", urgency: "Please act within 24 hours.", accentColor: "#0065bd" }) } }] };
      return new Response(JSON.stringify(result), { status: 200 });
    });
    vi.stubGlobal("fetch", llm);

    const launch = await req(env, "/api/exercises", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ channels: ["email"], isTestRun: true }),
    }, token);

    expect(launch.status).toBe(201);
    expect(llm).toHaveBeenCalledTimes(4);
    expect(llm.mock.calls[0]![0]).toBe("https://api.deepseek.com/v1/tools/search");
    const searchBody = JSON.parse(llm.mock.calls[0]![1]!.body as string);
    expect(JSON.stringify(searchBody)).not.toContain("TUM university friends");
    const requestBody = JSON.parse(llm.mock.calls[3]![1]!.body as string);
    expect(requestBody.messages[0].content).toContain("Group description: TUM university friends");
    expect(requestBody.messages[0].content).toContain("Beware of fake login requests.");
    expect(requestBody.messages[0].content).toContain("TUM campus services");
    expect(llm.mock.calls[3]![0]).toBe("https://api.deepseek.com/chat/completions");
    expect(requestBody.model).toBe("deepseek-flash");
    expect(requestBody.response_format).toEqual({ type: "json_object" });
    expect(requestBody.thinking).toEqual({ type: "disabled" });
    expect(email.sentMessages[0]).toMatchObject({ subject: "Check your account", to: "sam@uni.example" });
    expect(email.sentMessages[0]).toMatchObject({ html: expect.stringContaining("https://cdn.deepseek.com/site-icons/tum.de") });
  });

  it("does not generate email copy if web research fails", async () => {
    const llm = vi.fn(async () => new Response("unavailable", { status: 503 }));
    vi.stubGlobal("fetch", llm);
    const result = await generateEmailCopy(
      { apiKey: "test-deepseek-key" },
      { scenario: "university-account-reverification", groupDescription: "University friends" },
    );
    expect(result).toBeNull();
    expect(llm).toHaveBeenCalledOnce();
  });

  it("uses the default voice for calls without voice-cloning consent", async () => {
    const { env, kvStore } = createTestEnv();
    const join = await req(env, "/api/join/UNICREW", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ name: "Sam", email: "sam@uni.example", phone: "+491709998877" }),
    });
    const { token } = (await join.json()) as { token: string };
    const practice = await req(env, "/api/practice", {}, token);
    expect(await practice.json()).toMatchObject({ canUseVoiceCall: true, hasVoiceConsent: false });
    const launch = await req(env, "/api/exercises", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ channels: ["email", "voice_call"] }),
    }, token);
    expect(launch.status).toBe(201);
    expect(await launch.json()).toMatchObject({ callCreatedCount: 1 });
    expect(fetchCalls.some((call) => call.url.includes("/text-to-speech/21m00Tcm4TlvDq8ikWAM"))).toBe(true);
    expect(fetchCalls.some((call) => call.url.includes("/voices/add"))).toBe(false);
    const cached = await kvStore.list({ prefix: "call-tts-cache/21m00Tcm4TlvDq8ikWAM/" });
    expect(cached.keys.length).toBeGreaterThan(0);
  });

  it("Flow 3 & 4: Consent toggles, voice delete, interview STT + Anthropic context + ElevenLabs clone + fallbacks", async () => {
    const { env, kvStore } = createTestEnv();

    const joinRes = await req(env, "/api/join/UNICREW", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ name: "Sam", email: "sam@uni.example" }),
    });
    const { token: samToken } = (await joinRes.json()) as { token: string };

    // First test skipping voice consent -> clone is NEVER created
    const skipVoiceConsent = await req(
      env,
      "/api/onboarding/consent",
      {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          exerciseConsent: true,
          voiceConsent: false,
          textVersion: "v1-demo-2026-11",
        }),
      },
      samToken,
    );
    expect(skipVoiceConsent.status).toBe(200);

    // Upload audio answer via multipart
    const form = new FormData();
    form.append("questionIndex", "0");
    form.append("question", "Why do you want to join Jonas's group?");
    form.append(
      "audio",
      new Blob([new Uint8Array([1, 2, 3, 4])], { type: "audio/webm" }),
      "q0.webm",
    );
    const ansRes = await req(
      env,
      "/api/onboarding/interview/answer",
      { method: "POST", body: form },
      samToken,
    );
    expect(ansRes.status).toBe(200);
    const ansData = (await ansRes.json()) as {
      transcript: string;
      audioR2Key: string;
    };
    expect(ansData.transcript).toContain("university had a big data leak");
    expect(kvStore.store.has(ansData.audioR2Key)).toBe(true);

    // Finish without voice consent -> skipped_no_consent
    const finishNoConsent = await req(
      env,
      "/api/onboarding/interview/finish",
      { method: "POST", headers: { "Content-Type": "application/json" }, body: "{}" },
      samToken,
    );
    expect(finishNoConsent.status).toBe(200);
    const finishNoConsentData = (await finishNoConsent.json()) as {
      context: { threat_context: string; recommended_scenario: string };
      voiceClone: { status: string; voiceId: string | null };
    };
    expect(finishNoConsentData.context.threat_context).toBe("university data leak");
    expect(finishNoConsentData.context.recommended_scenario).toBe(
      "university-account-reverification",
    );
    expect(finishNoConsentData.voiceClone.status).toBe("skipped_no_consent");
    expect(finishNoConsentData.voiceClone.voiceId).toBeNull();

    // Verify Check24 Anthropic proxy headers & model
    const llmCall = fetchCalls.find((c) => c.url.includes("llm.hackatum.check24.de"));
    expect(llmCall).toBeDefined();
    expect(llmCall?.headers["authorization"]).toBe("Bearer test-llm-key");
    expect(llmCall?.headers["anthropic-version"]).toBe("2023-06-01");
    expect((llmCall?.body as { model: string }).model).toBe("claude-haiku-5-5");

    // Questions & TTS route
    const qRes = await req(env, "/api/onboarding/interview/questions", {}, samToken);
    expect(qRes.status).toBe(200);
    const qData = (await qRes.json()) as {
      ownerName: string;
      questions: Array<{ text: string; ttsUrl: string }>;
    };
    expect(qData.ownerName).toBe("Jonas");
    expect(qData.questions[0]?.text).toContain("Jonas's group");

    const unauthTts = await req(env, qData.questions[0]!.ttsUrl);
    expect(unauthTts.status).toBe(401);

    const ttsCountBefore = fetchCalls.filter((c) =>
      c.url.includes("/text-to-speech/"),
    ).length;

    const ttsRes = await req(env, qData.questions[0]!.ttsUrl, {}, samToken);
    expect(ttsRes.status).toBe(200);
    expect(ttsRes.headers.get("Content-Type")).toBe("audio/mpeg");
    expect(ttsRes.headers.get("X-TTS-Cache")).toBe("MISS");

    const ttsCachedRes = await req(env, qData.questions[0]!.ttsUrl, {}, samToken);
    expect(ttsCachedRes.status).toBe(200);
    expect(ttsCachedRes.headers.get("Content-Type")).toBe("audio/mpeg");
    expect(ttsCachedRes.headers.get("X-TTS-Cache")).toBe("HIT");

    const ttsCountAfter = fetchCalls.filter((c) =>
      c.url.includes("/text-to-speech/"),
    ).length;
    expect(ttsCountAfter - ttsCountBefore).toBe(1);

    // Now grant voice consent & finish interview -> creates ElevenLabs instant voice clone
    const grantConsent = await req(
      env,
      "/api/onboarding/consent",
      {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          exerciseConsent: true,
          voiceConsent: true,
          textVersion: "v1-demo-2026-11",
        }),
      },
      samToken,
    );
    expect(grantConsent.status).toBe(200);
    // Consent given after the interview clones from the answers already recorded.
    const grantData = (await grantConsent.json()) as { voiceCloneStatus: string | null };
    expect(grantData.voiceCloneStatus).toBe("ready");
    const lateClone = await env.DB.prepare(
      "SELECT status, voice_id FROM voice_clones WHERE deleted_at IS NULL ORDER BY created_at DESC LIMIT 1",
    ).first<{ status: string; voice_id: string }>();
    expect(lateClone).toEqual({ status: "ready", voice_id: "cloned-sam-voice-123" });

    const finishWithConsent = await req(
      env,
      "/api/onboarding/interview/finish",
      { method: "POST", headers: { "Content-Type": "application/json" }, body: "{}" },
      samToken,
    );
    const finishData = (await finishWithConsent.json()) as {
      voiceClone: { status: string; voiceId: string };
    };
    expect(finishData.voiceClone.status).toBe("ready");
    expect(finishData.voiceClone.voiceId).toBe("cloned-sam-voice-123");

    // Revoke & delete voice clone
    const delVoiceRes = await req(env, "/api/voice", { method: "DELETE" }, samToken);
    expect(delVoiceRes.status).toBe(200);
    const delVoiceData = (await delVoiceRes.json()) as { deletedClones: number };
    expect(delVoiceData.deletedClones).toBe(1);
    expect(deletedVoices).toContain("cloned-sam-voice-123");
  });

  it("builds a missing voice clone on practice load for accounts that consented after their interview", async () => {
    const { env } = createTestEnv();
    const joinRes = await req(env, "/api/join/UNICREW", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ name: "Sam", email: "sam@uni.example" }),
    });
    const { token, account } = (await joinRes.json()) as {
      token: string;
      account: { id: string };
    };

    const form = new FormData();
    form.append("questionIndex", "0");
    form.append("question", "Why do you want to join Jonas's group?");
    form.append("audio", new Blob([new Uint8Array([1, 2, 3, 4])], { type: "audio/webm" }), "q0.webm");
    expect((await req(env, "/api/onboarding/interview/answer", { method: "POST", body: form }, token)).status).toBe(200);
    expect(
      (
        await req(
          env,
          "/api/onboarding/interview/finish",
          { method: "POST", headers: { "Content-Type": "application/json" }, body: "{}" },
          token,
        )
      ).status,
    ).toBe(200);

    // Consent stored by an older backend that did not clone on late consent.
    await env.DB.prepare(
      `INSERT INTO voice_consents (id, account_id, group_id, consented_at, text_version, revoked_at)
       VALUES ('late-consent', ?, 'grp-unicrew', ?, 'v1-demo-2026-11', NULL)`,
    )
      .bind(account.id, Date.now())
      .run();

    const practiceRes = await req(env, "/api/practice", {}, token);
    expect(practiceRes.status).toBe(200);
    const practice = (await practiceRes.json()) as { hasVoiceClone: boolean; voiceCloneStatus: string };
    expect(practice.hasVoiceClone).toBe(true);
    expect(practice.voiceCloneStatus).toBe("ready");
  });

  it("LLM & TTS graceful fallback when API keys are unconfigured", async () => {
    const { env } = createTestEnv({
      LLM_API_KEY: "",
      ELEVENLABS_API_KEY: "",
    });

    const joinRes = await req(env, "/api/join/UNICREW", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ name: "Sam", email: "sam@uni.example" }),
    });
    const { token: samToken } = (await joinRes.json()) as { token: string };

    const ttsRes = await req(env, "/api/tts?text=Hello", {}, samToken);
    expect(ttsRes.status).toBe(204);

    // JSON text fallback for interview answer
    const ansRes = await req(
      env,
      "/api/onboarding/interview/answer",
      {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          questionIndex: 0,
          text: "Our university leaked student data.",
        }),
      },
      samToken,
    );
    expect(ansRes.status).toBe(200);

    const finishRes = await req(
      env,
      "/api/onboarding/interview/finish",
      { method: "POST", headers: { "Content-Type": "application/json" }, body: "{}" },
      samToken,
    );
    expect(finishRes.status).toBe(200);
    const finishData = (await finishRes.json()) as {
      context: { threat_context: string; recommended_scenario: string };
    };
    expect(finishData.context.threat_context).toBe("university data leak");
    expect(finishData.context.recommended_scenario).toBe(
      "university-account-reverification",
    );
  });

  it("Flows 5, 6, 7, 8, 9, 11: Full end-to-end demo run + live bites + calls + debrief + report + reset", async () => {
    vi.useFakeTimers();
    vi.setSystemTime(new Date("2026-11-28T15:00:00Z"));

    const { env, kvStore, email } = createTestEnv();

    // 1. Sam joins
    const joinRes = await req(env, "/api/join/UNICREW", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        name: "Sam",
        email: "sam@uni.example",
        phone: "+491709998877",
      }),
    });
    const { token: samToken } = (await joinRes.json()) as { token: string };

    // 2. Paul logs in
    const paulLoginRes = await req(env, "/api/auth/login", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ email: "jonashitter@gmail.com", password: "demo-jonas" }),
    });
    const { token: paulToken } = (await paulLoginRes.json()) as { token: string };

    // 3. Sam grants both consents, records interview answer, finishes -> clone ready
    await req(
      env,
      "/api/onboarding/consent",
      {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ exerciseConsent: true, voiceConsent: true }),
      },
      samToken,
    );
    const form = new FormData();
    form.append("questionIndex", "0");
    form.append(
      "audio",
      new Blob([new Uint8Array([1, 2, 3, 4, 5])], { type: "audio/mp4" }),
      "q0.m4a",
    );
    await req(
      env,
      "/api/onboarding/interview/answer",
      { method: "POST", body: form },
      samToken,
    );
    await req(
      env,
      "/api/onboarding/interview/finish",
      { method: "POST", headers: { "Content-Type": "application/json" }, body: "{}" },
      samToken,
    );

    // 4. Flow 5: MOD 01 locked MSN 02 -> complete MOD 01 -> MSN 02 unlocks
    const learnBefore = (await (
      await req(env, "/api/learn", {}, samToken)
    ).json()) as {
      mod01Completed: boolean;
      msn02Unlocked: boolean;
      demoPath: Array<{ slug: string; locked: boolean }>;
      chapters: Array<{ title: string; modules: Array<{ slug: string; content: string[]; questions: unknown[] }> }>;
    };
    expect(learnBefore.mod01Completed).toBe(false);
    expect(learnBefore.msn02Unlocked).toBe(false);
    expect(learnBefore.chapters.map((chapter) => chapter.title)).toEqual([
      "Spot the bait", "Lock your doors", "Smarter scams", "AI fakes",
    ]);
    expect(learnBefore.chapters.map((chapter) => chapter.modules.length)).toEqual([5, 5, 5, 6]);
    expect(learnBefore.chapters.flatMap((chapter) => chapter.modules).every(
      (lesson) => lesson.slug && lesson.content.length > 0 && lesson.questions.length > 0,
    )).toBe(true);
    expect(learnBefore.demoPath.find((l) => l.slug === "msn-02-hack-mates")?.locked).toBe(
      true,
    );

    const lockedComplete = await req(
      env,
      "/api/learn/msn-02-hack-mates/complete",
      { method: "POST" },
      samToken,
    );
    expect(lockedComplete.status).toBe(403);

    const mod01Complete = await req(
      env,
      "/api/learn/mod-01-spot-phishing/complete",
      { method: "POST" },
      samToken,
    );
    expect(mod01Complete.status).toBe(200);
    const learnAfter = (await mod01Complete.json()) as {
      mod01Completed: boolean;
      msn02Unlocked: boolean;
    };
    expect(learnAfter.mod01Completed).toBe(true);
    expect(learnAfter.msn02Unlocked).toBe(true);

    // 5. Flow 6: Launch exercise (Email + Voice Call)
    // Even if EMAIL.send throws in local dev, exercise & call still succeed!
    email.shouldThrowError = "Unverified local domain";
    const launchRes = await req(
      env,
      "/api/exercises",
      {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          scenario: "university-account-reverification",
          channels: ["email", "voice_call"],
        }),
      },
      samToken,
    );
    expect(launchRes.status).toBe(201);
    const launchData = (await launchRes.json()) as {
      exercise: { id: string };
      callCreatedCount: number;
      recipients: Array<{
        name: string;
        isSimulated: boolean;
        token: string;
        reportCode: string;
        deliveryStatus: string;
        callStatus: string | null;
      }>;
    };
    expect(launchData.callCreatedCount).toBe(1);
    expect(launchData.recipients).toHaveLength(4);
    const paulRecipient = launchData.recipients.find((r) => r.name === "Jonas")!;
    expect(paulRecipient.deliveryStatus).toBe("local_simulated");
    expect(paulRecipient.callStatus).toBe("pending");

    // Now test normal EMAIL.send path as well
    email.shouldThrowError = null;

    // 6. Flow 9: Live bites progression: 0/5 -> +6s Maya (1/5) -> +10s Leo (spotted=1)
    // Paul cannot read Sam's live pending results
    const paulLiveForbidden = await req(
      env,
      `/api/results/${launchData.exercise.id}/live`,
      {},
      paulToken,
    );
    expect(paulLiveForbidden.status).toBe(403);

    const live0 = (await (
      await req(env, `/api/results/${launchData.exercise.id}/live`, {}, samToken)
    ).json()) as {
      totalCount: number;
      fellCount: number;
      spottedCount: number;
      pendingCount: number;
      headline: string;
    };
    expect(live0.totalCount).toBe(4);
    expect(live0.fellCount).toBe(0);
    expect(live0.pendingCount).toBe(4);
    expect(live0.headline).toBe("0 of 4 friends fell for it");

    // Advance +6 seconds -> Maya falls
    vi.advanceTimersByTime(6_000);
    const live6s = (await (
      await req(env, `/api/results/${launchData.exercise.id}/live`, {}, samToken)
    ).json()) as typeof live0;
    expect(live6s.fellCount).toBe(1);
    expect(live6s.spottedCount).toBe(0);
    expect(live6s.headline).toBe("1 of 4 friends fell for it");

    // Advance +4 more seconds (+10s total) -> Leo reports
    vi.advanceTimersByTime(4_000);
    const live10s = (await (
      await req(env, `/api/results/${launchData.exercise.id}/live`, {}, samToken)
    ).json()) as typeof live0;
    expect(live10s.fellCount).toBe(1);
    expect(live10s.spottedCount).toBe(1);
    expect(live10s.pendingCount).toBe(2);

    // 7. Flow 7: Paul receives incoming call, streams R2 audio, answers call
    const pendingCallRes = await req(env, "/api/calls/pending", {}, paulToken);
    expect(pendingCallRes.status).toBe(200);
    const pendingCallData = (await pendingCallRes.json()) as {
      call: {
        id: string;
        callerName: string;
        script: string;
        hasAudio: boolean;
        audioUrl: string;
      } | null;
    };
    expect(pendingCallData.call).not.toBeNull();
    expect(pendingCallData.call?.callerName).toBe("Sam");
    expect(pendingCallData.call?.hasAudio).toBe(true);

    // Sam cannot fetch Paul's call audio
    const samAudioForbidden = await req(
      env,
      pendingCallData.call!.audioUrl,
      {},
      samToken,
    );
    expect(samAudioForbidden.status).toBe(403);

    // Paul streams MP3 audio from R2
    const paulAudioRes = await req(
      env,
      pendingCallData.call!.audioUrl,
      {},
      paulToken,
    );
    expect(paulAudioRes.status).toBe(200);
    expect(paulAudioRes.headers.get("Content-Type")).toBe("audio/mpeg");
    expect((await paulAudioRes.arrayBuffer()).byteLength).toBeGreaterThan(0);

    // Paul answers call
    const answerRes = await req(
      env,
      `/api/calls/${pendingCallData.call!.id}/answer`,
      { method: "POST" },
      paulToken,
    );
    expect(answerRes.status).toBe(200);
    expect((await req(env, `/api/calls/${pendingCallData.call!.id}/answer`, { method: "POST" }, paulToken)).status).toBe(409);
    expect((await req(env, `/api/calls/${pendingCallData.call!.id}/decline`, { method: "POST" }, paulToken)).status).toBe(409);

    const pendingAfterAnswer = (await (
      await req(env, "/api/calls/pending", {}, paulToken)
    ).json()) as { call: unknown };
    expect(pendingAfterAnswer.call).toBeNull();

    // 8. Flow 8: Paul opens email link -> HTML deep link + API reveal + red-flag debrief
    const exerciseHtmlRes = await req(env, `/exercise/${paulRecipient.token}`);
    expect(exerciseHtmlRes.status).toBe(200);
    expect(await exerciseHtmlRes.text()).toContain(
      `hackyourmates://exercise/${paulRecipient.token}`,
    );

    const exerciseGetRes = await req(env, `/api/exercise/${paulRecipient.token}`);
    expect(exerciseGetRes.status).toBe(200);
    const exerciseGet = (await exerciseGetRes.json()) as {
      launcherName: string;
      redFlags: Array<{ region: string }>;
      debrief: { cards: Array<{ trick: string }> };
    };
    expect(exerciseGet.launcherName).toBe("Sam");
    expect(exerciseGet.redFlags).toHaveLength(3);
    expect(exerciseGet.debrief.cards).toHaveLength(3);

    // Reveal records clicked -> Sam gets +1 launcher point -> live bites is now 2 of 4!
    const revealRes = await req(
      env,
      `/api/exercise/${paulRecipient.token}/reveal`,
      { method: "POST" },
    );
    expect(revealRes.status).toBe(200);
    const revealData = (await revealRes.json()) as {
      outcome: string;
      launcherPointAwarded: boolean;
      unlockedLessonSlug: string;
    };
    expect(revealData.outcome).toBe("clicked");
    expect(revealData.launcherPointAwarded).toBe(true);
    expect(revealData.unlockedLessonSlug).toBe("calls-from-friends");

    const liveAfterPaulClick = (await (
      await req(env, `/api/results/${launchData.exercise.id}/live`, {}, samToken)
    ).json()) as typeof live0;
    expect(liveAfterPaulClick.fellCount).toBe(2);
    expect(liveAfterPaulClick.headline).toBe("2 of 4 friends fell for it");

    // Debrief red-flag taps
    const normalTap = await req(env, `/api/exercise/${paulRecipient.token}/flag`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ region: "greeting" }),
    });
    expect(normalTap.status).toBe(200);
    const normalTapData = (await normalTap.json()) as {
      isRedFlag: boolean;
      reason: string;
      foundCount: number;
    };
    expect(normalTapData.isRedFlag).toBe(false);
    expect(normalTapData.reason).toBe("That one is normal. Keep looking.");
    expect(normalTapData.foundCount).toBe(0);

    const flag1 = (await (
      await req(env, `/api/exercise/${paulRecipient.token}/flag`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ region: "sender" }),
      })
    ).json()) as { isRedFlag: boolean; foundCount: number; canAdvance: boolean };
    expect(flag1.isRedFlag).toBe(true);
    expect(flag1.foundCount).toBe(1);
    expect(flag1.canAdvance).toBe(false);

    const flag2 = (await (
      await req(env, `/api/exercise/${paulRecipient.token}/flag`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ region: "urgency" }),
      })
    ).json()) as { isRedFlag: boolean; foundCount: number; canAdvance: boolean };
    expect(flag2.isRedFlag).toBe(true);
    expect(flag2.foundCount).toBe(2);
    expect(flag2.canAdvance).toBe(true);

    // Reporting after clicking does NOT award spotting point
    const lateReport = (await (
      await req(
        env,
        "/api/reports",
        {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ reportCode: paulRecipient.reportCode }),
        },
        paulToken,
      )
    ).json()) as { outcome: string; spottingPointAwarded: boolean };
    expect(lateReport.outcome).toBe("clicked");
    expect(lateReport.spottingPointAwarded).toBe(false);

    // 9. Second exercise: Paul reports via reportCode BEFORE reveal -> +1 spotting point
    const launch2 = (await (
      await req(
        env,
        "/api/exercises",
        {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({
            scenario: "university-account-reverification",
            channels: ["email", "voice_call"],
          }),
        },
        samToken,
      )
    ).json()) as typeof launchData;
    expect(email.sentMessages).toHaveLength(1);
    const paul2 = launch2.recipients.find((r) => r.name === "Jonas")!;

    const timelyReport = (await (
      await req(
        env,
        "/api/reports",
        {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ reportCode: paul2.reportCode }),
        },
        paulToken,
      )
    ).json()) as { outcome: string; spottingPointAwarded: boolean };
    expect(timelyReport.outcome).toBe("reported");
    expect(timelyReport.spottingPointAwarded).toBe(true);

    // Reporting the same code again must be rejected and award nothing.
    const repeatReport = await req(
      env,
      "/api/reports",
      {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ reportCode: paul2.reportCode }),
      },
      paulToken,
    );
    expect(repeatReport.status).toBe(409);

    // Paul's pending second call can be declined or expired after 60s
    const call2Pending = (await (
      await req(env, "/api/calls/pending", {}, paulToken)
    ).json()) as { call: { id: string } };
    expect(call2Pending.call).not.toBeNull();
    const declineRes = await req(
      env,
      `/api/calls/${call2Pending.call.id}/decline`,
      { method: "POST" },
      paulToken,
    );
    expect(declineRes.status).toBe(200);

    // Check practice ranking & test run privacy
    const testRunRes = await req(
      env,
      "/api/exercises",
      {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          isTestRun: true,
          channels: ["email"],
        }),
      },
      samToken,
    );
    expect(testRunRes.status).toBe(201);
    const testRunData = (await testRunRes.json()) as {
      recipients: Array<{ reportCode: string }>;
    };
    const testReport = (await (
      await req(
        env,
        "/api/reports",
        {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ reportCode: testRunData.recipients[0]!.reportCode }),
        },
        samToken,
      )
    ).json()) as { spottingPointAwarded: boolean };
    expect(testReport.spottingPointAwarded).toBe(false);

    const practicePaul = (await (
      await req(env, "/api/practice", {}, paulToken)
    ).json()) as {
      attackLog: Array<{ isTestRun: boolean }>;
      ranking: Array<{ name: string; spottingPoints: number; launcherPoints: number }>;
    };
    expect(practicePaul.attackLog.some((e) => e.isTestRun)).toBe(false);
    const samRank = practicePaul.ranking.find((r) => r.name === "Sam")!;
    expect(samRank.launcherPoints).toBe(2); // Paul + Maya

    // 10. Flow 11: Demo reset is disabled outside demo mode and needs no secret.
    const disabledReset = await req({ ...env, DEMO_MODE: "0" }, "/api/demo/reset", {
      method: "POST",
    });
    expect(disabledReset.status).toBe(403);

    const resetRes = await req(env, "/api/demo/reset", {
      method: "POST",
    });
    expect(resetRes.status).toBe(200);
    const resetData = (await resetRes.json()) as {
      ok: boolean;
      deletedAccounts: number;
      deletedClones: number;
      deletedExercises: number;
      inviteCode: string;
    };
    expect(resetData.ok).toBe(true);
    expect(resetData.deletedAccounts).toBe(1);
    expect(resetData.deletedClones).toBe(1);
    expect(resetData.deletedExercises).toBe(8); // 3 from this run + 5 seeded history attacks
    expect(resetData.inviteCode).toBe("UNICREW");
    expect(deletedVoices).toContain("cloned-sam-voice-123");
    expect(kvStore.store.size).toBe(0);

    // Sam's session is gone, Jonas's group & 4 simulated friends remain
    const samMeAfterReset = await req(env, "/api/me", {}, samToken);
    expect(samMeAfterReset.status).toBe(401);

    const inviteAfterReset = (await (
      await req(env, "/api/invites/UNICREW")
    ).json()) as { memberCount: number };
    expect(inviteAfterReset.memberCount).toBe(4);

    // The reset brings back the seeded attack history, so the ranking starts with points.
    const jonasAfterReset = (await (
      await req(env, "/api/auth/login", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ email: "jonashitter@gmail.com", password: "demo-jonas" }),
      })
    ).json()) as { token: string };
    const practiceAfterReset = (await (
      await req(env, "/api/practice", {}, jonasAfterReset.token)
    ).json()) as {
      attackLog: unknown[];
      ranking: Array<{ name: string; xp: number }>;
    };
    expect(practiceAfterReset.attackLog).toHaveLength(14);
    expect(Object.fromEntries(practiceAfterReset.ranking.map((r) => [r.name, r.xp]))).toEqual({
      Jonas: 50,
      "Leo Becker": 40,
      "Maya Lind": 30,
      "Nina Patel": 20,
    });
  });

  it("restores only seeded accounts and the default group", async () => {
    const { env, db } = createTestEnv();
    await req(env, "/api/invites/UNICREW");
    await db.prepare("INSERT INTO accounts (id, name, email, is_simulated, created_at) VALUES (?, ?, ?, ?, ?)")
      .bind("extra-sim", "Extra", "extra@example.com", 1, 1).run();
    await db.prepare("INSERT INTO groups (id, name, invite_code, owner_id, created_at) VALUES (?, ?, ?, ?, ?)")
      .bind("extra-group", "Extra", "EXTRA", "acc-paul", 1).run();
    await db.prepare("INSERT INTO group_memberships (account_id, group_id, joined_at) VALUES (?, ?, ?)")
      .bind("acc-paul", "extra-group", 1).run();

    const response = await req(env, "/api/demo/reset", {
      method: "POST",
    });
    expect(response.status).toBe(200);
    const accounts = await db.prepare("SELECT email FROM accounts ORDER BY email").all<{ email: string }>();
    expect(accounts.results.map((account) => account.email)).toEqual([
      "jonashitter@gmail.com", "leo@sim.hackyourmates.local",
      "maya@sim.hackyourmates.local", "nina@sim.hackyourmates.local",
    ]);
    const groups = await db.prepare("SELECT invite_code FROM groups").all<{ invite_code: string }>();
    expect(groups.results).toEqual([{ invite_code: "UNICREW" }]);
    const memberships = await db.prepare("SELECT group_id FROM group_memberships WHERE group_id = ?")
      .bind("extra-group").all();
    expect(memberships.results).toHaveLength(0);
  });

  it("preserves the account if its remote voice clone cannot be deleted", async () => {
    const { env, db } = createTestEnv();
    await req(env, "/api/invites/UNICREW");
    await db.prepare("INSERT INTO accounts (id, name, email, is_simulated, created_at) VALUES (?, ?, ?, ?, ?)")
      .bind("extra", "Extra", "extra@example.com", 0, 1).run();
    await db.prepare("INSERT INTO voice_clones (id, account_id, provider, voice_id, status, created_at) VALUES (?, ?, ?, ?, ?, ?)")
      .bind("clone", "extra", "elevenlabs", "remote-voice", "ready", 1).run();
    vi.stubGlobal("fetch", vi.fn(async () => new Response("unavailable", { status: 503 })));

    const response = await req(env, "/api/demo/reset", {
      method: "POST",
    });
    expect(response.status).toBe(500);
    expect(await db.prepare("SELECT id FROM accounts WHERE id = ?").bind("extra").first()).toBeTruthy();
    expect(await db.prepare("SELECT id FROM voice_clones WHERE id = ?").bind("clone").first()).toBeTruthy();
  });

  it("Call expires as missed after 60 seconds", async () => {
    vi.useFakeTimers();
    vi.setSystemTime(new Date("2026-11-28T15:00:00Z"));
    const { env } = createTestEnv();

    const { token: samToken } = (await (
      await req(env, "/api/join/UNICREW", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ name: "Sam", email: "sam@uni.example" }),
      })
    ).json()) as { token: string };

    const { token: paulToken } = (await (
      await req(env, "/api/auth/login", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ email: "jonashitter@gmail.com", password: "demo-jonas" }),
      })
    ).json()) as { token: string };

    await req(
      env,
      "/api/onboarding/consent",
      {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ exerciseConsent: true, voiceConsent: true }),
      },
      samToken,
    );

    await req(
      env,
      "/api/exercises",
      {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ channels: ["email", "voice_call"] }),
      },
      samToken,
    );

    // Advance 61 seconds
    vi.advanceTimersByTime(61_000);
    const pendingRes = await req(env, "/api/calls/pending", {}, paulToken);
    const pendingData = (await pendingRes.json()) as { call: unknown };
    expect(pendingData.call).toBeNull();
  });

  it("Android DTO compatibility: /api/me, /api/groups, /api/groups/join, textAnswer, targetIds, regionId, code", async () => {
    const { env, db } = createTestEnv();

    const { token: paulToken } = (await (
      await req(env, "/api/auth/login", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ email: "jonashitter@gmail.com", password: "demo-jonas" }),
      })
    ).json()) as { token: string };

    // Create a new group
    const createGroupRes = await req(
      env,
      "/api/groups",
      {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ name: "Lab Mates", description: "Security lab", personalContext: "lab supervisor" }),
      },
      paulToken,
    );
    expect(createGroupRes.status).toBe(201);
    const createdGroup = (await createGroupRes.json()) as {
      id: string;
      name: string;
      inviteCode: string;
    };
    expect(createdGroup.name).toBe("Lab Mates");
    expect(createdGroup.inviteCode).toBeTruthy();

    // Sam joins UNICREW, submits textAnswer multipart, and joins Lab Mates
    const { token: samToken, account: samAcc } = (await (
      await req(env, "/api/join/UNICREW", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ name: "Sam", email: "sam@uni.example" }),
      })
    ).json()) as { token: string; account: { id: string } };
    expect(samAcc.id).toBeTruthy();

    const joinLabRes = await req(
      env,
      "/api/groups/join",
      {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ inviteCode: createdGroup.inviteCode, personalContext: "research student" }),
      },
      samToken,
    );
    expect(joinLabRes.status).toBe(200);
    const joinedLab = (await joinLabRes.json()) as { id: string; name: string };
    expect(joinedLab.id).toBe(createdGroup.id);

    const contexts = await db.prepare("SELECT personal_context FROM group_memberships WHERE group_id = ? ORDER BY personal_context").bind(createdGroup.id).all<{ personal_context: string }>();
    expect(contexts.results.map((row) => row.personal_context)).toEqual(["lab supervisor", "research student"]);

    const meRes = await req(env, "/api/me", {}, samToken);
    expect(meRes.status).toBe(200);
    const me = (await meRes.json()) as {
      id: string;
      hasVoiceClone: boolean;
      groups: Array<{ id: string }>;
    };
    expect(me.id).toBe(samAcc.id);
    expect(me.hasVoiceClone).toBe(false);
    expect(me.groups.length).toBe(2);

    const form = new FormData();
    form.append("questionIndex", "0");
    form.append("textAnswer", "University leak worried our group");
    const ansRes = await req(
      env,
      "/api/onboarding/interview/answer",
      { method: "POST", body: form },
      samToken,
    );
    expect(ansRes.status).toBe(200);
    const ans = (await ansRes.json()) as { transcript: string; completed: boolean };
    expect(ans.transcript).toBe("University leak worried our group");
    expect(ans.completed).toBe(true);

    // Launch targeting Paul specifically via targetIds
    const launchRes = await req(
      env,
      "/api/exercises",
      {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          channels: ["email"],
          targetIds: ["acc-paul"],
        }),
      },
      samToken,
    );
    expect(launchRes.status).toBe(201);
    const launchData = (await launchRes.json()) as {
      exerciseId: string;
      recipientCount: number;
      recipients: Array<{ token: string; reportCode: string }>;
    };
    expect(launchData.recipientCount).toBe(1);

    const flagRes = await req(
      env,
      `/api/exercise/${launchData.recipients[0]!.token}/flag`,
      {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ regionId: "link" }),
      },
    );
    expect(flagRes.status).toBe(200);
    const flagData = (await flagRes.json()) as {
      regionId: string;
      isRedFlag: boolean;
      foundFlagIds: string[];
    };
    expect(flagData.regionId).toBe("link");
    expect(flagData.isRedFlag).toBe(true);
    expect(flagData.foundFlagIds).toContain("link");

    const reportRes = await req(
      env,
      "/api/reports",
      {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ code: launchData.recipients[0]!.reportCode }),
      },
      paulToken,
    );
    expect(reportRes.status).toBe(200);
    const reportData = (await reportRes.json()) as {
      status: string;
      pointsAwarded: number;
    };
    expect(reportData.status).toBe("reported");
    expect(reportData.pointsAwarded).toBe(1);
  });

  it("Call TTS caching: repeated call launches reuse cached audio & script across demo resets for Paul", async () => {
    const { env, kvStore } = createTestEnv();

    const joinRes = await req(env, "/api/join/UNICREW", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ name: "Sam", email: "sam@uni.example" }),
    });
    const { token: samToken } = (await joinRes.json()) as { token: string };

    const paulLoginRes = await req(env, "/api/auth/login", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ email: "jonashitter@gmail.com", password: "demo-jonas" }),
    });
    const { token: paulToken } = (await paulLoginRes.json()) as { token: string };

    // Give Paul a voice clone + consent and launch twice on Sam
    await req(
      env,
      "/api/onboarding/consent",
      {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ exerciseConsent: true, voiceConsent: true }),
      },
      paulToken,
    );
    await req(
      env,
      "/api/onboarding/consent",
      {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ exerciseConsent: true, voiceConsent: false }),
      },
      samToken,
    );

    const form = new FormData();
    form.append("questionIndex", "0");
    form.append(
      "audio",
      new Blob([new Uint8Array([9, 8, 7])], { type: "audio/mp4" }),
      "paul.m4a",
    );
    await req(
      env,
      "/api/onboarding/interview/answer",
      { method: "POST", body: form },
      paulToken,
    );
    await req(
      env,
      "/api/onboarding/interview/finish",
      { method: "POST", headers: { "Content-Type": "application/json" }, body: "{}" },
      paulToken,
    );

    const ttsBefore = fetchCalls.filter((c) => c.url.includes("/text-to-speech/")).length;
    const first = await req(
      env,
      "/api/exercises",
      {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          scenario: "university-account-reverification",
          channels: ["email", "voice_call"],
          targetIds: [
            (
              (await (await req(env, "/api/me", {}, samToken)).json()) as {
                id: string;
              }
            ).id,
          ],
        }),
      },
      paulToken,
    );
    expect(first.status).toBe(201);
    const ttsAfterFirst = fetchCalls.filter((c) => c.url.includes("/text-to-speech/")).length;
    expect(ttsAfterFirst - ttsBefore).toBe(1);

    const samId = (
      (await (await req(env, "/api/me", {}, samToken)).json()) as { id: string }
    ).id;
    const second = await req(
      env,
      "/api/exercises",
      {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          scenario: "university-account-reverification",
          channels: ["email", "voice_call"],
          targetIds: [samId],
        }),
      },
      paulToken,
    );
    expect(second.status).toBe(201);
    const ttsAfterSecond = fetchCalls.filter((c) => c.url.includes("/text-to-speech/")).length;
    expect(ttsAfterSecond).toBe(ttsAfterFirst);

    // Demo reset keeps Paul's cached call audio intact
    await req(env, "/api/demo/reset", {
      method: "POST",
    });
    expect(
      Array.from(kvStore.store.keys()).some((k) => k.startsWith("call-tts-cache/")),
    ).toBe(true);
  });

  it("supports video consent, face sample upload, video call delivery, and avatar deletion", async () => {
    const { env } = createTestEnv();

    const paulJoin = await req(env, "/api/join/UNICREW", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ name: "Paul", email: "paul-video@uni.edu" }),
    });
    const paulAuth = (await paulJoin.json()) as { token: string; groupId: string };

    const samJoin = await req(env, "/api/join/UNICREW", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ name: "Sam", email: "sam-video@uni.edu" }),
    });
    const samAuth = (await samJoin.json()) as { token: string; groupId: string };

    // Sam opts into receiving exercises
    await req(
      env,
      "/api/onboarding/consent",
      {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          groupId: samAuth.groupId,
          exerciseConsent: true,
          voiceConsent: false,
          videoConsent: false,
        }),
      },
      samAuth.token,
    );

    // Paul opts into voice + video consent
    const consentRes = await req(
      env,
      "/api/onboarding/consent",
      {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          groupId: paulAuth.groupId,
          exerciseConsent: true,
          voiceConsent: true,
          videoConsent: true,
        }),
      },
      paulAuth.token,
    );
    expect(consentRes.status).toBe(200);

    // Paul completes voice interview
    const answerForm = new FormData();
    answerForm.append("groupId", paulAuth.groupId);
    answerForm.append("questionIndex", "0");
    answerForm.append("audio", new Blob(["fake-audio"], { type: "audio/mp4" }), "q0.mp4");
    await req(
      env,
      "/api/onboarding/interview/answer",
      { method: "POST", body: answerForm },
      paulAuth.token,
    );
    await req(
      env,
      "/api/onboarding/interview/finish",
      {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ groupId: paulAuth.groupId }),
      },
      paulAuth.token,
    );

    // Paul uploads face video sample
    const avatarForm = new FormData();
    avatarForm.append(
      "photo",
      new Blob([new Uint8Array([255, 216, 255, 224])], { type: "image/jpeg" }),
      "face.jpg",
    );
    const avatarRes = await req(
      env,
      "/api/onboarding/avatar",
      { method: "POST", body: avatarForm },
      paulAuth.token,
    );
    expect(avatarRes.status).toBe(200);
    const avatarJson = (await avatarRes.json()) as {
      hasAvatarClone: boolean;
      avatarCloneStatus: string;
    };
    expect(avatarJson.hasAvatarClone).toBe(true);
    expect(avatarJson.avatarCloneStatus).toBe("ready");

    const practiceRes = await req(env, "/api/practice", {}, paulAuth.token);
    const practiceJson = (await practiceRes.json()) as {
      hasVideoConsent: boolean;
      hasAvatarClone: boolean;
      canUseVideoCall: boolean;
    };
    expect(practiceJson.hasVideoConsent).toBe(true);
    expect(practiceJson.hasAvatarClone).toBe(true);
    expect(practiceJson.canUseVideoCall).toBe(true);

    // Launch video_call exercise targeting Sam
    const samId = ((await (await req(env, "/api/me", {}, samAuth.token)).json()) as { id: string })
      .id;
    const exRes = await req(
      env,
      "/api/exercises",
      {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          scenario: "university-account-reverification",
          channels: ["email", "video_call"],
          targetIds: [samId],
        }),
      },
      paulAuth.token,
    );
    expect(exRes.status).toBe(201);

    // Sam polls pending call and gets video metadata + stream
    const pendingRes = await req(env, "/api/calls/pending", {}, samAuth.token);
    expect(pendingRes.status).toBe(200);
    const pendingJson = (await pendingRes.json()) as {
      call: { id: string; callType: string; hasVideo: boolean; videoUrl: string | null } | null;
    };
    expect(pendingJson.call).not.toBeNull();
    expect(pendingJson.call?.callType).toBe("video");
    expect(pendingJson.call?.hasVideo).toBe(true);
    expect(pendingJson.call?.videoUrl).toBe(`/api/calls/${pendingJson.call?.id}/video`);

    const videoStreamRes = await req(env, pendingJson.call!.videoUrl!, {}, samAuth.token);
    expect(videoStreamRes.status).toBe(200);
    expect(videoStreamRes.headers.get("Content-Type")).toContain("image/jpeg");

    // Paul deletes avatar clone and revokes video consent
    const delRes = await req(env, "/api/avatar", { method: "DELETE" }, paulAuth.token);
    expect(delRes.status).toBe(200);
    const practiceAfter = (await (await req(env, "/api/practice", {}, paulAuth.token)).json()) as {
      hasVideoConsent: boolean;
      hasAvatarClone: boolean;
      canUseVideoCall: boolean;
    };
    expect(practiceAfter.hasVideoConsent).toBe(false);
    expect(practiceAfter.hasAvatarClone).toBe(false);
    expect(practiceAfter.canUseVideoCall).toBe(false);

    // Deleting the face clip downgrades Sam's still-pending call to audio-only
    const pendingAfterDelete = (await (
      await req(env, "/api/calls/pending", {}, samAuth.token)
    ).json()) as { call: { callType: string; hasVideo: boolean } | null };
    expect(pendingAfterDelete.call?.callType).toBe("audio");
    expect(pendingAfterDelete.call?.hasVideo).toBe(false);
  });

  it("video consent endpoint does not disturb exercise or voice consent", async () => {
    const { env } = createTestEnv();
    const join = await req(env, "/api/join/UNICREW", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ name: "Nora", email: "nora-video@uni.edu" }),
    });
    const auth = (await join.json()) as { token: string; groupId: string };

    // Opt into exercise + voice, but NOT video
    await req(
      env,
      "/api/onboarding/consent",
      {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          groupId: auth.groupId,
          exerciseConsent: true,
          voiceConsent: true,
          videoConsent: false,
        }),
      },
      auth.token,
    );

    // Grant video consent on its own
    const vcRes = await req(
      env,
      "/api/consent/video",
      {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ groupId: auth.groupId, videoConsent: true }),
      },
      auth.token,
    );
    expect(vcRes.status).toBe(200);

    // Exercise and voice consent must be untouched
    const me = (await (await req(env, "/api/me", {}, auth.token)).json()) as {
      groups: Array<{ voiceConsent: boolean; videoConsent: boolean; canReceiveExercises?: boolean }>;
    };
    const group = me.groups[0]!;
    expect(group.voiceConsent).toBe(true);
    expect(group.videoConsent).toBe(true);

    // Revoke only video consent; voice stays
    await req(
      env,
      "/api/consent/video",
      {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ groupId: auth.groupId, videoConsent: false }),
      },
      auth.token,
    );
    const me2 = (await (await req(env, "/api/me", {}, auth.token)).json()) as {
      groups: Array<{ voiceConsent: boolean; videoConsent: boolean }>;
    };
    expect(me2.groups[0]!.voiceConsent).toBe(true);
    expect(me2.groups[0]!.videoConsent).toBe(false);
  });

  it("rejects public media requests with a bad signature or no configured secret", async () => {
    const { env } = createTestEnv();
    const bad = await req(env, "/api/media/public?key=some/key.mp4&exp=99999999999999&sig=deadbeef");
    expect(bad.status).toBe(403);

    const { env: noSecretEnv } = createTestEnv({ MEDIA_SIGNING_SECRET: "" });
    const noSecret = await req(
      noSecretEnv,
      "/api/media/public?key=some/key.mp4&exp=99999999999999&sig=deadbeef",
    );
    expect(noSecret.status).toBe(403);
  });

  describe("video calls on top of push delivery", () => {
    afterEach(() => {
      vi.restoreAllMocks();
    });

    async function setup(overrides: Partial<Env> = {}) {
      const ctx = createTestEnv({
        LIPSYNC_PROVIDER: "anam",
        ANAM_API_KEY: "k",
        ANAM_AVATAR_ID: "a",
        ANAM_VOICE_ID: "v",
        ANAM_OWNER_EMAIL: "Launcher@video.example",
        ...overrides,
      });
      const { env } = ctx;
      const post = (path: string, body: unknown, token?: string) =>
        req(env, path, {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify(body),
        }, token);
      const join = async (name: string) =>
        (await (await post("/api/join/UNICREW", {
          name,
          email: `${name.toLowerCase()}@video.example`,
        })).json()) as { token: string; groupId: string };
      const launcher = await join("Launcher");
      const target = await join("Target");
      await post("/api/onboarding/consent", {
        groupId: target.groupId,
        exerciseConsent: true,
        voiceConsent: false,
      }, target.token);
      const form = new FormData();
      form.append("photo", new Blob([new Uint8Array([1, 2, 3])], { type: "image/jpeg" }), "face.jpg");
      await req(env, "/api/onboarding/avatar", { method: "POST", body: form }, launcher.token);
      const me = (await (await req(env, "/api/me", {}, target.token)).json()) as { id: string };
      const launcherMe = (await (await req(env, "/api/me", {}, launcher.token)).json()) as { id: string };
      const setClone = (status: string) =>
        env.DB.prepare(
          "INSERT OR REPLACE INTO voice_clones (id, account_id, provider, voice_id, status, created_at, deleted_at) VALUES ('vc', ?, 'elevenlabs', 'own-voice', ?, 1, NULL)",
        ).bind(launcherMe.id, status).run();
      await setClone("ready");
      const launch = () =>
        post("/api/exercises", {
          groupId: launcher.groupId,
          channels: ["email", "video_call"],
          targetIds: [me.id],
        }, launcher.token);
      const consent = (voiceConsent: boolean, videoConsent: boolean | null) =>
        post("/api/onboarding/consent", {
          groupId: launcher.groupId,
          exerciseConsent: true,
          voiceConsent,
          videoConsent,
        }, launcher.token);
      const pending = async () =>
        ((await (await req(env, "/api/calls/pending", {}, target.token)).json()) as {
          call: { id: string; videoStatus: string; callType: string; deliveryMode: string; hasVideo: boolean } | null;
        }).call;
      return { ...ctx, launcher, target, launch, consent, pending, setClone };
    }

    it("requires voice and face consent, and voice changes keep face consent", async () => {
      const t = await setup();
      expect((await t.launch()).status).toBe(400);
      await t.consent(true, null);
      expect((await t.launch()).status).toBe(400);
      await t.consent(true, true);
      await t.consent(false, null);
      const me = (await (await req(t.env, "/api/me", {}, t.launcher.token)).json()) as {
        groups: Array<{ videoConsent: boolean }>;
      };
      expect(me.groups[0]!.videoConsent).toBe(true);
      expect((await t.launch()).status).toBe(400);
    });

    it("pushes once, after rendering, driven by the launcher's live results", async () => {
      const t = await setup();
      await t.consent(true, true);
      const push = vi.spyOn(pushModule, "sendCallPush").mockResolvedValue(undefined);
      vi.spyOn(videoModule, "createLipSyncJob").mockResolvedValue({ ok: true, jobId: "job", status: "PENDING" });
      const status = vi
        .spyOn(videoModule, "getLipSyncJobStatus")
        .mockResolvedValue({ ok: true, status: "PROCESSING" });
      vi.spyOn(videoModule, "downloadVideoAsset").mockResolvedValue({
        ok: true,
        video: new Uint8Array([9]).buffer,
        contentType: "video/mp4",
      });

      const res = await t.launch();
      expect(res.status).toBe(201);
      const { exerciseId } = (await res.json()) as { exerciseId: string };
      const live = () => req(t.env, `/api/results/${exerciseId}/live`, {}, t.launcher.token);

      await live();
      expect(await t.pending()).toBeNull();
      expect(push).not.toHaveBeenCalled();

      status.mockResolvedValue({ ok: true, status: "COMPLETED", outputUrl: "https://render.example/v.mp4" });
      await Promise.all([live(), live()]);
      expect(push).toHaveBeenCalledTimes(1);
      expect((await t.pending())?.videoStatus).toBe("ready");
      expect((await t.kvStore.list({ prefix: "call-video-cache/" })).keys).toHaveLength(1);

      await req(t.env, "/api/demo/reset", { method: "POST" });
      expect((await t.kvStore.list({ prefix: "call-video-cache/" })).keys).toHaveLength(0);
      expect((await t.kvStore.list({ prefix: "avatar-samples/" })).keys).toHaveLength(0);
    });

    it.each([
      ["lip-sync is off", { LIPSYNC_PROVIDER: "" }, { callType: "video", hasVideo: true, videoStatus: "ready" }],
      ["only a Sync key is set", { LIPSYNC_PROVIDER: "", SYNC_API_KEY: "k" }, { callType: "video", hasVideo: true, videoStatus: "ready" }],
      // Anam can't render: no video from the face photo, just a normal call.
      ["the launcher is not the avatar owner", { ANAM_OWNER_EMAIL: "someone@else.example" }, { callType: "audio", hasVideo: false }],
      ["no avatar owner is configured", { ANAM_OWNER_EMAIL: "" }, { callType: "audio", hasVideo: false }],
    ])("rings at once with the own voice when %s", async (_name, overrides, expected) => {
      const t = await setup(overrides);
      await t.consent(true, true);
      const push = vi.spyOn(pushModule, "sendCallPush").mockResolvedValue(undefined);
      const render = vi.spyOn(videoModule, "createLipSyncJob");
      expect((await t.launch()).status).toBe(201);
      expect(render).not.toHaveBeenCalled();
      expect(push).toHaveBeenCalledTimes(1);
      expect(await t.pending()).toMatchObject(expected);
      const tts = fetchCalls.filter((call) => call.url.includes("/text-to-speech/"));
      expect(tts.length).toBeGreaterThan(0);
      expect(tts.every((call) => call.url.includes("/text-to-speech/own-voice"))).toBe(true);
    });

    it("renders with the launcher's own Anam avatar and holds the call until it is done", async () => {
      let avatarReady = false;
      const anamRequests: string[] = [];
      const baseFetch = globalThis.fetch;
      const json = (body: unknown, status = 200) =>
        new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json" } });
      vi.stubGlobal(
        "fetch",
        vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
          const url = String(input);
          const method = init?.method ?? "GET";
          if (url === "https://api.anam.ai/v1/avatars" && method === "POST") {
            anamRequests.push("create avatar");
            return json({ id: "anam-av-1" }, 201);
          }
          if (url.startsWith("https://api.anam.ai/v1/avatars/anam-av-1")) {
            if (method === "DELETE") {
              anamRequests.push("delete avatar");
              return json({ message: "Avatar deleted successfully" });
            }
            return json({ id: "anam-av-1", videoUrl: avatarReady ? "https://anam.example/p.mp4" : null });
          }
          return baseFetch(input, init);
        }),
      );
      // Nobody owns the shared avatar, so only the per-user avatar can render.
      const t = await setup({ ANAM_OWNER_EMAIL: "" });
      expect(anamRequests).toEqual(["create avatar"]);
      await t.consent(true, true);
      const push = vi.spyOn(pushModule, "sendCallPush").mockResolvedValue(undefined);
      const render = vi
        .spyOn(videoModule, "createLipSyncJob")
        .mockResolvedValue({ ok: true, jobId: "job", status: "PENDING" });
      const status = vi
        .spyOn(videoModule, "getLipSyncJobStatus")
        .mockResolvedValue({ ok: true, status: "PROCESSING" });
      vi.spyOn(videoModule, "downloadVideoAsset").mockResolvedValue({
        ok: true,
        video: new Uint8Array([9]).buffer,
        contentType: "video/mp4",
      });

      expect((await t.launch()).status).toBe(201);
      // Avatar still being built: no render yet, and the call does not ring.
      expect(render).not.toHaveBeenCalled();
      expect(await t.pending()).toBeNull();

      avatarReady = true;
      expect(await t.pending()).toBeNull();
      expect(render).toHaveBeenCalledTimes(1);
      expect(render.mock.calls[0]![1]).toMatchObject({ avatarId: "anam-av-1", voiceId: "v" });
      expect(push).not.toHaveBeenCalled();

      status.mockResolvedValue({ ok: true, status: "COMPLETED", outputUrl: "https://render.example/v.mp4" });
      expect(await t.pending()).toMatchObject({ callType: "video", videoStatus: "ready", videoHasVoice: true });
      expect(push).toHaveBeenCalledTimes(1);

      // Deleting the face also deletes it at Anam.
      await req(t.env, "/api/avatar", { method: "DELETE" }, t.launcher.token);
      expect(anamRequests).toContain("delete avatar");
    });

    it("pre-renders the call to the demo owner and rings it at once on launch", async () => {
      const t = await setup();
      await t.consent(true, true);
      const push = vi.spyOn(pushModule, "sendCallPush").mockResolvedValue(undefined);
      const render = vi
        .spyOn(videoModule, "createLipSyncJob")
        .mockResolvedValue({ ok: true, jobId: "prep-job", status: "PENDING" });
      vi.spyOn(videoModule, "getLipSyncJobStatus").mockResolvedValue({
        ok: true,
        status: "COMPLETED",
        outputUrl: "https://render.example/v.mp4",
      });
      vi.spyOn(videoModule, "downloadVideoAsset").mockResolvedValue({
        ok: true,
        video: new Uint8Array([9]).buffer,
        contentType: "video/mp4",
      });

      // The scheduled job prepares script, audio and video for the demo owner only.
      await refreshPreparedCalls(t.env, null);
      const prepared = await t.env.DB.prepare(
        "SELECT pc.status, pc.video_kv_key, pc.script, a.email FROM prepared_calls pc JOIN accounts a ON a.id = pc.recipient_id",
      ).all<{ status: string; video_kv_key: string | null; script: string; email: string }>();
      expect(prepared.results).toHaveLength(1);
      expect(prepared.results[0]).toMatchObject({ status: "ready", email: "jonashitter@gmail.com" });
      expect(prepared.results[0]!.video_kv_key).toMatch(/^call-video-cache\/prepared-/);
      expect(render).toHaveBeenCalledTimes(1);

      const jonas = await t.env.DB.prepare("SELECT id FROM accounts WHERE email = 'jonashitter@gmail.com'")
        .first<{ id: string }>();
      const res = await req(t.env, "/api/exercises", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ groupId: t.launcher.groupId, channels: ["email", "video_call"], targetIds: [jonas!.id] }),
      }, t.launcher.token);
      expect(res.status).toBe(201);
      // No new render: the prepared video is used and the call rings right away.
      expect(render).toHaveBeenCalledTimes(1);
      expect(push).toHaveBeenCalledTimes(1);
      const call = await t.env.DB.prepare(
        "SELECT script, video_kv_key, video_status FROM calls WHERE recipient_id = ?",
      )
        .bind(jonas!.id)
        .first<{ script: string; video_kv_key: string; video_status: string }>();
      expect(call).toEqual({
        script: prepared.results[0]!.script,
        video_kv_key: prepared.results[0]!.video_kv_key,
        video_status: "ready",
      });

      // Withdrawing the voice deletes the prepared call and its media.
      await req(t.env, "/api/voice", { method: "DELETE" }, t.launcher.token);
      const left = await t.env.DB.prepare("SELECT COUNT(*) AS n FROM prepared_calls").first<{ n: number }>();
      expect(left!.n).toBe(0);
      expect((await t.kvStore.list({ prefix: "call-video-cache/prepared-" })).keys).toHaveLength(0);
      expect((await t.kvStore.list({ prefix: "prepared-call/" })).keys).toHaveLength(0);
    });

    it("prepares nothing without face consent", async () => {
      const t = await setup();
      await t.consent(true, null);
      await refreshPreparedCalls(t.env, null);
      const rows = await t.env.DB.prepare("SELECT COUNT(*) AS n FROM prepared_calls").first<{ n: number }>();
      expect(rows!.n).toBe(0);
    });

    it("rings via the scheduled job even when no phone polls", async () => {
      const t = await setup();
      await t.consent(true, true);
      const push = vi.spyOn(pushModule, "sendCallPush").mockResolvedValue(undefined);
      vi.spyOn(videoModule, "createLipSyncJob").mockResolvedValue({ ok: true, jobId: "job", status: "PENDING" });
      const status = vi
        .spyOn(videoModule, "getLipSyncJobStatus")
        .mockResolvedValue({ ok: true, status: "PROCESSING" });
      vi.spyOn(videoModule, "downloadVideoAsset").mockResolvedValue({
        ok: true,
        video: new Uint8Array([9]).buffer,
        contentType: "video/mp4",
      });
      expect((await t.launch()).status).toBe(201);
      await resolveAllRenderingVideoCalls(t.env, null);
      expect(push).not.toHaveBeenCalled();
      status.mockResolvedValue({ ok: true, status: "COMPLETED", outputUrl: "https://render.example/v.mp4" });
      await resolveAllRenderingVideoCalls(t.env, null);
      expect(push).toHaveBeenCalledTimes(1);
    });

    it("recovers an avatar whose creation outlived the Worker's background time", async () => {
      const t = await setup({ ANAM_OWNER_EMAIL: "" });
      const row = await t.env.DB.prepare(
        "SELECT id FROM avatar_clones WHERE deleted_at IS NULL ORDER BY created_at DESC LIMIT 1",
      ).first<{ id: string }>();
      const claimedAt = Date.now() - 40_000;
      // Claimed, then cut off before the id came back.
      await t.env.DB.prepare(
        "UPDATE avatar_clones SET anam_status = 'creating', anam_avatar_id = NULL, anam_updated_at = ? WHERE id = ?",
      )
        .bind(claimedAt, row!.id)
        .run();
      const baseFetch = globalThis.fetch;
      vi.stubGlobal(
        "fetch",
        vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
          const url = String(input);
          const ok = (body: unknown) => new Response(JSON.stringify(body), { status: 200 });
          if (url.startsWith("https://api.anam.ai/v1/avatars?")) {
            return ok({
              data: [
                { id: "other", displayName: "HYM Someone", createdAt: new Date(claimedAt).toISOString() },
                {
                  id: "anam-recovered",
                  displayName: `HYM Launcher ${row!.id.slice(0, 8)}`,
                  createdAt: new Date(claimedAt + 33_000).toISOString(),
                },
              ],
            });
          }
          if (url.startsWith("https://api.anam.ai/v1/avatars/anam-recovered")) {
            return ok({ id: "anam-recovered", videoUrl: "https://anam.example/p.mp4" });
          }
          return baseFetch(input, init);
        }),
      );
      expect(await ensureAnamAvatar(t.env, null, "Launcher", row!.id)).toEqual({
        status: "ready",
        avatarId: "anam-recovered",
      });
    });

    it("refuses a video call without a ready voice clone", async () => {
      const t = await setup();
      await t.consent(true, true);
      await t.setClone("failed");
      expect((await t.launch()).status).toBe(400);
    });

    it("rings as a normal audio call when rendering fails", async () => {
      const t = await setup();
      await t.consent(true, true);
      const push = vi.spyOn(pushModule, "sendCallPush").mockResolvedValue(undefined);
      vi.spyOn(videoModule, "createLipSyncJob").mockResolvedValue({ ok: true, jobId: "job", status: "PENDING" });
      vi.spyOn(videoModule, "getLipSyncJobStatus").mockResolvedValue({ ok: true, status: "FAILED" });
      await t.launch();
      expect(await t.pending()).toMatchObject({ callType: "audio", hasVideo: false, videoStatus: "failed" });
      expect(push).toHaveBeenCalledTimes(1);
    });

    it("streams realtime video immediately on answer without batch rendering", async () => {
      const t = await setup({
        ANAM_DELIVERY_MODE: "realtime",
        ANAM_IMPORT_VOICES: "1",
      });
      await t.consent(true, true);
      // Mark launcher's Anam avatar + voice ready (simulating completed onboarding)
      await t.env.DB.prepare(
        "UPDATE avatar_clones SET anam_avatar_id = 'av-live-1', anam_status = 'ready' WHERE deleted_at IS NULL",
      ).run();
      await t.env.DB.prepare(
        "UPDATE voice_clones SET anam_voice_id = 'vc-live-1', anam_voice_status = 'ready' WHERE deleted_at IS NULL",
      ).run();

      const baseFetch = globalThis.fetch;
      let sessionTokenCalls = 0;
      let batchVideoCalls = 0;
      vi.stubGlobal(
        "fetch",
        vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
          const url = String(input);
          if (url.includes("api.anam.ai/v1/avatar-videos")) {
            batchVideoCalls += 1;
            return new Response(JSON.stringify({ id: "should-not-run" }), { status: 200 });
          }
          if (url === "https://api.anam.ai/v1/auth/session-token") {
            sessionTokenCalls += 1;
            const body = JSON.parse(String(init?.body ?? "{}")) as {
              personaConfig?: { avatarId?: string; voiceId?: string; llmId?: string };
            };
            expect(body.personaConfig?.avatarId).toBe("av-live-1");
            expect(body.personaConfig?.voiceId).toBe("vc-live-1");
            expect(body.personaConfig?.llmId).toBe("CUSTOMER_CLIENT_V1");
            return new Response(JSON.stringify({ sessionToken: "ephemeral-anam-token-123" }), { status: 200 });
          }
          return baseFetch(input, init);
        }),
      );

      const push = vi.spyOn(pushModule, "sendCallPush").mockResolvedValue(undefined);
      const launched = await t.launch();
      expect(launched.status).toBe(201);
      expect(batchVideoCalls).toBe(0);
      expect(sessionTokenCalls).toBe(0);
      expect(push).toHaveBeenCalledTimes(1);

      const pending = await t.pending();
      expect(pending).toMatchObject({
        callType: "video",
        deliveryMode: "realtime",
        videoStatus: "realtime",
      });
      // Still zero Anam session tokens minted while ringing!
      expect(sessionTokenCalls).toBe(0);

      const answerRes = await req(t.env, `/api/calls/${pending!.id}/answer`, { method: "POST" }, t.target.token);
      expect(answerRes.status).toBe(200);
      const answerJson = (await answerRes.json()) as {
        call: { realtime: { provider: string; sessionToken: string; maxDurationSec: number } | null; audioUrl: string | null };
      };
      expect(sessionTokenCalls).toBe(1);
      expect(answerJson.call.realtime).toEqual({
        provider: "anam",
        sessionToken: "ephemeral-anam-token-123",
        maxDurationSec: 45,
      });
      expect(answerJson.call.audioUrl).toBe(`/api/calls/${pending!.id}/audio`);
    });

    it("falls back to realtime=null on answer when Anam returns 429 or errors", async () => {
      const t = await setup({
        ANAM_DELIVERY_MODE: "realtime",
        ANAM_IMPORT_VOICES: "1",
      });
      await t.consent(true, true);
      await t.env.DB.prepare(
        "UPDATE avatar_clones SET anam_avatar_id = 'av-live-2', anam_status = 'ready' WHERE deleted_at IS NULL",
      ).run();
      await t.env.DB.prepare(
        "UPDATE voice_clones SET anam_voice_id = 'vc-live-2', anam_voice_status = 'ready' WHERE deleted_at IS NULL",
      ).run();

      const baseFetch = globalThis.fetch;
      vi.stubGlobal(
        "fetch",
        vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
          if (String(input) === "https://api.anam.ai/v1/auth/session-token") {
            return new Response(JSON.stringify({ error: "concurrency limit exceeded" }), { status: 429 });
          }
          return baseFetch(input, init);
        }),
      );

      await t.launch();
      const pending = await t.pending();
      const answerRes = await req(t.env, `/api/calls/${pending!.id}/answer`, { method: "POST" }, t.target.token);
      expect(answerRes.status).toBe(200);
      const answerJson = (await answerRes.json()) as { call: { realtime: unknown; audioUrl: string | null } };
      expect(answerJson.call.realtime).toBeNull();
      expect(answerJson.call.audioUrl).toBe(`/api/calls/${pending!.id}/audio`);
    });

    it("mints zero Anam session tokens when a realtime call is declined", async () => {
      const t = await setup({
        ANAM_DELIVERY_MODE: "realtime",
        ANAM_IMPORT_VOICES: "1",
      });
      await t.consent(true, true);
      await t.env.DB.prepare(
        "UPDATE avatar_clones SET anam_avatar_id = 'av-live-3', anam_status = 'ready' WHERE deleted_at IS NULL",
      ).run();
      await t.env.DB.prepare(
        "UPDATE voice_clones SET anam_voice_id = 'vc-live-3', anam_voice_status = 'ready' WHERE deleted_at IS NULL",
      ).run();

      const tokenSpy = vi.spyOn(videoModule, "createAnamSessionToken");
      await t.launch();
      const pending = await t.pending();
      const declineRes = await req(t.env, `/api/calls/${pending!.id}/decline`, { method: "POST" }, t.target.token);
      expect(declineRes.status).toBe(200);
      expect(tokenSpy).not.toHaveBeenCalled();
    });

    it("falls back to immediate audio call when Anam avatar is still creating in realtime mode", async () => {
      const t = await setup({
        ANAM_DELIVERY_MODE: "realtime",
        ANAM_OWNER_EMAIL: "",
      });
      await t.consent(true, true);
      await t.env.DB.prepare(
        "UPDATE avatar_clones SET anam_status = 'creating', anam_avatar_id = 'av-pending', anam_updated_at = ? WHERE deleted_at IS NULL",
      )
        .bind(Date.now())
        .run();

      const baseFetch = globalThis.fetch;
      vi.stubGlobal(
        "fetch",
        vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
          if (String(input).startsWith("https://api.anam.ai/v1/avatars/av-pending")) {
            return new Response(JSON.stringify({ id: "av-pending", videoUrl: null }), { status: 200 });
          }
          return baseFetch(input, init);
        }),
      );

      await t.launch();
      const pending = await t.pending();
      expect(pending).toMatchObject({
        callType: "audio",
        deliveryMode: "audio",
        videoStatus: "none",
      });
    });

    it("createAnamSessionToken handles 400 and network errors cleanly", async () => {
      const t = await setup({ ANAM_DELIVERY_MODE: "realtime" });
      vi.stubGlobal(
        "fetch",
        vi.fn(async () => new Response("bad persona config", { status: 400 })),
      );
      const bad = await videoModule.createAnamSessionToken(t.env, {
        avatarId: "av-1",
        voiceId: "vc-1",
      });
      expect(bad.ok).toBe(false);

      vi.stubGlobal(
        "fetch",
        vi.fn(async () => {
          throw new Error("network timeout");
        }),
      );
      const err = await videoModule.createAnamSessionToken(t.env, {
        avatarId: "av-1",
        voiceId: "vc-1",
      });
      expect(err.ok).toBe(false);
    });
  });
});
