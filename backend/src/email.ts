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

function buildTumHtml(p: {
  subject: string;
  greeting: string;
  introParagraph: string;
  urgencyText: string;
  ctaLabel: string;
  ctaTargetUrl: string;
  footerText: string;
  logoUrl?: string;
}): string {
  const blue = "#0065BD";
  // Table-based wordmark: email clients strip SVG/CSS-heavy logos, so the TUM block letters are built from a table.
  const logo = `<table role="presentation" cellpadding="0" cellspacing="0" border="0"><tr>
      <td style="background:#ffffff;color:${blue};font-family:Arial Black,Arial,Helvetica,sans-serif;font-weight:900;font-size:26px;letter-spacing:3px;padding:6px 12px;line-height:1;">${p.logoUrl ? `<img src="${escapeHtml(p.logoUrl)}" alt="TUM" width="40" height="40" style="display:block;object-fit:contain;"/>` : "TUM"}</td>
      <td style="padding-left:14px;color:#ffffff;font-family:Arial,Helvetica,sans-serif;font-size:12px;line-height:1.35;">Technische Universit&auml;t M&uuml;nchen<br/><span style="opacity:.85;">IT-Service &amp; Campus Systems</span></td>
    </tr></table>`;
  return `<!doctype html>
<html lang="en">
<body style="margin:0;padding:0;background:#e9eef3;font-family:Arial,Helvetica,sans-serif;color:#1a1a1a;">
  <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" style="background:#e9eef3;padding:24px 0;"><tr><td align="center">
    <table role="presentation" width="600" cellpadding="0" cellspacing="0" border="0" style="max-width:600px;width:100%;background:#ffffff;">
      <tr><td style="background:${blue};padding:18px 28px;">${logo}</td></tr>
      <tr><td style="padding:30px 28px 8px;">
        <h1 style="margin:0 0 18px;font-size:20px;line-height:1.3;color:${blue};font-weight:700;">${escapeHtml(p.subject)}</h1>
        <p style="margin:0 0 14px;font-size:15px;line-height:1.6;">${escapeHtml(p.greeting)}</p>
        <p style="margin:0 0 14px;font-size:15px;line-height:1.6;">${escapeHtml(p.introParagraph)}</p>
        <p style="margin:0 0 24px;font-size:15px;line-height:1.6;font-weight:bold;">${escapeHtml(p.urgencyText)}</p>
        <table role="presentation" cellpadding="0" cellspacing="0" border="0"><tr><td style="background:${blue};">
          <a href="${escapeHtml(p.ctaTargetUrl)}" style="display:inline-block;color:#ffffff;text-decoration:none;font-weight:bold;font-size:15px;padding:12px 26px;">${escapeHtml(p.ctaLabel)}</a>
        </td></tr></table>
        <p style="margin:24px 0 0;font-size:14px;line-height:1.6;">Kind regards,<br/>Your TUM IT-Service Team</p>
      </td></tr>
      <tr><td style="padding:24px 28px 0;"><div style="border-top:3px solid ${blue};"></div></td></tr>
      <tr><td style="padding:14px 28px 26px;font-size:12px;line-height:1.6;color:#666666;">
        Technische Universit&auml;t M&uuml;nchen &middot; Arcisstra&szlig;e 21 &middot; 80333 M&uuml;nchen<br/>
        ${escapeHtml(p.footerText)}<br/>
        <span style="color:#999999;">This is an automated message. Please do not reply.</span>
      </td></tr>
    </table>
  </td></tr></table>
</body>
</html>`;
}

