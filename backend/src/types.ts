export interface Env {
  DB: D1Database;
  MEDIA_KV: KVNamespace;
  EMAIL: SendEmail;
  APP_BASE_URL: string;
  EMAIL_FROM_ADDRESS: string;
  EMAIL_FROM_NAME: string;
  LLM_API_URL: string;
  LLM_MODEL: string;
  DEEPSEEK_EMAIL_MODEL?: string;
  DEMO_MODE: string;
  ELEVENLABS_API_KEY?: string;
  LLM_API_KEY?: string;
  DEEPSEEK_API_KEY?: string;
  SYNC_API_KEY?: string;
  MEDIA_SIGNING_SECRET?: string;
  // Lip-sync provider selection and Replicate config (see video.ts).
  LIPSYNC_PROVIDER?: string;
  REPLICATE_API_TOKEN?: string;
  REPLICATE_LIPSYNC_VERSION?: string;
  REPLICATE_VIDEO_FIELD?: string;
  REPLICATE_AUDIO_FIELD?: string;
  // Anam (script-driven avatar videos; no public backend needed).
  ANAM_API_KEY?: string;
  ANAM_AVATAR_ID?: string;
  ANAM_VOICE_ID?: string;
  // Login email of the person the Anam avatar depicts; nobody else may use it.
  ANAM_OWNER_EMAIL?: string;
  // "1" imports each person's ElevenLabs clone into Anam (shares the
  // ElevenLabs key with Anam). Off: renders use the stock ANAM_VOICE_ID.
  ANAM_IMPORT_VOICES?: string;
  // "realtime" streams WebRTC on call answer; "batch" (default) renders MP4s ahead of ringing.
  ANAM_DELIVERY_MODE?: string;
  FCM_SERVICE_ACCOUNT?: string;
}

export interface AccountRow {
  id: string;
  name: string;
  email: string;
  phone: string | null;
  password_hash: string | null;
  is_simulated: number;
  created_at: number;
}

export interface SessionRow {
  token: string;
  account_id: string;
  created_at: number;
}

export interface GroupRow {
  id: string;
  name: string;
  description: string;
  invite_code: string;
  owner_id: string;
  created_at: number;
}

export interface GroupMembershipRow {
  account_id: string;
  group_id: string;
  joined_at: number;
  exercise_consented_at: number | null;
}

export interface VoiceConsentRow {
  id: string;
  account_id: string;
  group_id: string;
  consented_at: number;
  text_version: string;
  revoked_at: number | null;
}

export interface InterviewRow {
  id: string;
  account_id: string;
  group_id: string;
  answers_json: string;
  transcript: string;
  context_json: string;
  created_at: number;
}

export interface VoiceCloneRow {
  id: string;
  account_id: string;
  provider: string;
  voice_id: string;
  status: string;
  created_at: number;
  deleted_at: number | null;
  anam_voice_id?: string | null;
  anam_voice_status?: string;
  anam_updated_at?: number | null;
}

export interface VideoConsentRow {
  id: string;
  account_id: string;
  group_id: string;
  consented_at: number;
  text_version: string;
  revoked_at: number | null;
}

export interface AvatarCloneRow {
  id: string;
  account_id: string;
  provider: string;
  sample_kv_key: string;
  mime_type: string;
  status: string;
  created_at: number;
  deleted_at: number | null;
  anam_avatar_id?: string | null;
  anam_status?: string;
  anam_updated_at?: number | null;
}

export interface ExerciseRow {
  id: string;
  group_id: string;
  launcher_id: string;
  scenario: string;
  channels: string;
  is_test_run: number;
  created_at: number;
}

export type ExerciseOutcome = "pending" | "clicked" | "reported";

export interface ExerciseMessageRow {
  id: string;
  exercise_id: string;
  recipient_id: string;
  token: string;
  report_code: string;
  from_name: string;
  from_address: string;
  subject: string;
  body_json: string;
  red_flags_json: string;
  delivery_status: string;
  outcome: ExerciseOutcome;
  revealed_at: number | null;
  reported_at: number | null;
  simulated_outcome: ExerciseOutcome | null;
  simulated_outcome_at: number | null;
  found_flags_json: string;
}

export type CallStatus = "pending" | "answered" | "declined" | "missed" | "failed";

export type CallType = "audio" | "video";

export type VideoStatus = "none" | "generating" | "ready" | "failed" | "realtime";

export interface CallRow {
  id: string;
  exercise_id: string;
  recipient_id: string;
  caller_name: string;
  script: string;
  audio_r2_key: string | null;
  call_type: CallType;
  video_kv_key: string | null;
  video_job_id: string | null;
  video_status: VideoStatus;
  anam_avatar_id?: string | null;
  anam_voice_id?: string | null;
  status: CallStatus;
  created_at: number;
  answered_at: number | null;
}

export interface InterviewContext {
  threat_context: string;
  trusted_senders: string[];
  recommended_scenario: string;
  recommended_channels: string[];
  summary: string;
  /** What the interviewee said about their group: shared institution, club, topics, tools. */
  group_context?: string;
  /** 2-4 concrete, plausible pretext details drawn from the interview (events, services, deadlines). */
  pretext_details?: string[];
}

export interface InterviewAnswerItem {
  questionIndex: number;
  question: string;
  transcript: string;
  audioR2Key: string | null;
  mimeType: string | null;
  createdAt: number;
}

export interface EmailRegion {
  id: string;
  label: string;
  text: string;
  kind: "sender" | "subject" | "greeting" | "body" | "urgency" | "link" | "footer";
  isRedFlag: boolean;
  targetUrl?: string;
}

export interface EmailBodyStructure {
  fromName: string;
  fromAddress: string;
  subject: string;
  greeting: string;
  paragraphs: string[];
  urgencyText: string;
  ctaLabel: string;
  ctaTargetUrl: string;
  reportCode: string;
  regions: EmailRegion[];
}

export interface RedFlagItem {
  region: string;
  text: string;
  reason: string;
}

export interface DebriefCard {
  title: string;
  trick: string;
  description: string;
}

export interface DebriefQuestion {
  prompt: string;
  options: string[];
  correctIndex: number;
  wrongExplanation: string;
  correctExplanation: string;
}

export interface AuthContext {
  account: AccountRow;
  token: string;
}
