import { RESTORED_CHAPTERS } from "./restored-lessons";

/** Short "learn why" part shown only after a wrong answer: an animated clip plus plain text. */
export interface LessonExplainer {
  title: string;
  /** Clip frames, played in order. `highlight` is a phrase in the question scene to mark on that frame. */
  steps: { caption: string; highlight?: string }[];
  /** Two or three very simple sentences shown under the clip. */
  text: string[];
  /** Optional real video; the app falls back to the animated clip when absent. */
  videoUrl?: string;
}

export interface LessonQuestion {
  id: string;
  /** choice = single choice, spot = multiple choice, text = free-text field, tap = tap phrases in the scene. */
  kind: "choice" | "spot" | "text" | "tap";
  prompt: string;
  scene: { sender: string; body: string } | null;
  /** For kind "tap" these are phrases inside the scene body that can be tapped. */
  options: string[];
  answers: number[];
  explanation: string;
  /** For kind "text": the answer counts as correct if it contains any of these (case-insensitive). */
  acceptedAnswers?: string[];
  placeholder?: string;
  explainer?: LessonExplainer;
}

export interface LessonDefinition {
  slug: string;
  code: string;
  title: string;
  subtitle: string;
  icon: string;
  chapterSlug: string;
  isDemoPath: boolean;
  isMission: boolean;
  content: string[];
  questions: LessonQuestion[];
}

export interface ChapterDefinition {
  slug: string;
  number: number;
  title: string;
  level: string;
  blurb: string;
  lessons: LessonDefinition[];
}

export interface BadgeStatus {
  id: string;
  name: string;
  hint: string;
  earned: boolean;
}

const DEMO_PATH_LESSONS: LessonDefinition[] = [
  {
    slug: "mod-01-spot-phishing",
    code: "MOD 01",
    title: "Spot the phishing email",
    subtitle: "2 quick questions · ~20s",
    icon: "mail",
    chapterSlug: "demo-path",
    isDemoPath: true,
    isMission: false,
    content: [
      "Phishing emails pretend to come from someone you trust: your bank, your uni, a shop.",
      "They want you to click fast. The trick is to slow down and check who really sent it.",
    ],
    questions: [
      {
        id: "mod-01-q1",
        kind: "choice",
        prompt: "Your account will be suspended in 24 hours, says this email. What do you do?",
        scene: {
          sender: "IT Support <it-support@account-verify-portal.com>",
          body: "Your account will be suspended within 24 hours. Tap Log in to re-verify.",
        },
        options: [
          "Tap Log in right away.",
          "Open the official website myself and check there.",
          "Reply with my password.",
        ],
        answers: [1],
        explanation: "Open the real website yourself. Never log in through an urgent email.",
        explainer: {
          title: "Why you should open the site yourself",
          steps: [
            { caption: "This email looks official." },
            { caption: "But look at the sender's address.", highlight: "account-verify-portal.com" },
            { caption: "The deadline is there to rush you.", highlight: "24 hours" },
            { caption: "The button can lead anywhere.", highlight: "Log in" },
            { caption: "Safe move: type the real address yourself." },
          ],
          text: [
            "Anyone can put a trusted name on an email.",
            "The part after the @ shows who really sent it.",
            "If it's urgent, go to the real website yourself, not through the button.",
          ],
        },
      },
      {
        id: "mod-01-q2",
        kind: "spot",
        prompt: "Which of these are red flags? Pick all that apply.",
        scene: {
          sender: "StreamBox Billing <billing@streambox-payments.co>",
          body: "Dear customer,\nYour payment failed. Update your card within 12 hours or your account will be closed.\n[Update payment]",
        },
        options: [
          "The sender domain isn't the company's site",
          "\"Dear customer\" instead of your name",
          "A 12-hour deadline with a threat",
          "The email has a subject line",
        ],
        answers: [0, 1, 2],
        explanation: "Odd domain, generic greeting and a threat with a deadline are all red flags.",
        explainer: {
          title: "Three red flags in one email",
          steps: [
            { caption: "Red flag 1: a domain that isn't the real company.", highlight: "streambox-payments.co" },
            { caption: "Red flag 2: they don't know your name.", highlight: "Dear customer" },
            { caption: "Red flag 3: a short deadline plus a threat.", highlight: "within 12 hours" },
            { caption: "A subject line is normal. Every email has one." },
          ],
          text: [
            "Real companies usually call you by your name.",
            "Pressure + threat = slow down.",
            "Check your account in the real app instead.",
          ],
        },
      },
    ],
  },
  {
    slug: "msn-02-hack-mates",
    code: "MSN 02",
    title: "Hack your mates",
    subtitle: "Launch a tailored simulation on your group",
    icon: "target",
    chapterSlug: "demo-path",
    isDemoPath: true,
    isMission: true,
    content: [
      "Now put what you learned into practice inside your friend group.",
      "Launch a tailored phishing email and voice-cloned call to test who spots the red flags.",
    ],
    questions: [],
  },
];

