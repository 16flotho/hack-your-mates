import { RESTORED_CHAPTERS } from "./restored-lessons";

export interface LessonQuestion {
  id: string;
  kind: "choice" | "spot";
  prompt: string;
  scene: { sender: string; body: string } | null;
  options: string[];
  answers: number[];
  explanation: string;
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
      "Scammers borrow a university's name and create urgency around a data leak or account notice.",
      "A familiar logo or formal sign-off proves nothing. Always check the sender domain and where the button actually goes.",
    ],
    questions: [
      {
        id: "mod-01-q1",
        kind: "choice",
        prompt:
          "An email claims your university account will be suspended in 24 hours after a data leak. What is the safest next step?",
        scene: {
          sender: "Northbridge IT <it-support@northbridge-univ-verify.com>",
          body: "Your student account will be suspended within 24 hours. Tap Log in to re-verify.",
        },
        options: [
          "Tap Log in right away because it mentions the real data leak.",
          "Visit the official university website yourself or contact IT using a saved number.",
          "Reply with your student password to keep your account active.",
        ],
        answers: [1],
        explanation:
          "Go to the official site yourself or use contact details you already trust. Look-alike domains and deadlines are classic traps.",
      },
      {
        id: "mod-01-q2",
        kind: "choice",
        prompt:
          "True or false: if an email uses your university's name and has zero spelling mistakes, it is safe to log in through its link.",
        scene: null,
        options: ["True", "False"],
        answers: [1],
        explanation:
          "AI tools write flawless emails and copy public branding easily. Always verify the domain and channel.",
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
              "A friend calls and sounds exactly like themselves, nudging you to log into an urgent university email right away. What is your best habit?",
            scene: null,
            options: [
              "Trust the voice and tap the link inside the email.",
              "Visit the university site directly yourself and verify with your friend via a separate channel.",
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
    const completed = params.completedSlugs.has(lesson.slug);
    const locked = lesson.slug === "msn-02-hack-mates" ? !msn02Unlocked : false;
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
