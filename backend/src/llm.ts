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
  /** The only source of scenario context: what the group creator wrote about the group. */
  groupDescription: string;
}

export function deterministicCallScript(params: CallScriptParams): string {
  const launcher = firstNameOf(params.launcherName);
  const target = firstNameOf(params.targetFirstName);
  return `Hey ${target}, it's ${launcher}. Um... quick one. Did you also get that email about re-verifying your account? They want it done today, apparently. Can you just check yours? Oh, sorry, my bus is here, I've gotta run. Talk later, bye!`;
}

/** Hard cap for the spoken call line, generous enough for fillers and a goodbye. */
const CALL_SCRIPT_MAX_WORDS = 60;

/** Removes ElevenLabs SSML-style break tags so the script can be stored or shown as plain text. */
export function stripSpeechTags(script: string): string {
  return script.replace(/<break[^>]*\/?>/gi, " ").replace(/\s+/g, " ").trim();
}

/**
 * Turns a plain spoken line into TTS input with short natural pauses: a beat before the
 * closing goodbye and a trailing silence so the hang-up never feels abrupt.
 */
export function toSpeechWithPauses(script: string): string {
  const plain = stripSpeechTags(script);
  const sentences = plain.match(/[^.!?]+[.!?]+|[^.!?]+$/g)?.map((s) => s.trim()).filter(Boolean) ?? [plain];
  if (sentences.length < 2) {
    return `${plain} <break time="1.2s" />`;
  }
  const closing = sentences.slice(-2).join(" ");
  const body = sentences.slice(0, -2).join(" ");
  return `${body ? `${body} <break time="0.6s" /> ` : ""}${closing} <break time="1.2s" />`;
}

export async function generateCallScript(
  config: LlmConfig,
  params: CallScriptParams,
): Promise<string> {
  const fallback = deterministicCallScript(params);
  const launcher = firstNameOf(params.launcherName);
  const target = firstNameOf(params.targetFirstName);
  const description = params.groupDescription.trim();

  const prompt = [
    "Write a short, natural, casual phone call monologue for a consented phishing-awareness simulation between friends.",
    "It must sound like a real person on a quick call, not a script: contractions, one or two light fillers (um, uh, like), and an ellipsis (...) for a natural hesitation.",
    "Strict requirements:",
    `- ${launcher} is calling friend ${target}; open casually with the friend's name`,
    `- At most ${CALL_SCRIPT_MAX_WORDS - 10} words total, 4 to 6 short sentences`,
    "- Mentions getting an urgent email asking to re-verify an account or log in, from an organisation that plausibly fits the group description below, and asks the friend to check theirs",
    "- End with a believable everyday excuse to hang up quickly (e.g. train arriving, lecture starting, battery dying, someone at the door) and a short goodbye",
    "- Use ONLY the group name and description below as context; if the description is empty, keep it generic. Never invent other personal facts.",
    "- Output ONLY the spoken words with no quotation marks, no stage directions, no speaker labels, and no markdown.",
    `Group: ${params.groupName}`,
    `Group description: ${description || "(none)"}`,
  ].join("\n");

  const raw = await callAnthropicProxy(config, prompt, 220);
  if (!raw) {
    return fallback;
  }

  const cleaned = stripSpeechTags(raw.replace(/^["'“”]+|["'“”]+$/g, "")).replace(/[*_#]/g, "").trim();
  const wordCount = cleaned.split(/\s+/).filter(Boolean).length;
  if (!cleaned || wordCount === 0 || wordCount > CALL_SCRIPT_MAX_WORDS) {
    return fallback;
  }
  return cleaned;
}

export interface EmailCopyParams {
  scenario: string;
  groupName: string;
  /** The only source of scenario context: what the group creator wrote about the group. */
  groupDescription: string;
}

export interface EmailCopy {
  subject: string;
  intro: string;
  urgency: string;
  senderName: string;
}

/**
 * Tailors the (consented, in-group) simulation email copy using only the group's description.
 * Returns null when there is no description or on any failure, so callers fall back to the generic template.
 */
export async function generateEmailCopy(
  config: LlmConfig,
  params: EmailCopyParams,
): Promise<EmailCopy | null> {
  const description = params.groupDescription.trim();
  if (!description) {
    return null;
  }

  const prompt = [
    "Write the copy for ONE clearly consented phishing-awareness training email (a simulation sent between friends in a training group).",
    "Make it feel specific to this group using ONLY the group name and description below, while keeping it a believable but fake phishing pretext with the usual red flags (urgency, request to log in).",
    "Do not use or invent any other facts about the members.",
    "Respond ONLY with valid JSON having keys:",
    '- "senderName": display name of the fake sending organisation/department that fits the group, max 50 chars',
    '- "subject": max 80 chars',
    '- "intro": 1-2 sentences, max 45 words, plain text, no greetings, no links',
    '- "urgency": 1 sentence, max 25 words, with a 24-hour deadline',
    "Do not include URLs, email addresses, or personal data.",
    "",
    `Scenario: ${params.scenario}`,
    `Group: ${params.groupName}`,
    `Group description: ${description}`,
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
    const senderName = typeof parsed.senderName === "string" ? parsed.senderName.trim() : "";
    if (!subject || !intro || !urgency || subject.length > 100 || intro.length > 400 || urgency.length > 200) {
      return null;
    }
    if (/https?:\/\/|@/i.test(subject + intro + urgency + senderName)) {
      return null;
    }
    return { subject, intro, urgency, senderName: senderName.length <= 60 ? senderName : "" };
  } catch {
    return null;
  }
}