const DEMO_CHAPTER_DEFINITIONS: ChapterDefinition[] = [
  {
    slug: "spot-the-bait",
    number: 1,
    title: "Spot the bait",
    level: "Beginner",
    blurb: "Urgency, borrowed logos, and links that lead somewhere else.",
    lessons: [
      {
        slug: "text-message-tricks",
        code: "CH 1.1",
        title: "Text message tricks",
        subtitle: "Smishing links and fake family emergencies",
        icon: "chat",
        chapterSlug: "spot-the-bait",
        isDemoPath: false,
        isMission: false,
        content: [
          "Scam texts pretend to be parcel delivery, tolls, banks, or a friend with a new number. They push you to tap a link or reply fast.",
          "Do not tap. Open the real app or website yourself, or contact the person on the number you already have.",
        ],
        questions: [
          {
            id: "tmt-q1",
            kind: "choice",
            prompt:
              "A text says your parcel is held and asks for a 1.99 fee through a link. You are not sure you ordered anything. What now?",
            scene: {
              sender: 'Text message · "DeliverNow"',
              body: "Your parcel is held. Pay 1.99 to release it today: dlvr-pay.example/r",
            },
            options: [
              "Tap the link. It is only 1.99.",
              "Check the courier's real app or website without using the link.",
              "Reply STOP so they remove you.",
            ],
            answers: [1],
            explanation:
              "Small fees are a common way to steal card details. Check orders through the real app or site.",
          },
          {
            id: "tmt-q2",
            kind: "choice",
            prompt:
              'A text from an unknown number says: "Hi Mum, I dropped my phone, this is my new number. Can you pay a bill for me?" What is the best reply?',
            scene: null,
            options: [
              "Send the money and ask questions later.",
              "Call or message your child on their old number before doing anything.",
            ],
            answers: [1],
            explanation:
              "Ignore the new number until you have reached the person on a number you already trust.",
          },
        ],
      },
      {
        slug: "phone-call-pressure",
        code: "CH 1.2",
        title: "Phone call pressure",
        subtitle: "Spoofed caller ID and secrecy tactics",
        icon: "phone",
        chapterSlug: "spot-the-bait",
        isDemoPath: false,
        isMission: false,
        content: [
          "Phone scammers pose as banks, police, tech support, or tax offices. They create fear or urgency so you act before you think.",
          'You can always say: "I will call you back." Hang up and dial the official number yourself.',
        ],
        questions: [
          {
            id: "pcp-q1",
            kind: "choice",
            prompt:
              "A caller says your account is compromised and you must install a remote-help app right now. What should you do?",
            scene: null,
            options: [
              "Install it. They sound professional and know your name.",
              "Hang up and call your bank using the number on your card or official website.",
              "Stay on the line and ask them to prove who they are.",
            ],
            answers: [1],
            explanation:
              "Ending the call and dialing a number you trust takes control back from the caller.",
          },
          {
            id: "pcp-q2",
            kind: "choice",
            prompt:
              'The caller says: "Do not tell the bank staff, they may be involved." What does this tell you?',
            scene: null,
            options: [
              "It is a genuine investigation.",
              "It is a scam tactic to isolate you from people who could stop it.",
            ],
            answers: [1],
            explanation:
              "Secrecy is a classic pressure tactic. Real organizations never forbid you from talking to your own bank.",
          },
        ],
      },
      {
        slug: "qr-code-traps",
        code: "CH 1.3",
        title: "QR code traps",
        subtitle: "Swapped stickers and unreadable links",
        icon: "qr",
        chapterSlug: "spot-the-bait",
        isDemoPath: false,
        isMission: false,
        content: [
          "A QR code is just a link you cannot read. Scammers stick fake codes over real ones on parking meters and posters.",
          "After scanning, check the web address your phone shows before opening it.",
        ],
        questions: [
          {
            id: "qr-q1",
            kind: "choice",
            prompt:
              "You scan a QR code on a parking meter and it opens an unfamiliar website asking for your card details. What should you do?",
            scene: null,
            options: [
              "Enter the details. The code was on the official meter.",
              "Close the page and pay with the official app or at the machine instead.",
              "Share the code with friends so they can use it.",
            ],
            answers: [1],
            explanation:
              "Stickers can be swapped. Use the official app or machine, and tell the operator about the code.",
          },
        ],
      },
    ],
  },
  {
    slug: "lock-your-doors",
    number: 2,
    title: "Lock your doors",
    level: "Beginner",
    blurb: "Passwords and two-step login that keep you safe by default.",
    lessons: [
      {
        slug: "unique-passwords",
        code: "CH 2.1",
        title: "One password per account",
        subtitle: "Stop credential stuffing after data leaks",
        icon: "lock",
        chapterSlug: "lock-your-doors",
        isDemoPath: false,
        isMission: false,
        content: [
          "Attackers take passwords leaked from one website and try them on email, shopping, and banking sites.",
          "A long, unique password for every account means one leak stays one leak.",
        ],
        questions: [
          {
            id: "up-q1",
            kind: "choice",
            prompt:
              "A small forum you used years ago reports a data breach. What should you do?",
            scene: null,
            options: [
              "Nothing. It is just a forum.",
              "Change that password, and change it anywhere else you reused it.",
              "Add a number to the end of the old password and use it everywhere.",
            ],
            answers: [1],
            explanation:
              "Leaked passwords get tried on other sites, so replace every place you reused it with a unique one.",
          },
          {
            id: "up-q2",
            kind: "choice",
            prompt: "Why is your email account the most important one to protect?",
            scene: null,
            options: [
              "It stores your photos.",
              "Password resets for your other accounts are sent there.",
              "It is the oldest account.",
            ],
            answers: [1],
            explanation:
              "Whoever controls your email can reset the password of almost everything else.",
          },
        ],
      },
      {
        slug: "two-factor",
        code: "CH 2.2",
        title: "Turn on two-step login",
        subtitle: "Apps, passkeys, and never reading codes aloud",
        icon: "shield",
        chapterSlug: "lock-your-doors",
        isDemoPath: false,
        isMission: false,
        content: [
          "Two-step login (2FA) asks for a second proof, such as a code from an app or a passkey, in addition to your password.",
          "Never read a login code out to anyone. Real support staff never need it.",
        ],
        questions: [
          {
            id: "2fa-q1",
            kind: "choice",
            prompt:
              "Someone calls claiming to be your bank and asks you to read out the 6-digit code that was just texted to you. What do you do?",
            scene: null,
            options: [
              "Read it out. The bank already knows your account.",
              "Read it out, but only if the caller knows your name.",
              "Hang up and call the number on your bank card. Never share the code.",
            ],
            answers: [2],
            explanation:
              "That code is the key to your account. Hang up and call your bank using a number you already trust.",
          },
        ],
      },
    ],
  },
  {
    slug: "ai-fakes",
    number: 3,
    title: "AI fakes",
    level: "Expert",
    blurb: "Cloned voices and social trust. Verification beats instinct.",
    lessons: [
      {
        slug: "calls-from-friends",
        code: "CH 3.1",
        title: "Calls from friends",
        subtitle: "Defeating voice cloning with a second channel",
        icon: "phone",
        chapterSlug: "ai-fakes",
        isDemoPath: false,
        isMission: false,
        content: [
          "With a few seconds of someone's voice from a video or voicemail, software can produce a convincing copy.",
          "You cannot reliably tell a cloned voice by listening. Agree on a safe word and verify through a second trusted channel before acting.",
        ],
        questions: [
          {
            id: "cff-q1",
            kind: "choice",
            prompt:
              "A friend calls and sounds exactly like themselves, nudging you to act on an urgent email right away. What is your best habit?",
            scene: null,
            options: [
              "Trust the voice and tap the link inside the email.",
              "Visit the official site directly yourself and verify with your friend via a separate channel.",
            ],
            answers: [1],
            explanation:
              "Voice is no longer proof of identity. Checking the official site directly defeats both fake domains and cloned voices.",
          },
        ],
      },
    ],
  },
];

