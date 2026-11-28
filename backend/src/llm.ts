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
