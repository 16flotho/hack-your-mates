import type {
  DebriefCard,
  DebriefQuestion,
  EmailBodyStructure,
  EmailRegion,
  Env,
  RedFlagItem,
} from "./types";

export interface BuiltExerciseEmail {
  fromName: string;
  fromAddress: string;
  subject: string;
  body: EmailBodyStructure;
  redFlags: RedFlagItem[];
  text: string;
  html: string;
}

export interface SendEmailOutcome {
  status: "sent" | "local_simulated" | "failed";
  messageId?: string;
  error?: string;
}

function escapeHtml(input: string): string {
  return input
    .replaceAll("&", "&amp;")
    .replaceAll("<", "&lt;")
    .replaceAll(">", "&gt;")
    .replaceAll('"', "&quot;")
    .replaceAll("'", "&#39;");
}

export function buildExerciseEmail(params: {
  fromName?: string;
  fromAddress?: string;
  appBaseUrl: string;
  token: string;
  reportCode: string;
  scenario: string;
  /** Optional group-tailored copy that replaces the static subject/intro/urgency. */
  copy?: { subject: string; intro: string; urgency: string } | null;
}): BuiltExerciseEmail {
  const isTuition = params.scenario === "tuition-credit";
  const fromName =
    params.fromName?.trim() ||
    (isTuition ? "Northbridge University Bursar Office" : "Northbridge University IT Services");
  const fromAddress = params.fromAddress?.trim() || "it-support@northbridge-univ-verify.com";
  const baseUrl = params.appBaseUrl.replace(/\/+$/, "");
  const ctaTargetUrl = `${baseUrl}/exercise/${encodeURIComponent(params.token)}`;
  const subject = params.copy?.subject ?? (isTuition
    ? "Action required: claim your university tuition credit"
    : "Action required: re-verify your student account");
  const greeting = "Dear Student,";
  const introParagraph = params.copy?.intro ?? (isTuition
    ? "Following this semester's student fee reconciliation, Northbridge University Bursar Office has queued a tuition credit adjustment for your student record."
    : "Following last week's student directory data incident, Northbridge University IT Services is requiring all students to re-verify their campus portal credentials.");
  const urgencyText = params.copy?.urgency ?? (isTuition
    ? "Your pending tuition credit will expire within 24 hours if your student payout details are not confirmed."
    : "Your student account and email access will be suspended within 24 hours if verification is not completed.");
  const ctaLabel = isTuition ? "Claim tuition credit" : "Log in to re-verify";
  const footerText = `${fromName} · Reference code: ${params.reportCode}`;

  const regions: EmailRegion[] = [
    {
      id: "sender",
      label: "Sender address",
      text: `${fromName} <${fromAddress}>`,
      kind: "sender",
      isRedFlag: true,
    },
    {
      id: "subject",
      label: "Subject",
      text: subject,
      kind: "subject",
      isRedFlag: false,
    },
    {
      id: "greeting",
      label: "Greeting",
      text: greeting,
      kind: "greeting",
      isRedFlag: false,
    },
    {
      id: "body",
      label: "Message body",
      text: introParagraph,
      kind: "body",
      isRedFlag: false,
    },
    {
      id: "urgency",
      label: "Deadline warning",
      text: urgencyText,
      kind: "urgency",
      isRedFlag: true,
    },
    {
      id: "link",
      label: "Login button",
      text: ctaLabel,
      kind: "link",
      isRedFlag: true,
      targetUrl: `https://northbridge-univ-verify.com/login?token=${params.token.slice(0, 10)}`,
    },
    {
      id: "footer",
      label: "Footer",
      text: footerText,
      kind: "footer",
      isRedFlag: false,
    },
  ];

  const redFlags: RedFlagItem[] = [
    {
      region: "sender",
      text: fromAddress,
      reason: "The domain isn't the university's. Anyone can register a look-alike.",
    },
    {
      region: "urgency",
      text: "within 24 hours",
      reason: "Urgency stops you from checking.",
    },
    {
      region: "link",
      text: ctaLabel,
      reason: "The button doesn't go to the university site.",
    },
  ];

  const body: EmailBodyStructure = {
    fromName,
    fromAddress,
    subject,
    greeting,
    paragraphs: [introParagraph],
    urgencyText,
    ctaLabel,
    ctaTargetUrl,
    reportCode: params.reportCode,
    regions,
  };

  const text = [
    `${fromName} <${fromAddress}>`,
    `Subject: ${subject}`,
    "",
    greeting,
    "",
    introParagraph,
    "",
    urgencyText,
    "",
    `${ctaLabel}: ${ctaTargetUrl}`,
    "",
    footerText,
  ].join("\n");

  const html = `<!doctype html>
<html lang="en">
<body style="margin:0;padding:24px;background:#f4f6f5;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;color:#17242b;">
  <div style="max-width:560px;margin:0 auto;background:#ffffff;border:1px solid #d9e1dd;border-radius:14px;padding:28px;">
    <p style="margin:0 0 8px;font-size:12px;color:#5c6c73;text-transform:uppercase;letter-spacing:0.06em;">${escapeHtml(fromName)}</p>
    <h1 style="margin:0 0 18px;font-size:20px;line-height:1.3;color:#17242b;">${escapeHtml(subject)}</h1>
    <p style="margin:0 0 12px;font-size:15px;line-height:1.5;">${escapeHtml(greeting)}</p>
    <p style="margin:0 0 12px;font-size:15px;line-height:1.5;">${escapeHtml(introParagraph)}</p>
    <p style="margin:0 0 22px;font-size:15px;line-height:1.5;font-weight:600;color:#9b2c2c;">${escapeHtml(urgencyText)}</p>
    <p style="margin:0 0 24px;">
      <a href="${escapeHtml(ctaTargetUrl)}" style="display:inline-block;background:#0e5f76;color:#ffffff;text-decoration:none;font-weight:700;padding:12px 22px;border-radius:10px;">${escapeHtml(ctaLabel)}</a>
    </p>
    <hr style="border:none;border-top:1px solid #e6ece9;margin:20px 0;" />
    <p style="margin:0;font-size:12px;color:#5c6c73;">${escapeHtml(footerText)}</p>
  </div>
</body>
</html>`;

  return {
    fromName,
    fromAddress,
    subject,
    body,
    redFlags,
    text,
    html,
  };
}