const callsFromFriends = DEMO_CHAPTER_DEFINITIONS
  .flatMap((chapter) => chapter.lessons)
  .find((lesson) => lesson.slug === "calls-from-friends")!;

const CHAPTER_DEFINITIONS: ChapterDefinition[] = RESTORED_CHAPTERS.map((chapter) => {
  if (chapter.slug !== "ai-fakes") return chapter;
  const lessons = [...chapter.lessons];
  lessons.splice(lessons.length - 1, 0, { ...callsFromFriends, code: "CH 4.5" });
  return { ...chapter, lessons };
});

export const ALL_LESSONS: LessonDefinition[] = [
  ...DEMO_PATH_LESSONS,
  ...CHAPTER_DEFINITIONS.flatMap((chapter) => chapter.lessons),
];

export function findLessonBySlug(slug: string): LessonDefinition | undefined {
  return ALL_LESSONS.find((lesson) => lesson.slug === slug);
}

export function buildLearnPayload(params: {
  completedSlugs: Set<string>;
  hasVoiceClone: boolean;
  spottingPoints: number;
  launcherPoints: number;
  hasLaunchedExercise: boolean;
  hasBeenRevealed: boolean;
  interviewSummary: string | null;
}) {
  const mod01Completed = params.completedSlugs.has("mod-01-spot-phishing");
  const msn02Unlocked = mod01Completed;
  const callsFromFriendsUnlocked =
    params.hasBeenRevealed || params.completedSlugs.has("calls-from-friends");

  const demoPath = DEMO_PATH_LESSONS.map((lesson) => {
    const completed = params.completedSlugs.has(lesson.slug) ||
      (lesson.slug === "msn-02-hack-mates" && params.hasLaunchedExercise);
    const locked = lesson.slug === "msn-02-hack-mates" ? !msn02Unlocked && !completed : false;
    return {
      ...lesson,
      kind: lesson.isMission ? "mission" : "lesson",
      status: completed ? "secured" : "not_started",
      lockReason: locked ? "Complete MOD 01 to unlock" : null,
      xpReward: 25,
      completed,
      locked,
      questions: lesson.questions.map((q) => ({
        ...q,
        sceneHeader: q.scene?.sender ?? null,
        sceneBody: q.scene?.body ?? null,
      })),
    };
  });

  const chapters = CHAPTER_DEFINITIONS.map((chapter) => {
    const mappedLessons = chapter.lessons.map((lesson) => {
      const completed = params.completedSlugs.has(lesson.slug);
      const locked =
        lesson.slug === "calls-from-friends" ? !callsFromFriendsUnlocked : false;
      return {
        ...lesson,
        kind: lesson.isMission ? "mission" : "lesson",
        status: completed ? "secured" : "not_started",
        lockReason: locked ? "Complete a debrief to unlock" : null,
        xpReward: 25,
        completed,
        locked,
        questions: lesson.questions.map((q) => ({
          ...q,
          sceneHeader: q.scene?.sender ?? null,
          sceneBody: q.scene?.body ?? null,
        })),
      };
    });
    const chapterSecured = mappedLessons.filter((l) => l.completed).length;
    return {
      slug: chapter.slug,
      number: chapter.number,
      title: chapter.title,
      level: chapter.level,
      blurb: chapter.blurb,
      description: chapter.blurb,
      securedCount: chapterSecured,
      totalCount: mappedLessons.length,
      lessons: mappedLessons,
      modules: mappedLessons,
    };
  });

  const badges = [
    {
      id: "first_module",
      name: "First module",
      title: "First module",
      hint: "Complete MOD 01: Spot the phishing email",
      description: "Complete MOD 01: Spot the phishing email",
      earned: mod01Completed,
    },
    {
      id: "first_spot",
      name: "Careful eye",
      title: "Careful eye",
      hint: "Report a practice attack before clicking it",
      description: "Report a practice attack before clicking it",
      earned: params.spottingPoints > 0,
    },
    {
      id: "first_launch",
      name: "Practice host",
      title: "Practice host",
      hint: "Launch a practice attack with your group",
      description: "Launch a practice attack with your group",
      earned: params.hasLaunchedExercise || params.launcherPoints > 0,
    },
    {
      id: "voice_ready",
      name: "Voice ready",
      title: "Voice ready",
      hint: "Complete voice consent and clone setup",
      description: "Complete voice consent and clone setup",
      earned: params.hasVoiceClone,
    },
  ];

  const allLessonItems = [...demoPath.filter((l) => !l.isMission), ...chapters.flatMap((c) => c.modules)];
  const securedCount = allLessonItems.filter((l) => l.completed).length;
  const totalCount = allLessonItems.length;
  const shieldPercent = totalCount > 0 ? Math.round((securedCount / totalCount) * 100) : 0;
  const badgesCount = badges.filter((b) => b.earned).length;
  const nextModule = demoPath.find((l) => !l.completed && !l.locked) ?? allLessonItems.find((l) => !l.completed && !l.locked);
  const totalXp = (params.spottingPoints + params.launcherPoints) * 10 + params.completedSlugs.size * 25;

  return {
    planSummary: params.interviewSummary,
    xp: totalXp,
    securedCount,
    totalCount,
    shieldPercent,
    badgesCount,
    nextModuleSlug: nextModule?.slug ?? null,
    spottingPoints: params.spottingPoints,
    launcherPoints: params.launcherPoints,
    mod01Completed,
    msn02Unlocked,
    demoPath,
    chapters,
    badges,
  };
}