export function buildExerciseEmail(params: {
  fromName?: string;
  fromAddress?: string;
  appBaseUrl: string;
  token: string;
  reportCode: string;
  scenario: string;
  /** Optional copy tailored to the group description; replaces the generic subject/intro/urgency. */
  copy?: { subject: string; intro: string; urgency: string; senderName?: string; logoUrl?: string; accentColor?: string } | null;
  /** Group description, used to pick institutional branding (e.g. TUM). */
  groupDescription?: string;
}): BuiltExerciseEmail {
  const isTum = /\bTUM\b|technical university of munich|technische universit[aä]t m[uü]nchen/i.test(
    params.groupDescription ?? "",
  );
  const isCredit = params.scenario === "tuition-credit";
  const fromName =
    params.copy?.senderName?.trim() ||
    (isTum ? "TUM IT-Service" : "") ||
    params.fromName?.trim() ||
    (isCredit ? "Billing Team" : "IT Services");
  const fromAddress = params.fromAddress?.trim() || "it-support@account-verify-portal.com";
  const baseUrl = params.appBaseUrl.replace(/\/+$/, "");
  const ctaTargetUrl = `${baseUrl}/exercise/${encodeURIComponent(params.token)}`;
  const subject = params.copy?.subject ?? (isCredit
    ? "Action required: claim your pending credit"
    : "Action required: re-verify your account");
  const greeting = "Hello,";
  const introParagraph = params.copy?.intro ?? (isCredit
    ? "Following a recent billing reconciliation, a credit adjustment has been queued for your account."
    : "Following a recent data incident, all users are required to re-verify their login credentials.");
  const urgencyText = params.copy?.urgency ?? (isCredit
    ? "Your pending credit will expire within 24 hours if your payout details are not confirmed."
    : "Your account and email access will be suspended within 24 hours if verification is not completed.");
  const ctaLabel = isCredit ? "Claim credit" : "Log in to re-verify";
  const footerText = `${fromName} · Reference code: ${params.reportCode}`;
  const logoUrl = params.copy?.logoUrl && /^https:\/\/cdn\.deepseek\.com\/site-icons\/[a-z0-9.-]+$/i.test(params.copy.logoUrl) ? params.copy.logoUrl : undefined;
  const accentColor = params.copy?.accentColor && /^#[0-9a-f]{6}$/i.test(params.copy.accentColor) ? params.copy.accentColor : "#0e5f76";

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
      targetUrl: `https://account-verify-portal.com/login?token=${params.token.slice(0, 10)}`,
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
      reason: "The domain isn't the real sender's. Anyone can register a look-alike.",
    },
    {
      region: "urgency",
      text: "within 24 hours",
      reason: "Urgency stops you from checking.",
    },
    {
      region: "link",
      text: ctaLabel,
      reason: "The button doesn't go to the official site.",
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

  const html = isTum
    ? buildTumHtml({ subject, greeting, introParagraph, urgencyText, ctaLabel, ctaTargetUrl, footerText, logoUrl })
    : `<!doctype html>
<html lang="en">
<body style="margin:0;padding:24px;background:#f4f6f5;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;color:#17242b;">
  <div style="max-width:560px;margin:0 auto;background:#ffffff;border:1px solid #d9e1dd;border-radius:14px;padding:28px;">
    ${logoUrl ? `<img src="${escapeHtml(logoUrl)}" alt="${escapeHtml(fromName)}" width="48" height="48" style="display:block;object-fit:contain;margin:0 0 12px;"/>` : ""}
    <p style="margin:0 0 8px;font-size:12px;color:#5c6c73;text-transform:uppercase;letter-spacing:0.06em;">${escapeHtml(fromName)}</p>
    <h1 style="margin:0 0 18px;font-size:20px;line-height:1.3;color:#17242b;">${escapeHtml(subject)}</h1>
    <p style="margin:0 0 12px;font-size:15px;line-height:1.5;">${escapeHtml(greeting)}</p>
    <p style="margin:0 0 12px;font-size:15px;line-height:1.5;">${escapeHtml(introParagraph)}</p>
    <p style="margin:0 0 22px;font-size:15px;line-height:1.5;font-weight:600;color:#9b2c2c;">${escapeHtml(urgencyText)}</p>
    <p style="margin:0 0 24px;">
      <a href="${escapeHtml(ctaTargetUrl)}" style="display:inline-block;background:${accentColor};color:#ffffff;text-decoration:none;font-weight:700;padding:12px 22px;border-radius:10px;">${escapeHtml(ctaLabel)}</a>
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
        title: "A name you trust and a believable reason",
        trick: "Authority",
        description: "It borrowed a familiar sender and a plausible story about your group.",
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
      prompt: "A friend calls about an urgent email you both got. What now?",
      options: [
        "Open the link",
        "Visit the official site yourself and ask your friend on a number you know",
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
