import { firstNameOf } from "./crypto";
import type { InterviewContext } from "./types";

export const DEFAULT_LLM_API_URL =
  "https://llm.hackatum.check24.de/api/v1/proxy/anthropic/auto/v1/messages";
export const DEFAULT_LLM_MODEL = "claude-haiku-5-5";

interface AnthropicMessageResponse {
  content?: Array<{
    type?: string;
    text?: string;
  }>;
}

export interface LlmConfig {
  apiKey?: string;
  apiUrl?: string;
  model?: string;
}

function extractAnthropicText(data: AnthropicMessageResponse | null | undefined): string {
  if (!data?.content || !Array.isArray(data.content)) {
    return "";
  }
  const textBlocks = data.content
    .filter((block) => typeof block?.text === "string")
    .map((block) => block.text ?? "");
  if (textBlocks.length > 0) {
    return textBlocks.join("\n").trim();
  }
  return (data.content[0]?.text ?? "").trim();
}

export function stripMarkdownJsonFences(raw: string): string {
  const trimmed = raw.trim();
  const fenced = /^```(?:json)?\s*\n?([\s\S]*?)\n?```$/i.exec(trimmed);
  if (fenced && fenced[1] !== undefined) {
    return fenced[1].trim();
  }
  return trimmed;
}

async function callAnthropicProxy(
  config: LlmConfig,
  prompt: string,
  maxTokens = 512,
): Promise<string | null> {
  const key = config.apiKey?.trim();
  if (!key) {
    return null;
  }

  const url = config.apiUrl?.trim() || DEFAULT_LLM_API_URL;
  const model = config.model?.trim() || DEFAULT_LLM_MODEL;

  try {
    const response = await fetch(url, {
      method: "POST",
      headers: {
        Authorization: `Bearer ${key}`,
        "anthropic-version": "2023-06-01",
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        model,
        max_tokens: maxTokens,
        messages: [{ role: "user", content: prompt }],
      }),
    });

    if (!response.ok) {
      const detail = await response.text().catch(() => "");
      console.warn(`LLM proxy request failed (${response.status}): ${detail.slice(0, 200)}`);
      return null;
    }

    const data = (await response.json()) as AnthropicMessageResponse;
    const text = extractAnthropicText(data);
    return text || null;
  } catch (err) {
    console.warn("LLM proxy request error:", err);
    return null;
  }
}

export function deterministicInterviewContext(
  transcript: string,
  participantName = "Sam",
): InterviewContext {
  const name = firstNameOf(participantName);
  const lower = transcript.toLowerCase();
  const mentionsUniversity =
    lower.includes("uni") || lower.includes("student") || lower.includes("leak");

  return {
    threat_context: mentionsUniversity ? "university data leak" : "targeted friend-group phishing",
    trusted_senders: mentionsUniversity
      ? ["university", "student office", "friends"]
      : ["friends", "university", "bank"],
    recommended_scenario: "university-account-reverification",
    recommended_channels: ["email", "voice_call"],
    summary: mentionsUniversity
      ? `${name}'s university leaked student data; ${name} wants to prepare friends for university-themed phishing.`
      : `${name} wants to practice spotting urgent emails and voice-cloned calls with their friend group.`,
  };
}

export async function extractInterviewContext(
  config: LlmConfig,
  transcript: string,
  participantName = "Sam",
): Promise<InterviewContext> {
  const fallback = deterministicInterviewContext(transcript, participantName);
  if (!transcript.trim()) {
    return fallback;
  }

  const prompt = [
    "Extract structured security-training context from this onboarding interview transcript.",
    "Respond ONLY with valid JSON (no commentary) having keys:",
    '- "threat_context": short string (e.g. "university data leak")',
    '- "trusted_senders": array of 2-4 short strings',
    '- "recommended_scenario": slug string (prefer "university-account-reverification" if university/student/account context fits)',
    '- "recommended_channels": array from ["email", "voice_call"]',
    '- "summary": concise 1-sentence summary mentioning the participant and their goal',
    '- "group_context": 1 short sentence on what the participant said about their friend group (shared institution, club, course, hobby, services or tools they all use); empty string if nothing was said',
    '- "pretext_details": array of 0-4 short concrete details from the transcript that a realistic phishing pretext for THIS group could reference (e.g. "student portal", "exam registration", "campus Wi-Fi"); never invent facts not implied by the transcript',
    "",
    `Participant first name: ${firstNameOf(participantName)}`,
    `Transcript:\n${transcript.trim()}`,
  ].join("\n");

  const raw = await callAnthropicProxy(config, prompt, 512);
  if (!raw) {
    return fallback;
  }

  try {
    const cleaned = stripMarkdownJsonFences(raw);
    const parsed = JSON.parse(cleaned) as Partial<InterviewContext>;
    const trusted = Array.isArray(parsed.trusted_senders)
      ? parsed.trusted_senders.filter((item): item is string => typeof item === "string" && item.trim().length > 0)
      : fallback.trusted_senders;
    const strList = (v: unknown): string[] =>
      Array.isArray(v)
        ? v.filter((i): i is string => typeof i === "string" && i.trim().length > 0).map((i) => i.trim().slice(0, 80)).slice(0, 4)
        : [];
    const channels = Array.isArray(parsed.recommended_channels)
      ? parsed.recommended_channels.filter((item): item is string => item === "email" || item === "voice_call")
      : fallback.recommended_channels;

    return {
      threat_context:
        typeof parsed.threat_context === "string" && parsed.threat_context.trim()
          ? parsed.threat_context.trim()
          : fallback.threat_context,
      trusted_senders: trusted.length > 0 ? trusted : fallback.trusted_senders,
      recommended_scenario:
        typeof parsed.recommended_scenario === "string" && parsed.recommended_scenario.trim()
          ? parsed.recommended_scenario.trim()
          : fallback.recommended_scenario,
      recommended_channels: channels.length > 0 ? channels : fallback.recommended_channels,
      summary:
        typeof parsed.summary === "string" && parsed.summary.trim()
          ? parsed.summary.trim()
          : fallback.summary,
      group_context:
        typeof parsed.group_context === "string" ? parsed.group_context.trim().slice(0, 200) : "",
      pretext_details: strList(parsed.pretext_details),
    };
  } catch (err) {
    console.warn("Failed to parse LLM interview context JSON:", err);
    return fallback;
  }
}

