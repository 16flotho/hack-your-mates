import type { Env } from "./types";

const encode = (value: Uint8Array) => btoa(String.fromCharCode(...value))
  .replace(/=/g, "").replace(/\+/g, "-").replace(/\//g, "_");
const jsonPart = (value: unknown) => encode(new TextEncoder().encode(JSON.stringify(value)));

/** Send a short-lived, data-only wakeup. Call details are fetched using the user's session. */
export async function sendCallPush(env: Env, accountId: string, callId: string): Promise<void> {
  if (!env.FCM_SERVICE_ACCOUNT) return;
  const devices = await env.DB.prepare("SELECT token FROM push_devices WHERE account_id = ?")
    .bind(accountId).all<{ token: string }>();
  if (!devices.results.length) return;
  const service = JSON.parse(env.FCM_SERVICE_ACCOUNT) as {
    client_email: string; private_key: string; project_id: string;
  };
  const now = Math.floor(Date.now() / 1000);
  const unsigned = `${jsonPart({ alg: "RS256", typ: "JWT" })}.${jsonPart({
    iss: service.client_email, scope: "https://www.googleapis.com/auth/firebase.messaging",
    aud: "https://oauth2.googleapis.com/token", iat: now, exp: now + 3600,
  })}`;
  const pem = service.private_key.replace(/-----[^-]+-----/g, "").replace(/\s/g, "");
  const key = await crypto.subtle.importKey("pkcs8", Uint8Array.from(atob(pem), c => c.charCodeAt(0)),
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["sign"]);
  const signature = await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, new TextEncoder().encode(unsigned));
  const tokenResponse = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST", headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({ grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer", assertion: `${unsigned}.${encode(new Uint8Array(signature))}` }),
  });
  if (!tokenResponse.ok) throw new Error(`FCM authentication failed (${tokenResponse.status})`);
  const access = await tokenResponse.json() as { access_token: string };
  await Promise.all(devices.results.map(async ({ token }) => {
    const response = await fetch(`https://fcm.googleapis.com/v1/projects/${encodeURIComponent(service.project_id)}/messages:send`, {
      method: "POST", headers: { Authorization: `Bearer ${access.access_token}`, "Content-Type": "application/json" },
      body: JSON.stringify({ message: { token, data: { type: "incoming_call", callId }, android: { priority: "high", ttl: "60s" } } }),
    });
    if (!response.ok) console.error(`FCM delivery failed (${response.status})`);
  }));
}
