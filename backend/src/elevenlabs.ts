export const DEFAULT_STOCK_VOICE_ID = "21m00Tcm4TlvDq8ikWAM"; // Rachel

export interface AudioSampleInput {
  bytes: ArrayBuffer;
  filename: string;
  mimeType: string;
}

export type SpeechSynthesisResult =
  | { ok: true; audio: ArrayBuffer; contentType: string }
  | { ok: false; error: string };

export type TranscriptionResult =
  | { ok: true; text: string }
  | { ok: false; error: string };

export type VoiceCloneResult =
  | { ok: true; voice_id: string }
  | { ok: false; error: string };

export type DeleteVoiceResult = { ok: true } | { ok: false; error: string };

const ELEVENLABS_BASE_URL = "https://api.elevenlabs.io/v1";

export async function synthesizeSpeech(
  apiKey: string | undefined,
  voiceId: string | undefined,
  text: string,
): Promise<SpeechSynthesisResult> {
  const key = apiKey?.trim();
  if (!key) {
    return { ok: false, error: "ELEVENLABS_API_KEY is not configured" };
  }
  const targetVoice = voiceId?.trim() || DEFAULT_STOCK_VOICE_ID;
  const trimmedText = text.trim();
  if (!trimmedText) {
    return { ok: false, error: "TTS text cannot be empty" };
  }

  try {
    const response = await fetch(
      `${ELEVENLABS_BASE_URL}/text-to-speech/${encodeURIComponent(targetVoice)}`,
      {
        method: "POST",
        headers: {
          "xi-api-key": key,
          "Content-Type": "application/json",
          Accept: "audio/mpeg",
        },
        body: JSON.stringify({
          text: trimmedText,
          model_id: "eleven_multilingual_v2",
        }),
      },
    );

    if (!response.ok) {
      const detail = await response.text().catch(() => "");
      return {
        ok: false,
        error: `ElevenLabs TTS failed (${response.status}): ${detail.slice(0, 200)}`,
      };
    }

    const audio = await response.arrayBuffer();
    const contentType = response.headers.get("Content-Type") || "audio/mpeg";
    return { ok: true, audio, contentType };
  } catch (err) {
    return {
      ok: false,
      error: `ElevenLabs TTS request error: ${err instanceof Error ? err.message : String(err)}`,
    };
  }
}

export async function transcribeAudio(
  apiKey: string | undefined,
  audioBytes: ArrayBuffer,
  filename: string,
  mimeType: string,
): Promise<TranscriptionResult> {
  const key = apiKey?.trim();
  if (!key) {
    return { ok: false, error: "ELEVENLABS_API_KEY is not configured" };
  }

  try {
    const form = new FormData();
    form.append("model_id", "scribe_v1");
    form.append(
      "file",
      new Blob([audioBytes], { type: mimeType || "audio/webm" }),
      filename || "answer.webm",
    );

    const response = await fetch(`${ELEVENLABS_BASE_URL}/speech-to-text`, {
      method: "POST",
      headers: {
        "xi-api-key": key,
      },
      body: form,
    });

    if (!response.ok) {
      const detail = await response.text().catch(() => "");
      return {
        ok: false,
        error: `ElevenLabs STT failed (${response.status}): ${detail.slice(0, 200)}`,
      };
    }

    const data = (await response.json()) as { text?: string };
    return { ok: true, text: (data.text ?? "").trim() };
  } catch (err) {
    return {
      ok: false,
      error: `ElevenLabs STT request error: ${err instanceof Error ? err.message : String(err)}`,
    };
  }
}

async function postVoiceClone(
  apiKey: string,
  name: string,
  samples: AudioSampleInput[],
): Promise<VoiceCloneResult & { retryableTooShort?: boolean }> {
  try {
    const form = new FormData();
    form.append("name", name);
    form.append(
      "description",
      "HackYourMates consented practice call voice clone",
    );
    form.append("remove_background_noise", "true");
    for (const sample of samples) {
      form.append(
        "files",
        new Blob([sample.bytes], { type: sample.mimeType || "audio/webm" }),
        sample.filename || "sample.webm",
      );
    }

    const response = await fetch(`${ELEVENLABS_BASE_URL}/voices/add`, {
      method: "POST",
      headers: {
        "xi-api-key": apiKey,
      },
      body: form,
    });

    if (!response.ok) {
      const detail = await response.text().catch(() => "");
      const retryableTooShort =
        response.status === 400 &&
        (detail.includes("audio_too_short") || detail.includes("voice_sample_too_short"));
      return {
        ok: false,
        error: `ElevenLabs voice clone failed (${response.status}): ${detail.slice(0, 200)}`,
        retryableTooShort,
      };
    }

    const data = (await response.json()) as { voice_id?: string };
    if (!data.voice_id) {
      return { ok: false, error: "ElevenLabs response missing voice_id" };
    }
    return { ok: true, voice_id: data.voice_id };
  } catch (err) {
    return {
      ok: false,
      error: `ElevenLabs voice clone error: ${err instanceof Error ? err.message : String(err)}`,
    };
  }
}

export async function createInstantVoiceClone(
  apiKey: string | undefined,
  name: string,
  samples: AudioSampleInput[],
): Promise<VoiceCloneResult> {
  const key = apiKey?.trim();
  if (!key) {
    return { ok: false, error: "ELEVENLABS_API_KEY is not configured" };
  }
  if (samples.length === 0) {
    return { ok: false, error: "At least one audio sample is required to clone voice" };
  }

  const firstAttempt = await postVoiceClone(key, name, samples);
  if (firstAttempt.ok || !firstAttempt.retryableTooShort || samples.length <= 1) {
    return firstAttempt.ok
      ? { ok: true, voice_id: firstAttempt.voice_id }
      : { ok: false, error: firstAttempt.error };
  }

  // ElevenLabs rejects the entire batch if any single sample is < 4.6s; retry with longest sample.
  const longest = [...samples].sort((a, b) => b.bytes.byteLength - a.bytes.byteLength)[0];
  if (!longest) {
    return { ok: false, error: firstAttempt.error };
  }
  const retryAttempt = await postVoiceClone(key, name, [longest]);
  return retryAttempt.ok
    ? { ok: true, voice_id: retryAttempt.voice_id }
    : { ok: false, error: retryAttempt.error };
}

export async function deleteVoice(
  apiKey: string | undefined,
  voiceId: string,
): Promise<DeleteVoiceResult> {
  const key = apiKey?.trim();
  if (!key) {
    return { ok: false, error: "ELEVENLABS_API_KEY is not configured" };
  }
  if (!voiceId.trim()) {
    return { ok: false, error: "voiceId is empty" };
  }

  try {
    const response = await fetch(
      `${ELEVENLABS_BASE_URL}/voices/${encodeURIComponent(voiceId)}`,
      {
        method: "DELETE",
        headers: {
          "xi-api-key": key,
        },
      },
    );
    if (!response.ok && response.status !== 404) {
      const detail = await response.text().catch(() => "");
      return {
        ok: false,
        error: `ElevenLabs delete failed (${response.status}): ${detail.slice(0, 200)}`,
      };
    }
    return { ok: true };
  } catch (err) {
    return {
      ok: false,
      error: `ElevenLabs delete error: ${err instanceof Error ? err.message : String(err)}`,
    };
  }
}