export interface CallScriptParams {
  launcherName: string;
  targetFirstName: string;
  groupName: string;
  threatContext: string;
}

export function deterministicCallScript(params: CallScriptParams): string {
  const launcher = firstNameOf(params.launcherName);
  const target = firstNameOf(params.targetFirstName);
  return `Hey ${target}, it's ${launcher}. Did you get that email from the uni as well, about re-verifying our accounts? Can you check yours?`;
}

export async function generateCallScript(
  config: LlmConfig,
  params: CallScriptParams,
): Promise<string> {
  const fallback = deterministicCallScript(params);
  const launcher = firstNameOf(params.launcherName);
  const target = firstNameOf(params.targetFirstName);

  const prompt = [
    "Write ONE short, natural, casual spoken phone-call line for a consented phishing-awareness simulation.",
    "Strict requirements:",
    `- Addressed to friend ${target} from ${launcher}`,
    "- Must be at most 25 words total",
    "- Mentions getting the urgent email from the university about re-verifying student accounts",
    "- Output ONLY the spoken line with no quotation marks, no stage directions, and no markdown.",
    `Context: ${params.threatContext} (group: ${params.groupName})`,
  ].join("\n");

  const raw = await callAnthropicProxy(config, prompt, 128);
  if (!raw) {
    return fallback;
  }

  const cleaned = raw.replace(/^["'“”]+|["'“”]+$/g, "").replace(/\s+/g, " ").trim();
  const wordCount = cleaned.split(/\s+/).filter(Boolean).length;
  if (!cleaned || wordCount === 0 || wordCount > 25) {
    return fallback;
  }
  return cleaned;
}

export interface EmailCopyParams {
  scenario: string;
  groupName: string;
  groupDescription: string;
  launcherFirstName: string;
  targetFirstName: string;
  contexts: InterviewContext[];
}

export interface EmailCopy {
  subject: string;
  intro: string;
  urgency: string;
}

/**
 * Tailors the (consented, in-group) simulation email copy to the group using interview context.
 * Returns null on any failure so callers fall back to the static template.
 */
export async function generateEmailCopy(
  config: LlmConfig,
  params: EmailCopyParams,
): Promise<EmailCopy | null> {
  const facts = params.contexts
    .flatMap((c) => [c.threat_context, c.group_context ?? "", ...(c.pretext_details ?? [])])
    .filter((f): f is string => typeof f === "string")
    .map((f) => f.trim())
    .filter(Boolean);
  if (facts.length === 0 && !params.groupDescription.trim()) {
    return null;
  }

  const prompt = [
    "Write the copy for ONE clearly consented phishing-awareness training email (a simulation sent between friends in a training group).",
    "Make it feel specific to this group by weaving in the group facts below, while keeping it a believable but fake phishing pretext with the usual red flags (urgency, request to log in).",
    "Respond ONLY with valid JSON having keys:",
    '- "subject": max 80 chars',
    '- "intro": 1-2 sentences, max 45 words, plain text, no greetings, no links',
    '- "urgency": 1 sentence, max 25 words, with a 24-hour deadline',
    "Do not invent real organisations, do not include URLs, names of real brands, or personal data beyond the facts given.",
    "",
    `Scenario: ${params.scenario}`,
    `Group: ${params.groupName}${params.groupDescription ? ` (${params.groupDescription})` : ""}`,
    `Facts from group members' onboarding interviews:\n- ${facts.join("\n- ") || "none"}`,
  ].join("\n");

  const raw = await callAnthropicProxy(config, prompt, 400);
  if (!raw) {
    return null;
  }
  try {
    const parsed = JSON.parse(stripMarkdownJsonFences(raw)) as Partial<EmailCopy>;
    const subject = typeof parsed.subject === "string" ? parsed.subject.trim() : "";
    const intro = typeof parsed.intro === "string" ? parsed.intro.trim() : "";
    const urgency = typeof parsed.urgency === "string" ? parsed.urgency.trim() : "";
    if (!subject || !intro || !urgency || subject.length > 100 || intro.length > 400 || urgency.length > 200) {
      return null;
    }
    if (/https?:\/\//i.test(subject + intro + urgency)) {
      return null;
    }
    return { subject, intro, urgency };
  } catch {
    return null;
  }
}
