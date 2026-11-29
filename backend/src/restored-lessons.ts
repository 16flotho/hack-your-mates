// Chapter content restored from the original lesson catalog.
import type { ChapterDefinition } from "./lessons";

export const RESTORED_CHAPTERS: ChapterDefinition[] = [
  {
    "slug": "spot-the-bait",
    "number": 1,
    "title": "Spot the bait",
    "level": "Beginner",
    "blurb": "Urgency, borrowed logos, and links that lead somewhere else.",
    "lessons": [
      {
        "slug": "university-link",
        "code": "CH 1.1",
        "title": "Check an urgent account message",
        "subtitle": "",
        "icon": "mail",
        "chapterSlug": "spot-the-bait",
        "isDemoPath": false,
        "isMission": false,
        "content": [
          "Scammers often borrow the name of an organisation you trust and create urgency around a refund, a payment, or an account notice.",
          "A familiar logo does not prove who sent a message. Check the sender address and the destination of a link before opening it.",
          "When a message asks you to act quickly, go to the organisation's website using a saved address or contact it through a number you already trust."
        ],
        "questions": [
          {
            "id": "university-link-q1",
            "kind": "tap",
            "prompt": "Tap every red flag in this email.",
            "scene": {
              "sender": "Email",
              "body": "From: IT Service Desk <helpdesk@uni-account-help.example>\nSubject: Mailbox full\n\nDear Student,\nyour mailbox is full. Confirm your login within 2 hours or new emails will be deleted.\n[Confirm login]\n\nThanks, IT Service Desk"
            },
            "options": [
              "uni-account-help.example",
              "Dear Student",
              "within 2 hours",
              "Thanks, IT Service Desk"
            ],
            "answers": [
              0,
              1,
              2
            ],
            "explanation": "The odd domain, the generic greeting and the 2-hour deadline are red flags. A friendly sign-off proves nothing.",
            "explainer": {
              "title": "Three red flags, one harmless line",
              "steps": [
                { "caption": "Looks like a normal IT email, right?" },
                { "caption": "Red flag: that's not your uni's real domain.", "highlight": "uni-account-help.example" },
                { "caption": "Red flag: your uni knows your name.", "highlight": "Dear Student" },
                { "caption": "Red flag: a tiny deadline to make you panic.", "highlight": "within 2 hours" },
                { "caption": "The sign-off is harmless. Anyone can write it.", "highlight": "Thanks, IT Service Desk" }
              ],
              "text": [
                "Check the domain after the @ first.",
                "No name + rush = be careful.",
                "When in doubt, open the uni portal yourself."
              ]
            }
          },
          {
            "id": "university-link-q2",
            "kind": "spot",
            "prompt": "Which parts of this email are red flags?",
            "scene": {
              "sender": "Email · billing@account-refund-office.example",
              "body": "Subject: Your refund expires today\nDear Customer,\nYou have 3 hours left to claim your refund: account-refund-claim.example/claim\nBilling Team"
            },
            "options": [
              "It says the offer expires in 3 hours.",
              "It addresses you as \"Dear Customer\".",
              "The link goes to account-refund-claim.example.",
              "It is signed by the Billing Team."
            ],
            "answers": [
              0,
              1,
              2
            ],
            "explanation": "Urgency, a generic greeting, and a link to a look-alike domain are all warning signs. A signature is easy to fake, so it proves nothing."
          },
          {
            "id": "university-link-q3",
            "kind": "choice",
            "prompt": "True or false: if an email shows the correct logo of an organisation you know, it is safe to enter your login.",
            "scene": null,
            "options": [
              "True",
              "False"
            ],
            "answers": [
              1
            ],
            "explanation": "Logos are copied from public websites. Check the address you are really visiting instead."
          }
        ]
      },
      {
        "slug": "text-message-tricks",
        "code": "CH 1.2",
        "title": "Text message tricks",
        "subtitle": "",
        "icon": "chat",
        "chapterSlug": "spot-the-bait",
        "isDemoPath": false,
        "isMission": false,
        "content": [
          "Scam texts (smishing) pretend to be parcel delivery, tolls, banks, or a family member with a new number. They push you to tap a link or reply fast.",
          "Links in texts can be disguised, and the sender name can be faked. A short message with an odd link and a deadline is a warning sign.",
          "Do not tap. Open the real app or website yourself, or contact the person on the number you already have. Report and delete the message."
        ],
        "questions": [
          {
            "id": "text-message-tricks-q1",
            "kind": "choice",
            "prompt": "A text says your parcel is held and asks for a small fee through a link. You are not sure you ordered anything. What now?",
            "scene": {
              "sender": "Text message · \"DeliverNow\"",
              "body": "Your parcel is held. Pay 1.99 to release it today: dlvr-pay.example/r"
            },
            "options": [
              "Tap the link. It is only 1.99.",
              "Check the courier's real app or website, or your order emails, without using the link.",
              "Reply STOP so they remove you."
            ],
            "answers": [
              1
            ],
            "explanation": "Small fees are a common way to steal card details. Check orders through the real app or site."
          },
          {
            "id": "text-message-tricks-q2",
            "kind": "choice",
            "prompt": "A text from an unknown number says: \"Hi Mum, I dropped my phone, this is my new number. Can you pay a bill for me?\" What is the best reply?",
            "scene": null,
            "options": [
              "Send the money and ask questions later.",
              "Call your child on their old number, or message their old number, before doing anything."
            ],
            "answers": [
              1
            ],
            "explanation": "Ignore the new number until you have reached the person on a number you already trust."
          },
          {
            "id": "text-message-tricks-q3",
            "kind": "spot",
            "prompt": "Which of these are signs of a scam text?",
            "scene": null,
            "options": [
              "A link you did not expect",
              "A deadline such as \"today\" or \"final notice\"",
              "A request for a password or one-time code",
              "A message that uses your real name and nothing else odd"
            ],
            "answers": [
              0,
              1,
              2
            ],
            "explanation": "Unexpected links, deadlines, and requests for secrets are the usual pattern. Your name alone proves little, because it is easy to look up."
          }
        ]
      },
      {
        "slug": "phone-call-pressure",
        "code": "CH 1.3",
        "title": "Phone call pressure",
        "subtitle": "",
        "icon": "phone",
        "chapterSlug": "spot-the-bait",
        "isDemoPath": false,
        "isMission": false,
        "content": [
          "Phone scammers pose as banks, police, tech support, or tax offices. They create fear or urgency so you act before you think.",
          "Caller ID can be faked, so a familiar number or name proves nothing. Real organizations do not ask you to move money to a safe account or install remote-access software.",
          "You can always say: \"I will call you back.\" Hang up and dial the official number yourself."
        ],
        "questions": [
          {
            "id": "phone-call-pressure-q1",
            "kind": "choice",
            "prompt": "A caller says your account is compromised and you must install a remote-help app right now. What should you do?",
            "scene": null,
            "options": [
              "Install it. They sound professional and know your name.",
              "Hang up and call your bank using the number on your card or official website.",
              "Stay on the line and ask them to prove who they are."
            ],
            "answers": [
              1
            ],
            "explanation": "Ending the call and dialing a number you trust takes control back from the caller."
          },
          {
            "id": "phone-call-pressure-q2",
            "kind": "choice",
            "prompt": "The caller says: \"Do not tell the bank staff, they may be involved.\" What does this tell you?",
            "scene": null,
            "options": [
              "It is a genuine investigation.",
              "It is a scam tactic to isolate you from people who could stop it."
            ],
            "answers": [
              1
            ],
            "explanation": "Secrecy is a classic pressure tactic. Real organizations never forbid you from talking to your own bank."
          },
          {
            "id": "phone-call-pressure-q3",
            "kind": "spot",
            "prompt": "Which requests should immediately make you hang up?",
            "scene": null,
            "options": [
              "Move money to a \"safe account\"",
              "Install screen-sharing software",
              "Buy gift cards and read out the codes",
              "Confirm you want to receive a statement by post"
            ],
            "answers": [
              0,
              1,
              2
            ],
            "explanation": "Safe-account transfers, remote access, and gift cards are never part of a real security process."
          }
        ]
      },
      {
        "slug": "qr-code-traps",
        "code": "CH 1.4",
        "title": "QR code traps",
        "subtitle": "",
        "icon": "qr",
        "chapterSlug": "spot-the-bait",
        "isDemoPath": false,
        "isMission": false,
        "content": [
          "A QR code is just a link you cannot read. Scammers stick fake codes over real ones on parking meters and posters, or send them in emails.",
          "After scanning, check the address your phone shows before opening it. Be careful if it asks you to log in, pay, or install an app.",
          "For payments and logins, prefer typing the known address or using the official app."
        ],
        "questions": [
          {
            "id": "qr-code-traps-q1",
            "kind": "choice",
            "prompt": "You scan a QR code on a parking meter and it opens an unfamiliar website asking for your card details. What should you do?",
            "scene": null,
            "options": [
              "Enter the details. The code was on the official meter.",
              "Close the page and pay with the official app or at the machine instead.",
              "Share the code with friends so they can use it."
            ],
            "answers": [
              1
            ],
            "explanation": "Stickers can be swapped. Use the official app or machine, and tell the operator about the code."
          },
          {
            "id": "qr-code-traps-q2",
            "kind": "choice",
            "prompt": "Before opening a scanned link you should...",
            "scene": null,
            "options": [
              "Read the web address shown and check it matches the real company.",
              "Open it quickly, then read it.",
              "Only check the logo on the page."
            ],
            "answers": [
              0
            ],
            "explanation": "Read the address first. A page can look right while the address is wrong."
          },
          {
            "id": "qr-code-traps-q3",
            "kind": "spot",
            "prompt": "Which QR codes deserve extra suspicion?",
            "scene": null,
            "options": [
              "One stuck on top of another sticker",
              "One in an unexpected email asking you to log in",
              "One on a menu that opens the restaurant's own site",
              "One on a flyer promising a free prize"
            ],
            "answers": [
              0,
              1,
              3
            ],
            "explanation": "Pasted-over codes, unexpected login requests, and \"free prize\" flyers are common traps."
          }
        ]
      },
      {
        "slug": "spot-the-bait-review",
        "code": "CH 1.5",
        "title": "Chapter review",
        "subtitle": "Chapter review",
        "icon": "flask",
        "chapterSlug": "spot-the-bait",
        "isDemoPath": false,
        "isMission": false,
        "content": [
          "Time to lock it in. These questions repeat key ideas from this chapter. Repetition is how habits stick."
        ],
        "questions": [
          {
            "id": "spot-the-bait-review-q1",
            "kind": "choice",
            "prompt": "True or false: if an email shows the correct logo of an organisation you know, it is safe to enter your login.",
            "scene": null,
            "options": [
              "True",
              "False"
            ],
            "answers": [
              1
            ],
            "explanation": "Logos are copied from public websites. Check the address you are really visiting instead."
          },
          {
            "id": "spot-the-bait-review-q2",
            "kind": "spot",
            "prompt": "Which of these are signs of a scam text?",
            "scene": null,
            "options": [
              "A link you did not expect",
              "A deadline such as \"today\" or \"final notice\"",
              "A request for a password or one-time code",
              "A message that uses your real name and nothing else odd"
            ],
            "answers": [
              0,
              1,
              2
            ],
            "explanation": "Unexpected links, deadlines, and requests for secrets are the usual pattern. Your name alone proves little, because it is easy to look up."
          },
          {
            "id": "spot-the-bait-review-q3",
            "kind": "spot",
            "prompt": "Which requests should immediately make you hang up?",
            "scene": null,
            "options": [
              "Move money to a \"safe account\"",
              "Install screen-sharing software",
              "Buy gift cards and read out the codes",
              "Confirm you want to receive a statement by post"
            ],
            "answers": [
              0,
              1,
              2
            ],
            "explanation": "Safe-account transfers, remote access, and gift cards are never part of a real security process."
          },
          {
            "id": "spot-the-bait-review-q4",
            "kind": "spot",
            "prompt": "Which QR codes deserve extra suspicion?",
            "scene": null,
            "options": [
              "One stuck on top of another sticker",
              "One in an unexpected email asking you to log in",
              "One on a menu that opens the restaurant's own site",
              "One on a flyer promising a free prize"
            ],
            "answers": [
              0,
              1,
              3
            ],
            "explanation": "Pasted-over codes, unexpected login requests, and \"free prize\" flyers are common traps."
          }
        ]
      }
    ]
  },
  {
    "slug": "lock-your-doors",
    "number": 2,
    "title": "Lock your doors",
    "level": "Beginner",
    "blurb": "Passwords, two-step login, networks, and updates that keep you safe by default.",
    "lessons": [
      {
        "slug": "unique-passwords",
        "code": "CH 2.1",
        "title": "One password per account",
        "subtitle": "",
        "icon": "lock",
        "chapterSlug": "lock-your-doors",
        "isDemoPath": false,
        "isMission": false,
        "content": [
          "Attackers take passwords leaked from one website and try them on email, shopping, and banking sites. This is called credential stuffing, and it works because many people reuse passwords.",
          "A long, unique password for every account means one leak stays one leak. A passphrase of four or more random words is strong and easy to remember.",
          "A password manager creates and stores unique passwords for you. Your email account deserves the strongest one, because it can reset all the others."
        ],
        "questions": [
          {
            "id": "unique-passwords-q1",
            "kind": "choice",
            "prompt": "A small forum you used years ago reports a data breach. What should you do?",
            "scene": null,
            "options": [
              "Nothing. It is just a forum.",
              "Change that password, and change it anywhere else you reused it.",
              "Add a number to the end of the old password and use it everywhere."
            ],
            "answers": [
              1
            ],
            "explanation": "Leaked passwords get tried on other sites, so replace every place you reused it with a unique one."
          },
          {
            "id": "unique-passwords-q2",
            "kind": "choice",
            "prompt": "Which password is the strongest choice?",
            "scene": null,
            "options": [
              "Summer2024!",
              "j7#Kp",
              "correct-lantern-orbit-pancake",
              "Your pet's name plus your birth year"
            ],
            "answers": [
              2
            ],
            "explanation": "Length and randomness beat clever substitutions. Four random words are strong and memorable."
          },
          {
            "id": "unique-passwords-q3",
            "kind": "choice",
            "prompt": "Why is your email account the most important one to protect?",
            "scene": null,
            "options": [
              "It stores your photos.",
              "Password resets for your other accounts are sent there.",
              "It is the oldest account."
            ],
            "answers": [
              1
            ],
            "explanation": "Whoever controls your email can reset the password of almost everything else."
          }
        ]
      },
      {
        "slug": "two-factor",
        "code": "CH 2.2",
        "title": "Turn on two-step login",
        "subtitle": "",
        "icon": "shield",
        "chapterSlug": "lock-your-doors",
        "isDemoPath": false,
        "isMission": false,
        "content": [
          "Two-step login (2FA) asks for a second proof, such as a code from an app or a passkey, in addition to your password. A stolen password alone is then not enough.",
          "Prefer an authenticator app or passkey over SMS codes where you can. Start with your email, banking, and social accounts.",
          "Never read a login code out to anyone. Real support staff never need it. A caller asking for the code you just received is trying to log in as you right now."
        ],
        "questions": [
          {
            "id": "two-factor-q1",
            "kind": "choice",
            "prompt": "Someone calls claiming to be your bank and asks you to read out the 6-digit code that was just texted to you. What do you do?",
            "scene": null,
            "options": [
              "Read it out. The bank already knows your account.",
              "Read it out, but only if the caller knows your name.",
              "Hang up and call the number on your bank card. Never share the code."
            ],
            "answers": [
              2
            ],
            "explanation": "That code is the key to your account. Hang up and call your bank using a number you already trust."
          },
          {
            "id": "two-factor-q2",
            "kind": "choice",
            "prompt": "You get a sign-in approval prompt on your phone that you did not trigger. What is right?",
            "scene": null,
            "options": [
              "Approve it to make it stop.",
              "Deny it and change your password right away."
            ],
            "answers": [
              1
            ],
            "explanation": "An unexpected prompt means someone has your password. Deny it and change the password."
          },
          {
            "id": "two-factor-q3",
            "kind": "spot",
            "prompt": "Which second factors are generally stronger?",
            "scene": null,
            "options": [
              "Authenticator app code",
              "Passkey or hardware key",
              "Easy security question like your mother's maiden name",
              "Code sent to a number anyone could port"
            ],
            "answers": [
              0,
              1
            ],
            "explanation": "Apps and passkeys resist interception. Security questions and SMS are weaker."
          }
        ]
      },
      {
        "slug": "public-wifi",
        "code": "CH 2.3",
        "title": "Public Wi-Fi and hotspots",
        "subtitle": "",
        "icon": "flag",
        "chapterSlug": "lock-your-doors",
        "isDemoPath": false,
        "isMission": false,
        "content": [
          "Anyone can set up a hotspot named \"Cafe_Free_WiFi\". If you join a fake one, an attacker may see or alter traffic that is not properly encrypted.",
          "Most sites use HTTPS today, which helps, but fake login pages and prompts to install a certificate or app are still risks.",
          "Avoid sensitive logins on open networks, confirm the exact network name with staff, and use your phone's mobile hotspot or a trusted VPN when in doubt."
        ],
        "questions": [
          {
            "id": "public-wifi-q1",
            "kind": "choice",
            "prompt": "At an airport you need to check your online banking. What is the safest choice?",
            "scene": null,
            "options": [
              "Join the open Wi-Fi with the strongest signal.",
              "Use your mobile data or hotspot, or wait until you are on a trusted network.",
              "Accept the pop-up that asks you to install a security profile for the Wi-Fi."
            ],
            "answers": [
              1
            ],
            "explanation": "Your own mobile connection avoids networks you do not control."
          },
          {
            "id": "public-wifi-q2",
            "kind": "choice",
            "prompt": "Two networks appear: \"CafeGuest\" and \"CafeGuest-Free\". Staff did not mention either. What do you do?",
            "scene": null,
            "options": [
              "Join the one with the better signal.",
              "Ask staff for the exact network name before joining."
            ],
            "answers": [
              1
            ],
            "explanation": "Look-alike names are a classic trap. Confirm with staff."
          },
          {
            "id": "public-wifi-q3",
            "kind": "choice",
            "prompt": "A Wi-Fi login page asks you to install a certificate to continue. You should...",
            "scene": null,
            "options": [
              "Install it, it is probably needed.",
              "Refuse and use another connection."
            ],
            "answers": [
              1
            ],
            "explanation": "Legitimate hotspots do not need you to install certificates. That would let someone read your traffic."
          }
        ]
      },
      {
        "slug": "software-updates",
        "code": "CH 2.4",
        "title": "Updates and fake update pop-ups",
        "subtitle": "",
        "icon": "bolt",
        "chapterSlug": "lock-your-doors",
        "isDemoPath": false,
        "isMission": false,
        "content": [
          "Updates fix security holes that attackers actively use. Turn on automatic updates for your phone, computer, and apps.",
          "Scammers also show fake pop-ups claiming \"Your browser is out of date\" or \"Virus detected\", offering a download. Those downloads are the malware.",
          "Install updates only through the system settings or official app stores, never from a banner on a website."
        ],
        "questions": [
          {
            "id": "software-updates-q1",
            "kind": "choice",
            "prompt": "A website shows a banner: \"Your browser is outdated. Download the update now.\" What is the right move?",
            "scene": null,
            "options": [
              "Download it quickly.",
              "Close the page and check for updates in your browser or system settings.",
              "Click Allow on every prompt until it goes away."
            ],
            "answers": [
              1
            ],
            "explanation": "Real updates come from your system settings or official stores, not website banners."
          },
          {
            "id": "software-updates-q2",
            "kind": "choice",
            "prompt": "Why do automatic updates matter?",
            "scene": null,
            "options": [
              "They make the device faster.",
              "They close security holes attackers already use.",
              "They remove ads."
            ],
            "answers": [
              1
            ],
            "explanation": "Many attacks use known bugs that updates have already fixed."
          },
          {
            "id": "software-updates-q3",
            "kind": "spot",
            "prompt": "Which of these are signs of a fake \"virus alert\"?",
            "scene": null,
            "options": [
              "It appears inside a web page and plays an alarm",
              "It shows a phone number to call",
              "It comes from your operating system's settings app",
              "It says your computer will be locked in 5 minutes"
            ],
            "answers": [
              0,
              1,
              3
            ],
            "explanation": "Fake alerts live in the browser, add a countdown and a phone number. Real alerts come from your system."
          }
        ]
      },
      {
        "slug": "lock-your-doors-review",
        "code": "CH 2.5",
        "title": "Chapter review",
        "subtitle": "Chapter review",
        "icon": "flask",
        "chapterSlug": "lock-your-doors",
        "isDemoPath": false,
        "isMission": false,
        "content": [
          "Time to lock it in. These questions repeat key ideas from this chapter, plus a few refreshers from earlier chapters. Repetition is how habits stick."
        ],
        "questions": [
          {
            "id": "lock-your-doors-review-q1",
            "kind": "choice",
            "prompt": "Why is your email account the most important one to protect?",
            "scene": null,
            "options": [
              "It stores your photos.",
              "Password resets for your other accounts are sent there.",
              "It is the oldest account."
            ],
            "answers": [
              1
            ],
            "explanation": "Whoever controls your email can reset the password of almost everything else."
          },
          {
            "id": "lock-your-doors-review-q2",
            "kind": "spot",
            "prompt": "Which second factors are generally stronger?",
            "scene": null,
            "options": [
              "Authenticator app code",
              "Passkey or hardware key",
              "Easy security question like your mother's maiden name",
              "Code sent to a number anyone could port"
            ],
            "answers": [
              0,
              1
            ],
            "explanation": "Apps and passkeys resist interception. Security questions and SMS are weaker."
          },
          {
            "id": "lock-your-doors-review-q3",
            "kind": "choice",
            "prompt": "A Wi-Fi login page asks you to install a certificate to continue. You should...",
            "scene": null,
            "options": [
              "Install it, it is probably needed.",
              "Refuse and use another connection."
            ],
            "answers": [
              1
            ],
            "explanation": "Legitimate hotspots do not need you to install certificates. That would let someone read your traffic."
          },
          {
            "id": "lock-your-doors-review-q4",
            "kind": "spot",
            "prompt": "Which of these are signs of a fake \"virus alert\"?",
            "scene": null,
            "options": [
              "It appears inside a web page and plays an alarm",
              "It shows a phone number to call",
              "It comes from your operating system's settings app",
              "It says your computer will be locked in 5 minutes"
            ],
            "answers": [
              0,
              1,
              3
            ],
            "explanation": "Fake alerts live in the browser, add a countdown and a phone number. Real alerts come from your system."
          },
          {
            "id": "lock-your-doors-review-q5",
            "kind": "spot",
            "prompt": "Which parts of this email are red flags?",
            "scene": {
              "sender": "Email · billing@account-refund-office.example",
              "body": "Subject: Your refund expires today\nDear Customer,\nYou have 3 hours left to claim your refund: account-refund-claim.example/claim\nBilling Team"
            },
            "options": [
              "It says the offer expires in 3 hours.",
              "It addresses you as \"Dear Customer\".",
              "The link goes to account-refund-claim.example.",
              "It is signed by the Billing Team."
            ],
            "answers": [
              0,
              1,
              2
            ],
            "explanation": "Urgency, a generic greeting, and a link to a look-alike domain are all warning signs. A signature is easy to fake, so it proves nothing."
          },
          {
            "id": "lock-your-doors-review-q6",
            "kind": "choice",
            "prompt": "The caller says: \"Do not tell the bank staff, they may be involved.\" What does this tell you?",
            "scene": null,
            "options": [
              "It is a genuine investigation.",
              "It is a scam tactic to isolate you from people who could stop it."
            ],
            "answers": [
              1
            ],
            "explanation": "Secrecy is a classic pressure tactic. Real organizations never forbid you from talking to your own bank."
          }
        ]
      }
    ]
  },
  {
    "slug": "smarter-scams",
    "number": 3,
    "title": "Smarter scams",
    "level": "Intermediate",
    "blurb": "Fake invoices, fake shops, long cons, and what to do after a mistake.",
    "lessons": [
      {
        "slug": "fake-invoices",
        "code": "CH 3.1",
        "title": "Fake invoices and changed bank details",
        "subtitle": "",
        "icon": "mail",
        "chapterSlug": "smarter-scams",
        "isDemoPath": false,
        "isMission": false,
        "content": [
          "A common trick is an email that looks like it comes from a supplier, landlord, or colleague: \"Our bank details have changed, please pay to the new account.\"",
          "The sender address may differ by a single letter, or a real account may have been hacked. The body sounds normal because it copies a real conversation.",
          "Any change to payment details should be checked by phone, using a number you already had, before money moves."
        ],
        "questions": [
          {
            "id": "fake-invoices-q1",
            "kind": "choice",
            "prompt": "An email from your landlord says their bank details have changed. What should you do?",
            "scene": null,
            "options": [
              "Pay to the new account, since they use the same email thread.",
              "Call your landlord on a number you already have and confirm the change.",
              "Reply to the email asking if it is really them."
            ],
            "answers": [
              1
            ],
            "explanation": "Replying goes back to the scammer. Confirm by phone using a saved number."
          },
          {
            "id": "fake-invoices-q2",
            "kind": "spot",
            "prompt": "Which details suggest the invoice is fake?",
            "scene": {
              "sender": "Email · accounts@renovatlon-services.example",
              "body": "Hello, please note our bank details changed.\nNew IBAN: XX00 0000 0000 0000\nPlease pay today to avoid a late fee."
            },
            "options": [
              "Sender domain is renovatlon-services.example (with an l instead of an i)",
              "The IBAN is different from the last invoice",
              "Payment is requested within 24 hours",
              "The invoice has the supplier's usual logo"
            ],
            "answers": [
              0,
              1,
              2
            ],
            "explanation": "Look-alike domains, new account numbers, and short deadlines are the red flags. A logo can be copied."
          },
          {
            "id": "fake-invoices-q3",
            "kind": "choice",
            "prompt": "You already paid a fake invoice by bank transfer. What is the best first step?",
            "scene": null,
            "options": [
              "Wait a week to see what happens.",
              "Call your bank immediately and ask for the transfer to be recalled."
            ],
            "answers": [
              1
            ],
            "explanation": "Speed matters. Banks can sometimes stop or recall a transfer if you act quickly."
          }
        ]
      },
      {
        "slug": "online-shopping",
        "code": "CH 3.2",
        "title": "Fake shops and marketplace tricks",
        "subtitle": "",
        "icon": "target",
        "chapterSlug": "smarter-scams",
        "isDemoPath": false,
        "isMission": false,
        "content": [
          "Fake online shops advertise famous brands at huge discounts. After you pay, nothing arrives. On marketplaces, buyers or sellers may try to move the chat to another app or ask for unusual payment methods.",
          "Prices that look too good, no real contact details, and payment only by bank transfer or crypto are warning signs.",
          "Use payment methods with buyer protection, check reviews outside the shop itself, and keep the deal inside the marketplace."
        ],
        "questions": [
          {
            "id": "online-shopping-q1",
            "kind": "choice",
            "prompt": "A shop sells a new phone for half the usual price, accepts only bank transfer, and has no postal address. What do you do?",
            "scene": null,
            "options": [
              "Buy it quickly before the deal ends.",
              "Skip it and buy from a retailer you already trust."
            ],
            "answers": [
              1
            ],
            "explanation": "Too-good prices combined with transfer-only payment are the scam pattern."
          },
          {
            "id": "online-shopping-q2",
            "kind": "choice",
            "prompt": "A buyer on a marketplace says: \"Let's finish this on WhatsApp, and I will send you a payment link.\" What should you think?",
            "scene": null,
            "options": [
              "Great, that is convenient.",
              "This is risky. Keep the deal inside the marketplace and never click their link."
            ],
            "answers": [
              1
            ],
            "explanation": "Payment links sent by buyers usually lead to fake pages that steal your card or login."
          },
          {
            "id": "online-shopping-q3",
            "kind": "spot",
            "prompt": "Which payment methods usually give you the most protection?",
            "scene": null,
            "options": [
              "Credit card or an official platform payment",
              "Gift cards",
              "Cryptocurrency",
              "Direct bank transfer to a stranger"
            ],
            "answers": [
              0
            ],
            "explanation": "Cards and official platform payments often allow disputes. Gift cards, crypto, and strangers' transfers are hard to recover."
          }
        ]
      },
      {
        "slug": "investment-and-romance",
        "code": "CH 3.3",
        "title": "Investment and romance scams",
        "subtitle": "",
        "icon": "hook",
        "chapterSlug": "smarter-scams",
        "isDemoPath": false,
        "isMission": false,
        "content": [
          "Some scammers spend weeks building trust through dating apps or messages, then introduce a \"great investment\" or an emergency that needs money.",
          "Investment scams promise guaranteed or very high returns, often with screenshots of profits and a slick app. Early small withdrawals are allowed to build trust before the big loss.",
          "No legitimate investment guarantees profit. Be wary of anyone you have never met in person who asks for money."
        ],
        "questions": [
          {
            "id": "investment-and-romance-q1",
            "kind": "choice",
            "prompt": "Someone you met online three weeks ago, who always has an excuse not to video-call, asks you to help with a medical bill. What is right?",
            "scene": null,
            "options": [
              "Send a small amount to show you care.",
              "Do not send money. Talk to a friend or family member about the situation."
            ],
            "answers": [
              1
            ],
            "explanation": "Never sending money to someone you have not met is the safest rule. An outside opinion often breaks the spell."
          },
          {
            "id": "investment-and-romance-q2",
            "kind": "spot",
            "prompt": "Which promises are red flags in an investment offer?",
            "scene": null,
            "options": [
              "Guaranteed 10% a week",
              "Pressure to deposit before the offer ends",
              "A regulated provider you can look up in an official register",
              "Only trading through an app you were sent by a stranger"
            ],
            "answers": [
              0,
              1,
              3
            ],
            "explanation": "Guaranteed returns, deadlines, and unknown apps are warning signs. Being listed in an official register is something you should check yourself."
          },
          {
            "id": "investment-and-romance-q3",
            "kind": "choice",
            "prompt": "After a small successful withdrawal, the platform asks for a big deposit and a \"tax fee\" to unlock your profits. What is likely happening?",
            "scene": null,
            "options": [
              "A normal fee.",
              "The scam is escalating. Stop paying and report it."
            ],
            "answers": [
              1
            ],
            "explanation": "Making early withdrawals easy and then demanding fees is a standard way to take more money."
          }
        ]
      },
      {
        "slug": "after-the-click",
        "code": "CH 3.4",
        "title": "I clicked. What now?",
        "subtitle": "",
        "icon": "check",
        "chapterSlug": "smarter-scams",
        "isDemoPath": false,
        "isMission": false,
        "content": [
          "Everyone clicks sometimes. What matters is how fast you react. Do not hide it from yourself or others.",
          "If you entered a password, change it right away, on a different device if possible, and change it on any site where you reused it. Turn on two-step login. If you shared card details, call your bank.",
          "If you installed something, disconnect from the internet, run a security scan, and ask for help. Tell your workplace or school IT team early. Reporting quickly protects others too."
        ],
        "questions": [
          {
            "id": "after-the-click-q1",
            "kind": "choice",
            "prompt": "You typed your email password on a page you now suspect was fake. What is the first thing to do?",
            "scene": null,
            "options": [
              "Wait and see if anything happens.",
              "Change the password immediately, and turn on two-step login."
            ],
            "answers": [
              1
            ],
            "explanation": "Speed matters. Change the password and add a second factor before the attacker uses it."
          },
          {
            "id": "after-the-click-q2",
            "kind": "choice",
            "prompt": "You entered your card number on a suspicious shop site. What should you do?",
            "scene": null,
            "options": [
              "Nothing, the card has a limit.",
              "Call your bank to block or replace the card and check recent transactions."
            ],
            "answers": [
              1
            ],
            "explanation": "Contact your bank straight away and check for unauthorized payments."
          },
          {
            "id": "after-the-click-q3",
            "kind": "spot",
            "prompt": "Which of these are good steps after installing something you did not trust?",
            "scene": null,
            "options": [
              "Disconnect from the internet",
              "Run a security scan",
              "Keep using the device normally",
              "Tell IT or someone who can help"
            ],
            "answers": [
              0,
              1,
              3
            ],
            "explanation": "Isolate the device, scan it, and ask for help. Carrying on as normal gives malware time."
          }
        ]
      },
      {
        "slug": "smarter-scams-review",
        "code": "CH 3.5",
        "title": "Chapter review",
        "subtitle": "Chapter review",
        "icon": "flask",
        "chapterSlug": "smarter-scams",
        "isDemoPath": false,
        "isMission": false,
        "content": [
          "Time to lock it in. These questions repeat key ideas from this chapter, plus a few refreshers from earlier chapters. Repetition is how habits stick."
        ],
        "questions": [
          {
            "id": "smarter-scams-review-q1",
            "kind": "choice",
            "prompt": "You already paid a fake invoice by bank transfer. What is the best first step?",
            "scene": null,
            "options": [
              "Wait a week to see what happens.",
              "Call your bank immediately and ask for the transfer to be recalled."
            ],
            "answers": [
              1
            ],
            "explanation": "Speed matters. Banks can sometimes stop or recall a transfer if you act quickly."
          },
          {
            "id": "smarter-scams-review-q2",
            "kind": "spot",
            "prompt": "Which payment methods usually give you the most protection?",
            "scene": null,
            "options": [
              "Credit card or an official platform payment",
              "Gift cards",
              "Cryptocurrency",
              "Direct bank transfer to a stranger"
            ],
            "answers": [
              0
            ],
            "explanation": "Cards and official platform payments often allow disputes. Gift cards, crypto, and strangers' transfers are hard to recover."
          },
          {
            "id": "smarter-scams-review-q3",
            "kind": "choice",
            "prompt": "After a small successful withdrawal, the platform asks for a big deposit and a \"tax fee\" to unlock your profits. What is likely happening?",
            "scene": null,
            "options": [
              "A normal fee.",
              "The scam is escalating. Stop paying and report it."
            ],
            "answers": [
              1
            ],
            "explanation": "Making early withdrawals easy and then demanding fees is a standard way to take more money."
          },
          {
            "id": "smarter-scams-review-q4",
            "kind": "spot",
            "prompt": "Which of these are good steps after installing something you did not trust?",
            "scene": null,
            "options": [
              "Disconnect from the internet",
              "Run a security scan",
              "Keep using the device normally",
              "Tell IT or someone who can help"
            ],
            "answers": [
              0,
              1,
              3
            ],
            "explanation": "Isolate the device, scan it, and ask for help. Carrying on as normal gives malware time."
          },
          {
            "id": "smarter-scams-review-q5",
            "kind": "choice",
            "prompt": "The caller says: \"Do not tell the bank staff, they may be involved.\" What does this tell you?",
            "scene": null,
            "options": [
              "It is a genuine investigation.",
              "It is a scam tactic to isolate you from people who could stop it."
            ],
            "answers": [
              1
            ],
            "explanation": "Secrecy is a classic pressure tactic. Real organizations never forbid you from talking to your own bank."
          },
          {
            "id": "smarter-scams-review-q6",
            "kind": "choice",
            "prompt": "Which password is the strongest choice?",
            "scene": null,
            "options": [
              "Summer2024!",
              "j7#Kp",
              "correct-lantern-orbit-pancake",
              "Your pet's name plus your birth year"
            ],
            "answers": [
              2
            ],
            "explanation": "Length and randomness beat clever substitutions. Four random words are strong and memorable."
          },
          {
            "id": "smarter-scams-review-q7",
            "kind": "choice",
            "prompt": "Two networks appear: \"CafeGuest\" and \"CafeGuest-Free\". Staff did not mention either. What do you do?",
            "scene": null,
            "options": [
              "Join the one with the better signal.",
              "Ask staff for the exact network name before joining."
            ],
            "answers": [
              1
            ],
            "explanation": "Look-alike names are a classic trap. Confirm with staff."
          }
        ]
      }
    ]
  },
  {
    "slug": "ai-fakes",
    "number": 4,
    "title": "AI fakes",
    "level": "Expert",
    "blurb": "Perfect writing, cloned voices, and deepfake faces. Verification beats instinct.",
    "lessons": [
      {
        "slug": "ai-written-scams",
        "code": "CH 4.1",
        "title": "AI-written scams look perfect",
        "subtitle": "",
        "icon": "chat",
        "chapterSlug": "ai-fakes",
        "isDemoPath": false,
        "isMission": false,
        "content": [
          "Old advice said to look for spelling mistakes. AI tools now write fluent, personal messages in any language, so perfect grammar proves nothing.",
          "Scammers can also use public information about you, such as your employer or a recent trip, to make a message feel personal.",
          "Focus on what is asked, not how it is written: a link you did not expect, money, secrets, urgency, or a change of channel. Verify through a channel you already trust."
        ],
        "questions": [
          {
            "id": "ai-written-scams-q1",
            "kind": "choice",
            "prompt": "An email is perfectly written, mentions your recent conference, and asks you to open a shared document by logging in. What is your best check?",
            "scene": {
              "sender": "Email · alex.m@conf-follow-up.example",
              "body": "Great meeting you at the summit last week! I put our notes in a shared doc, sign in here to view: docs-share.example/notes"
            },
            "options": [
              "The writing is perfect, so it is real.",
              "Open the shared document by going to the service directly or by asking the person through another channel."
            ],
            "answers": [
              1
            ],
            "explanation": "Fluency is no longer a signal. Verify through a separate channel and avoid logging in through emailed links."
          },
          {
            "id": "ai-written-scams-q2",
            "kind": "spot",
            "prompt": "Which old rules are now unreliable?",
            "scene": null,
            "options": [
              "Scam messages always have spelling mistakes",
              "Scam messages never know personal details",
              "Unexpected requests for money deserve extra care",
              "A message in your own language must be local"
            ],
            "answers": [
              0,
              1,
              3
            ],
            "explanation": "AI writes flawlessly and scammers research you. The rule about unexpected money requests still holds."
          },
          {
            "id": "ai-written-scams-q3",
            "kind": "choice",
            "prompt": "What is the best habit against any well-written scam?",
            "scene": null,
            "options": [
              "Trust your gut feeling about the writing.",
              "Verify the request through a channel you already trust before acting."
            ],
            "answers": [
              1
            ],
            "explanation": "Verification beats judging style. The channel check works even when the message is perfect."
          }
        ]
      },
      {
        "slug": "voice-cloning",
        "code": "CH 4.2",
        "title": "Voice cloning calls",
        "subtitle": "",
        "icon": "phone",
        "chapterSlug": "ai-fakes",
        "isDemoPath": false,
        "isMission": false,
        "content": [
          "With a few seconds of someone's voice from a video or voicemail, software can now produce a convincing copy. Scammers use it for calls like \"Mum, I am in trouble, send money now\" or a boss asking for an urgent transfer.",
          "You cannot reliably tell a cloned voice by listening. Do not trust sound quality, accent, or even a familiar way of speaking. Pressure, secrecy, and unusual payment methods are the real clues.",
          "Agree on a family or team safe word that is never posted online. When a call asks for money or secrets, hang up and call the person back on their saved number, or ask something only they would know."
        ],
        "questions": [
          {
            "id": "voice-cloning-q1",
            "kind": "choice",
            "prompt": "You get a call in your sister's voice. She is crying, says she has been in an accident and needs money sent right away, and asks you not to tell anyone. What should you do?",
            "scene": null,
            "options": [
              "Send the money first. It sounds exactly like her.",
              "Hang up, call her back on her saved number or reach her through another family member, and ask for the safe word.",
              "Keep the caller on the line and ask them to describe what happened."
            ],
            "answers": [
              1
            ],
            "explanation": "A voice can be copied, but a callback to the saved number or a pre-agreed safe word cannot be faked easily."
          },
          {
            "id": "voice-cloning-q2",
            "kind": "spot",
            "prompt": "Where could a scammer get enough audio to clone your voice?",
            "scene": null,
            "options": [
              "Public videos and social media",
              "A voicemail greeting",
              "A short call where you answer questions",
              "Only from a professional recording studio"
            ],
            "answers": [
              0,
              1,
              2
            ],
            "explanation": "A few seconds from any public clip, voicemail, or call can be enough."
          },
          {
            "id": "voice-cloning-q3",
            "kind": "choice",
            "prompt": "A \"colleague\" calls and asks for an urgent payment, but the voice and speech style sound exactly right. How do you handle it?",
            "scene": null,
            "options": [
              "Trust the voice, it is clearly them.",
              "Follow the normal approval process and confirm through a channel you already trust."
            ],
            "answers": [
              1
            ],
            "explanation": "Voice is no proof of identity anymore. Use the standard process."
          }
        ]
      },
      {
        "slug": "face-cloning",
        "code": "CH 4.3",
        "title": "Face cloning and deepfake video",
        "subtitle": "",
        "icon": "eye",
        "chapterSlug": "ai-fakes",
        "isDemoPath": false,
        "isMission": false,
        "content": [
          "Deepfake tools can swap or generate a face in real time on a video call, or create a fake video of someone you know. Scammers use them for fake investment endorsements, romance scams, and \"your manager\" requests for payments.",
          "Glitches around the mouth, hairline, glasses, or when the person turns their head can be hints, but good fakes have none. Do not rely on spotting flaws. Judge the request: money, gift cards, crypto, or secrecy are red flags.",
          "Verify through a second channel you already trust, ask for an unplanned action such as holding a hand in front of the face, and be cautious about public photos that make you easy to copy. Pay only through normal, approved processes."
        ],
        "questions": [
          {
            "id": "face-cloning-q1",
            "kind": "choice",
            "prompt": "On a video call, your manager's face asks you to urgently wire money to a new supplier and keep it quiet. The video looks perfect. What is the best response?",
            "scene": null,
            "options": [
              "Do it. Seeing their face is proof enough.",
              "Pause and confirm through another channel, such as a call to their known number, and follow the normal payment approval process.",
              "Ask them to turn the camera off and on again."
            ],
            "answers": [
              1
            ],
            "explanation": "Video can be faked, so verify the request through a second channel and your normal approval process."
          },
          {
            "id": "face-cloning-q2",
            "kind": "choice",
            "prompt": "A celebrity video promotes a get-rich-quick app. It looks real. What should you think?",
            "scene": null,
            "options": [
              "If it is a famous person, it is safe.",
              "It could be a deepfake. Check the official channels of the person and the company before acting."
            ],
            "answers": [
              1
            ],
            "explanation": "Fake celebrity endorsements are a common bait. Check official accounts and regulators."
          },
          {
            "id": "face-cloning-q3",
            "kind": "spot",
            "prompt": "Which habits reduce the risk of being cloned or fooled?",
            "scene": null,
            "options": [
              "Limit who can see your public photos and videos",
              "Use a safe word with close family",
              "Trust video calls as proof of identity",
              "Check urgent payment requests through a second channel"
            ],
            "answers": [
              0,
              1,
              3
            ],
            "explanation": "Share less, agree on a safe word, and verify payment requests. Video alone is no longer proof."
          }
        ]
      },
      {
        "slug": "safe-word-habits",
        "code": "CH 4.4",
        "title": "Build your verification routine",
        "subtitle": "",
        "icon": "users",
        "chapterSlug": "ai-fakes",
        "isDemoPath": false,
        "isMission": false,
        "content": [
          "Because voices, faces, and writing can all be faked, the strongest defense is a routine, not a feeling. Decide in advance how you will verify, so you do not have to think under pressure.",
          "Agree on a safe word with family and close colleagues. Keep a short list of numbers you trust. For money, use a two-person approval, even at home: \"I will call you back.\"",
          "A good routine is boring. Pause, verify through a second channel, then act. Scammers hate pauses."
        ],
        "questions": [
          {
            "id": "safe-word-habits-q1",
            "kind": "choice",
            "prompt": "A safe word works best when...",
            "scene": null,
            "options": [
              "It is posted in your family group chat.",
              "It is only known to the people involved and never shared online.",
              "It is your pet's name."
            ],
            "answers": [
              1
            ],
            "explanation": "A secret that is public is no secret. Keep it offline and unguessable."
          },
          {
            "id": "safe-word-habits-q2",
            "kind": "choice",
            "prompt": "What is the core of a good verification routine?",
            "scene": null,
            "options": [
              "Pause, then confirm via a second, trusted channel before acting",
              "Act quickly so you do not annoy the person",
              "Trust whoever sounds most confident"
            ],
            "answers": [
              0
            ],
            "explanation": "Pause and verify through another channel. It defeats every clone, fake, and spoof."
          },
          {
            "id": "safe-word-habits-q3",
            "kind": "spot",
            "prompt": "Which of these are good verification channels?",
            "scene": null,
            "options": [
              "A number you already had saved",
              "The official app or website you open yourself",
              "The phone number given in the suspicious message",
              "Asking a family member who can reach the person"
            ],
            "answers": [
              0,
              1,
              3
            ],
            "explanation": "Use channels you already trust and control. Details supplied in the message are not trustworthy."
          }
        ]
      },
      {
        "slug": "ai-fakes-review",
        "code": "CH 4.5",
        "title": "Chapter review",
        "subtitle": "Chapter review",
        "icon": "flask",
        "chapterSlug": "ai-fakes",
        "isDemoPath": false,
        "isMission": false,
        "content": [
          "Time to lock it in. These questions repeat key ideas from this chapter, plus a few refreshers from earlier chapters. Repetition is how habits stick."
        ],
        "questions": [
          {
            "id": "ai-fakes-review-q1",
            "kind": "choice",
            "prompt": "What is the best habit against any well-written scam?",
            "scene": null,
            "options": [
              "Trust your gut feeling about the writing.",
              "Verify the request through a channel you already trust before acting."
            ],
            "answers": [
              1
            ],
            "explanation": "Verification beats judging style. The channel check works even when the message is perfect."
          },
          {
            "id": "ai-fakes-review-q2",
            "kind": "choice",
            "prompt": "A \"colleague\" calls and asks for an urgent payment, but the voice and speech style sound exactly right. How do you handle it?",
            "scene": null,
            "options": [
              "Trust the voice, it is clearly them.",
              "Follow the normal approval process and confirm through a channel you already trust."
            ],
            "answers": [
              1
            ],
            "explanation": "Voice is no proof of identity anymore. Use the standard process."
          },
          {
            "id": "ai-fakes-review-q3",
            "kind": "spot",
            "prompt": "Which habits reduce the risk of being cloned or fooled?",
            "scene": null,
            "options": [
              "Limit who can see your public photos and videos",
              "Use a safe word with close family",
              "Trust video calls as proof of identity",
              "Check urgent payment requests through a second channel"
            ],
            "answers": [
              0,
              1,
              3
            ],
            "explanation": "Share less, agree on a safe word, and verify payment requests. Video alone is no longer proof."
          },
          {
            "id": "ai-fakes-review-q4",
            "kind": "spot",
            "prompt": "Which of these are good verification channels?",
            "scene": null,
            "options": [
              "A number you already had saved",
              "The official app or website you open yourself",
              "The phone number given in the suspicious message",
              "Asking a family member who can reach the person"
            ],
            "answers": [
              0,
              1,
              3
            ],
            "explanation": "Use channels you already trust and control. Details supplied in the message are not trustworthy."
          },
          {
            "id": "ai-fakes-review-q5",
            "kind": "choice",
            "prompt": "Two networks appear: \"CafeGuest\" and \"CafeGuest-Free\". Staff did not mention either. What do you do?",
            "scene": null,
            "options": [
              "Join the one with the better signal.",
              "Ask staff for the exact network name before joining."
            ],
            "answers": [
              1
            ],
            "explanation": "Look-alike names are a classic trap. Confirm with staff."
          },
          {
            "id": "ai-fakes-review-q6",
            "kind": "spot",
            "prompt": "Which details suggest the invoice is fake?",
            "scene": {
              "sender": "Email · accounts@renovatlon-services.example",
              "body": "Hello, please note our bank details changed.\nNew IBAN: XX00 0000 0000 0000\nPlease pay today to avoid a late fee."
            },
            "options": [
              "Sender domain is renovatlon-services.example (with an l instead of an i)",
              "The IBAN is different from the last invoice",
              "Payment is requested within 24 hours",
              "The invoice has the supplier's usual logo"
            ],
            "answers": [
              0,
              1,
              2
            ],
            "explanation": "Look-alike domains, new account numbers, and short deadlines are the red flags. A logo can be copied."
          },
          {
            "id": "ai-fakes-review-q7",
            "kind": "spot",
            "prompt": "Which promises are red flags in an investment offer?",
            "scene": null,
            "options": [
              "Guaranteed 10% a week",
              "Pressure to deposit before the offer ends",
              "A regulated provider you can look up in an official register",
              "Only trading through an app you were sent by a stranger"
            ],
            "answers": [
              0,
              1,
              3
            ],
            "explanation": "Guaranteed returns, deadlines, and unknown apps are warning signs. Being listed in an official register is something you should check yourself."
          }
        ]
      }
    ]
  }
];