export function getDebriefContent(launcherName: string): {
  cards: DebriefCard[];
  question: DebriefQuestion;
} {
  return {
    cards: [
      {
        title: "Your university's name and a real incident",
        trick: "Authority",
        description: "It used the leak everyone knows about.",
      },
      {
        title: `${launcherName}'s voice, a message from your friend`,
        trick: "Trust",
        description: "A friend asking is harder to doubt than a stranger.",
      },
      {
        title: '"Within 24 hours"',
        trick: "Urgency",
        description: "Pressure pushes you to tap before verifying the domain.",
      },
    ],
    question: {
      prompt: "A friend calls about an email from the university. What now?",
      options: [
        "Open the link",
        "Visit the university site yourself and ask your friend on a number you know",
      ],
      correctIndex: 1,
      wrongExplanation:
        "Opening the link takes you straight to an unverified look-alike page. Go to the official site directly instead.",
      correctExplanation:
        "Right. Checking the official site yourself and verifying with your friend on a known number beats both fake domains and cloned voices.",
    },
  };
}

export async function sendExerciseEmail(
  env: Env,
  params: {
    to: string;
    email: BuiltExerciseEmail;
  },
): Promise<SendEmailOutcome> {
  try {
    const result = await env.EMAIL.send({
      from: {
        name: params.email.fromName,
        email: params.email.fromAddress,
      },
      to: params.to,
      subject: params.email.subject,
      text: params.email.text,
      html: params.email.html,
    });
    return {
      status: "sent",
      messageId: result?.messageId,
    };
  } catch (err) {
    const message = err instanceof Error ? err.message : String(err);
    console.warn(`EMAIL.send failed for ${params.to}: ${message}`);
    const isLocalOrUnverified =
      env.DEMO_MODE === "1" ||
      message.toLowerCase().includes("local") ||
      message.toLowerCase().includes("unverified") ||
      message.toLowerCase().includes("domain");
    return {
      status: isLocalOrUnverified ? "local_simulated" : "failed",
      error: message,
    };
  }
}
