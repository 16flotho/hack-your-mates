"""Prepared lesson catalog.

The path is a tuple of chapters that get progressively harder. Each lesson has several
questions: single choice, or "spot all the red flags" multi-select, optionally with a
mock message (a "scene") to inspect. Every chapter ends with a generated review lesson
that repeats questions from the chapter and from earlier chapters.
"""


def _q(prompt, options, answer, why, scene=None):
    """A question. `answer` is an option index (single choice) or a tuple of indices (spot all)."""
    answers = (answer,) if isinstance(answer, int) else tuple(answer)
    return {
        "kind": "choice" if isinstance(answer, int) else "spot",
        "prompt": prompt,
        "scene": scene,
        "options": tuple(options),
        "answers": answers,
        "explanation": why,
    }


def _lesson(slug, title, icon, content, questions):
    return {"slug": slug, "title": title, "icon": icon, "content": tuple(content), "questions": tuple(questions)}


_CH1 = (
    _lesson(
        "university-link", "Check an urgent university message", "mail",
        (
            "Scammers often borrow a university's name and create urgency around a grant, tuition credit, or account notice.",
            "A familiar logo does not prove who sent a message. Check the sender address and the destination of a link before opening it.",
            "When a message asks you to act quickly, go to the university website using a saved address or contact the office through a number you already trust.",
        ),
        (
            _q("A message promises a tuition credit and says you must act today. What is the safest next step?",
               ("Open the link in the message because it uses the university logo.",
                "Visit the official university site yourself or contact its office using known details.",
                "Reply with your student password to confirm your account."),
               1, "Go to the official site yourself or use contact details you already trust. A logo is easy to copy."),
            _q("Which parts of this email are red flags?",
               ("It says the offer expires in 3 hours.", "It addresses you as \"Dear Student\".",
                "The link goes to uni-tuition-credit.example.", "It is signed by the Bursar's Office."),
               (0, 1, 2),
               "Urgency, a generic greeting, and a link to a look-alike domain are all warning signs. A signature is easy to fake, so it proves nothing.",
               ("Email · bursar@uni-finance-office.example",
                "Subject: Tuition credit expires today\nDear Student,\nYou have 3 hours left to claim your credit: uni-tuition-credit.example/claim\nBursar's Office")),
            _q("True or false: if an email shows the correct university logo, it is safe to enter your login.",
               ("True", "False"), 1,
               "Logos are copied from public websites. Check the address you are really visiting instead."),
        ),
    ),
    _lesson(
        "text-message-tricks", "Text message tricks", "chat",
        (
            "Scam texts (smishing) pretend to be parcel delivery, tolls, banks, or a family member with a new number. They push you to tap a link or reply fast.",
            "Links in texts can be disguised, and the sender name can be faked. A short message with an odd link and a deadline is a warning sign.",
            "Do not tap. Open the real app or website yourself, or contact the person on the number you already have. Report and delete the message.",
        ),
        (
            _q("A text says your parcel is held and asks for a small fee through a link. You are not sure you ordered anything. What now?",
               ("Tap the link. It is only 1.99.",
                "Check the courier's real app or website, or your order emails, without using the link.",
                "Reply STOP so they remove you."),
               1, "Small fees are a common way to steal card details. Check orders through the real app or site.",
               ("Text message · \"DeliverNow\"", "Your parcel is held. Pay 1.99 to release it today: dlvr-pay.example/r")),
            _q("A text from an unknown number says: \"Hi Mum, I dropped my phone, this is my new number. Can you pay a bill for me?\" What is the best reply?",
               ("Send the money and ask questions later.",
                "Call your child on their old number, or message their old number, before doing anything."),
               1, "Ignore the new number until you have reached the person on a number you already trust."),
            _q("Which of these are signs of a scam text?",
               ("A link you did not expect", "A deadline such as \"today\" or \"final notice\"",
                "A request for a password or one-time code", "A message that uses your real name and nothing else odd"),
               (0, 1, 2),
               "Unexpected links, deadlines, and requests for secrets are the usual pattern. Your name alone proves little, because it is easy to look up."),
        ),
    ),
    _lesson(
        "phone-call-pressure", "Phone call pressure", "phone",
        (
            "Phone scammers pose as banks, police, tech support, or tax offices. They create fear or urgency so you act before you think.",
            "Caller ID can be faked, so a familiar number or name proves nothing. Real organizations do not ask you to move money to a safe account or install remote-access software.",
            "You can always say: \"I will call you back.\" Hang up and dial the official number yourself.",
        ),
        (
            _q("A caller says your account is compromised and you must install a remote-help app right now. What should you do?",
               ("Install it. They sound professional and know your name.",
                "Hang up and call your bank using the number on your card or official website.",
                "Stay on the line and ask them to prove who they are."),
               1, "Ending the call and dialing a number you trust takes control back from the caller."),
            _q("The caller says: \"Do not tell the bank staff, they may be involved.\" What does this tell you?",
               ("It is a genuine investigation.", "It is a scam tactic to isolate you from people who could stop it."),
               1, "Secrecy is a classic pressure tactic. Real organizations never forbid you from talking to your own bank."),
            _q("Which requests should immediately make you hang up?",
               ("Move money to a \"safe account\"", "Install screen-sharing software", "Buy gift cards and read out the codes", "Confirm you want to receive a statement by post"),
               (0, 1, 2), "Safe-account transfers, remote access, and gift cards are never part of a real security process."),
        ),
    ),
    _lesson(
        "qr-code-traps", "QR code traps", "qr",
        (
            "A QR code is just a link you cannot read. Scammers stick fake codes over real ones on parking meters and posters, or send them in emails.",
            "After scanning, check the address your phone shows before opening it. Be careful if it asks you to log in, pay, or install an app.",
            "For payments and logins, prefer typing the known address or using the official app.",
        ),
        (
            _q("You scan a QR code on a parking meter and it opens an unfamiliar website asking for your card details. What should you do?",
               ("Enter the details. The code was on the official meter.",
                "Close the page and pay with the official app or at the machine instead.",
                "Share the code with friends so they can use it."),
               1, "Stickers can be swapped. Use the official app or machine, and tell the operator about the code."),
            _q("Before opening a scanned link you should...",
               ("Read the web address shown and check it matches the real company.", "Open it quickly, then read it.", "Only check the logo on the page."),
               0, "Read the address first. A page can look right while the address is wrong."),
            _q("Which QR codes deserve extra suspicion?",
               ("One stuck on top of another sticker", "One in an unexpected email asking you to log in", "One on a menu that opens the restaurant's own site", "One on a flyer promising a free prize"),
               (0, 1, 3), "Pasted-over codes, unexpected login requests, and \"free prize\" flyers are common traps."),
        ),
    ),
)

_CH2 = (
    _lesson(
        "unique-passwords", "One password per account", "lock",
        (
            "Attackers take passwords leaked from one website and try them on email, shopping, and banking sites. This is called credential stuffing, and it works because many people reuse passwords.",
            "A long, unique password for every account means one leak stays one leak. A passphrase of four or more random words is strong and easy to remember.",
            "A password manager creates and stores unique passwords for you. Your email account deserves the strongest one, because it can reset all the others.",
        ),
        (
            _q("A small forum you used years ago reports a data breach. What should you do?",
               ("Nothing. It is just a forum.", "Change that password, and change it anywhere else you reused it.", "Add a number to the end of the old password and use it everywhere."),
               1, "Leaked passwords get tried on other sites, so replace every place you reused it with a unique one."),
            _q("Which password is the strongest choice?",
               ("Summer2024!", "j7#Kp", "correct-lantern-orbit-pancake", "Your pet's name plus your birth year"),
               2, "Length and randomness beat clever substitutions. Four random words are strong and memorable."),
            _q("Why is your email account the most important one to protect?",
               ("It stores your photos.", "Password resets for your other accounts are sent there.", "It is the oldest account."),
               1, "Whoever controls your email can reset the password of almost everything else."),
        ),
    ),
    _lesson(
        "two-factor", "Turn on two-step login", "shield",
        (
            "Two-step login (2FA) asks for a second proof, such as a code from an app or a passkey, in addition to your password. A stolen password alone is then not enough.",
            "Prefer an authenticator app or passkey over SMS codes where you can. Start with your email, banking, and social accounts.",
            "Never read a login code out to anyone. Real support staff never need it. A caller asking for the code you just received is trying to log in as you right now.",
        ),
        (
            _q("Someone calls claiming to be your bank and asks you to read out the 6-digit code that was just texted to you. What do you do?",
               ("Read it out. The bank already knows your account.", "Read it out, but only if the caller knows your name.", "Hang up and call the number on your bank card. Never share the code."),
               2, "That code is the key to your account. Hang up and call your bank using a number you already trust."),
            _q("You get a sign-in approval prompt on your phone that you did not trigger. What is right?",
               ("Approve it to make it stop.", "Deny it and change your password right away."),
               1, "An unexpected prompt means someone has your password. Deny it and change the password."),
            _q("Which second factors are generally stronger?",
               ("Authenticator app code", "Passkey or hardware key", "Easy security question like your mother's maiden name", "Code sent to a number anyone could port"),
               (0, 1), "Apps and passkeys resist interception. Security questions and SMS are weaker."),
        ),
    ),
    _lesson(
        "public-wifi", "Public Wi-Fi and hotspots", "flag",
        (
            "Anyone can set up a hotspot named \"Cafe_Free_WiFi\". If you join a fake one, an attacker may see or alter traffic that is not properly encrypted.",
            "Most sites use HTTPS today, which helps, but fake login pages and prompts to install a certificate or app are still risks.",
            "Avoid sensitive logins on open networks, confirm the exact network name with staff, and use your phone's mobile hotspot or a trusted VPN when in doubt.",
        ),
        (
            _q("At an airport you need to check your online banking. What is the safest choice?",
               ("Join the open Wi-Fi with the strongest signal.", "Use your mobile data or hotspot, or wait until you are on a trusted network.", "Accept the pop-up that asks you to install a security profile for the Wi-Fi."),
               1, "Your own mobile connection avoids networks you do not control."),
            _q("Two networks appear: \"CafeGuest\" and \"CafeGuest-Free\". Staff did not mention either. What do you do?",
               ("Join the one with the better signal.", "Ask staff for the exact network name before joining."),
               1, "Look-alike names are a classic trap. Confirm with staff."),
            _q("A Wi-Fi login page asks you to install a certificate to continue. You should...",
               ("Install it, it is probably needed.", "Refuse and use another connection."),
               1, "Legitimate hotspots do not need you to install certificates. That would let someone read your traffic."),
        ),
    ),
    _lesson(
        "software-updates", "Updates and fake update pop-ups", "bolt",
        (
            "Updates fix security holes that attackers actively use. Turn on automatic updates for your phone, computer, and apps.",
            "Scammers also show fake pop-ups claiming \"Your browser is out of date\" or \"Virus detected\", offering a download. Those downloads are the malware.",
            "Install updates only through the system settings or official app stores, never from a banner on a website.",
        ),
        (
            _q("A website shows a banner: \"Your browser is outdated. Download the update now.\" What is the right move?",
               ("Download it quickly.", "Close the page and check for updates in your browser or system settings.", "Click Allow on every prompt until it goes away."),
               1, "Real updates come from your system settings or official stores, not website banners."),
            _q("Why do automatic updates matter?",
               ("They make the device faster.", "They close security holes attackers already use.", "They remove ads."),
               1, "Many attacks use known bugs that updates have already fixed."),
            _q("Which of these are signs of a fake \"virus alert\"?",
               ("It appears inside a web page and plays an alarm", "It shows a phone number to call", "It comes from your operating system's settings app", "It says your computer will be locked in 5 minutes"),
               (0, 1, 3), "Fake alerts live in the browser, add a countdown and a phone number. Real alerts come from your system."),
        ),
    ),
)

_CH3 = (
    _lesson(
        "fake-invoices", "Fake invoices and changed bank details", "mail",
        (
            "A common trick is an email that looks like it comes from a supplier, landlord, or colleague: \"Our bank details have changed, please pay to the new account.\"",
            "The sender address may differ by a single letter, or a real account may have been hacked. The body sounds normal because it copies a real conversation.",
            "Any change to payment details should be checked by phone, using a number you already had, before money moves.",
        ),
        (
            _q("An email from your landlord says their bank details have changed. What should you do?",
               ("Pay to the new account, since they use the same email thread.", "Call your landlord on a number you already have and confirm the change.", "Reply to the email asking if it is really them."),
               1, "Replying goes back to the scammer. Confirm by phone using a saved number."),
            _q("Which details suggest the invoice is fake?",
               ("Sender domain is renovatlon-services.example (with an l instead of an i)", "The IBAN is different from the last invoice", "Payment is requested within 24 hours", "The invoice has the supplier's usual logo"),
               (0, 1, 2), "Look-alike domains, new account numbers, and short deadlines are the red flags. A logo can be copied.",
               ("Email · accounts@renovatlon-services.example", "Hello, please note our bank details changed.\nNew IBAN: XX00 0000 0000 0000\nPlease pay today to avoid a late fee.")),
            _q("You already paid a fake invoice by bank transfer. What is the best first step?",
               ("Wait a week to see what happens.", "Call your bank immediately and ask for the transfer to be recalled."),
               1, "Speed matters. Banks can sometimes stop or recall a transfer if you act quickly."),
        ),
    ),
    _lesson(
        "online-shopping", "Fake shops and marketplace tricks", "target",
        (
            "Fake online shops advertise famous brands at huge discounts. After you pay, nothing arrives. On marketplaces, buyers or sellers may try to move the chat to another app or ask for unusual payment methods.",
            "Prices that look too good, no real contact details, and payment only by bank transfer or crypto are warning signs.",
            "Use payment methods with buyer protection, check reviews outside the shop itself, and keep the deal inside the marketplace.",
        ),
        (
            _q("A shop sells a new phone for half the usual price, accepts only bank transfer, and has no postal address. What do you do?",
               ("Buy it quickly before the deal ends.", "Skip it and buy from a retailer you already trust."),
               1, "Too-good prices combined with transfer-only payment are the scam pattern."),
            _q("A buyer on a marketplace says: \"Let's finish this on WhatsApp, and I will send you a payment link.\" What should you think?",
               ("Great, that is convenient.", "This is risky. Keep the deal inside the marketplace and never click their link."),
               1, "Payment links sent by buyers usually lead to fake pages that steal your card or login."),
            _q("Which payment methods usually give you the most protection?",
               ("Credit card or an official platform payment", "Gift cards", "Cryptocurrency", "Direct bank transfer to a stranger"),
               (0,), "Cards and official platform payments often allow disputes. Gift cards, crypto, and strangers' transfers are hard to recover."),
        ),
    ),
    _lesson(
        "investment-and-romance", "Investment and romance scams", "hook",
        (
            "Some scammers spend weeks building trust through dating apps or messages, then introduce a \"great investment\" or an emergency that needs money.",
            "Investment scams promise guaranteed or very high returns, often with screenshots of profits and a slick app. Early small withdrawals are allowed to build trust before the big loss.",
            "No legitimate investment guarantees profit. Be wary of anyone you have never met in person who asks for money.",
        ),
        (
            _q("Someone you met online three weeks ago, who always has an excuse not to video-call, asks you to help with a medical bill. What is right?",
               ("Send a small amount to show you care.", "Do not send money. Talk to a friend or family member about the situation."),
               1, "Never sending money to someone you have not met is the safest rule. An outside opinion often breaks the spell."),
            _q("Which promises are red flags in an investment offer?",
               ("Guaranteed 10% a week", "Pressure to deposit before the offer ends", "A regulated provider you can look up in an official register", "Only trading through an app you were sent by a stranger"),
               (0, 1, 3), "Guaranteed returns, deadlines, and unknown apps are warning signs. Being listed in an official register is something you should check yourself."),
            _q("After a small successful withdrawal, the platform asks for a big deposit and a \"tax fee\" to unlock your profits. What is likely happening?",
               ("A normal fee.", "The scam is escalating. Stop paying and report it."),
               1, "Making early withdrawals easy and then demanding fees is a standard way to take more money."),
        ),
    ),
    _lesson(
        "after-the-click", "I clicked. What now?", "check",
        (
            "Everyone clicks sometimes. What matters is how fast you react. Do not hide it from yourself or others.",
            "If you entered a password, change it right away, on a different device if possible, and change it on any site where you reused it. Turn on two-step login. If you shared card details, call your bank.",
            "If you installed something, disconnect from the internet, run a security scan, and ask for help. Tell your workplace or school IT team early. Reporting quickly protects others too.",
        ),
        (
            _q("You typed your email password on a page you now suspect was fake. What is the first thing to do?",
               ("Wait and see if anything happens.", "Change the password immediately, and turn on two-step login."),
               1, "Speed matters. Change the password and add a second factor before the attacker uses it."),
            _q("You entered your card number on a suspicious shop site. What should you do?",
               ("Nothing, the card has a limit.", "Call your bank to block or replace the card and check recent transactions."),
               1, "Contact your bank straight away and check for unauthorized payments."),
            _q("Which of these are good steps after installing something you did not trust?",
               ("Disconnect from the internet", "Run a security scan", "Keep using the device normally", "Tell IT or someone who can help"),
               (0, 1, 3), "Isolate the device, scan it, and ask for help. Carrying on as normal gives malware time."),
        ),
    ),
)

_CH4 = (
    _lesson(
        "ai-written-scams", "AI-written scams look perfect", "chat",
        (
            "Old advice said to look for spelling mistakes. AI tools now write fluent, personal messages in any language, so perfect grammar proves nothing.",
            "Scammers can also use public information about you, such as your employer or a recent trip, to make a message feel personal.",
            "Focus on what is asked, not how it is written: a link you did not expect, money, secrets, urgency, or a change of channel. Verify through a channel you already trust.",
        ),
        (
            _q("An email is perfectly written, mentions your recent conference, and asks you to open a shared document by logging in. What is your best check?",
               ("The writing is perfect, so it is real.", "Open the shared document by going to the service directly or by asking the person through another channel."),
               1, "Fluency is no longer a signal. Verify through a separate channel and avoid logging in through emailed links.",
               ("Email · alex.m@conf-follow-up.example", "Great meeting you at the summit last week! I put our notes in a shared doc, sign in here to view: docs-share.example/notes")),
            _q("Which old rules are now unreliable?",
               ("Scam messages always have spelling mistakes", "Scam messages never know personal details", "Unexpected requests for money deserve extra care", "A message in your own language must be local"),
               (0, 1, 3), "AI writes flawlessly and scammers research you. The rule about unexpected money requests still holds."),
            _q("What is the best habit against any well-written scam?",
               ("Trust your gut feeling about the writing.", "Verify the request through a channel you already trust before acting."),
               1, "Verification beats judging style. The channel check works even when the message is perfect."),
        ),
    ),
    _lesson(
        "voice-cloning", "Voice cloning calls", "phone",
        (
            "With a few seconds of someone's voice from a video or voicemail, software can now produce a convincing copy. Scammers use it for calls like \"Mum, I am in trouble, send money now\" or a boss asking for an urgent transfer.",
            "You cannot reliably tell a cloned voice by listening. Do not trust sound quality, accent, or even a familiar way of speaking. Pressure, secrecy, and unusual payment methods are the real clues.",
            "Agree on a family or team safe word that is never posted online. When a call asks for money or secrets, hang up and call the person back on their saved number, or ask something only they would know.",
        ),
        (
            _q("You get a call in your sister's voice. She is crying, says she has been in an accident and needs money sent right away, and asks you not to tell anyone. What should you do?",
               ("Send the money first. It sounds exactly like her.",
                "Hang up, call her back on her saved number or reach her through another family member, and ask for the safe word.",
                "Keep the caller on the line and ask them to describe what happened."),
               1, "A voice can be copied, but a callback to the saved number or a pre-agreed safe word cannot be faked easily."),
            _q("Where could a scammer get enough audio to clone your voice?",
               ("Public videos and social media", "A voicemail greeting", "A short call where you answer questions", "Only from a professional recording studio"),
               (0, 1, 2), "A few seconds from any public clip, voicemail, or call can be enough."),
            _q("A \"colleague\" calls and asks for an urgent payment, but the voice and speech style sound exactly right. How do you handle it?",
               ("Trust the voice, it is clearly them.", "Follow the normal approval process and confirm through a channel you already trust."),
               1, "Voice is no proof of identity anymore. Use the standard process."),
        ),
    ),
    _lesson(
        "face-cloning", "Face cloning and deepfake video", "eye",
        (
            "Deepfake tools can swap or generate a face in real time on a video call, or create a fake video of someone you know. Scammers use them for fake investment endorsements, romance scams, and \"your manager\" requests for payments.",
            "Glitches around the mouth, hairline, glasses, or when the person turns their head can be hints, but good fakes have none. Do not rely on spotting flaws. Judge the request: money, gift cards, crypto, or secrecy are red flags.",
            "Verify through a second channel you already trust, ask for an unplanned action such as holding a hand in front of the face, and be cautious about public photos that make you easy to copy. Pay only through normal, approved processes.",
        ),
        (
            _q("On a video call, your manager's face asks you to urgently wire money to a new supplier and keep it quiet. The video looks perfect. What is the best response?",
               ("Do it. Seeing their face is proof enough.",
                "Pause and confirm through another channel, such as a call to their known number, and follow the normal payment approval process.",
                "Ask them to turn the camera off and on again."),
               1, "Video can be faked, so verify the request through a second channel and your normal approval process."),
            _q("A celebrity video promotes a get-rich-quick app. It looks real. What should you think?",
               ("If it is a famous person, it is safe.", "It could be a deepfake. Check the official channels of the person and the company before acting."),
               1, "Fake celebrity endorsements are a common bait. Check official accounts and regulators."),
            _q("Which habits reduce the risk of being cloned or fooled?",
               ("Limit who can see your public photos and videos", "Use a safe word with close family", "Trust video calls as proof of identity", "Check urgent payment requests through a second channel"),
               (0, 1, 3), "Share less, agree on a safe word, and verify payment requests. Video alone is no longer proof."),
        ),
    ),
    _lesson(
        "safe-word-habits", "Build your verification routine", "users",
        (
            "Because voices, faces, and writing can all be faked, the strongest defense is a routine, not a feeling. Decide in advance how you will verify, so you do not have to think under pressure.",
            "Agree on a safe word with family and close colleagues. Keep a short list of numbers you trust. For money, use a two-person approval, even at home: \"I will call you back.\"",
            "A good routine is boring. Pause, verify through a second channel, then act. Scammers hate pauses.",
        ),
        (
            _q("A safe word works best when...",
               ("It is posted in your family group chat.", "It is only known to the people involved and never shared online.", "It is your pet's name."),
               1, "A secret that is public is no secret. Keep it offline and unguessable."),
            _q("What is the core of a good verification routine?",
               ("Pause, then confirm via a second, trusted channel before acting", "Act quickly so you do not annoy the person", "Trust whoever sounds most confident"),
               0, "Pause and verify through another channel. It defeats every clone, fake, and spoof."),
            _q("Which of these are good verification channels?",
               ("A number you already had saved", "The official app or website you open yourself", "The phone number given in the suspicious message", "Asking a family member who can reach the person"),
               (0, 1, 3), "Use channels you already trust and control. Details supplied in the message are not trustworthy."),
        ),
    ),
)


def _review(chapters, index):
    """Build the chapter's review lesson: its own last questions plus refreshers from earlier chapters."""
    chapter = chapters[index]
    own = [lesson["questions"][-1] for lesson in chapter["lessons"]]
    earlier = [lesson for previous in chapters[:index] for lesson in previous["lessons"]]
    refreshers = [lesson["questions"][1] for lesson in earlier[::2]][-3:]
    questions = own + refreshers
    note = (
        "Time to lock it in. These questions repeat key ideas from this chapter"
        + (", plus a few refreshers from earlier chapters." if refreshers else ".")
        + " Repetition is how habits stick."
    )
    return _lesson(chapter["slug"] + "-review", "Chapter review", "flask", (note,), questions)


def _build():
    raw = (
        {"slug": "spot-the-bait", "title": "Spot the bait", "level": "Beginner",
         "blurb": "Urgency, borrowed logos, and links that lead somewhere else.", "lessons": _CH1},
        {"slug": "lock-your-doors", "title": "Lock your doors", "level": "Beginner",
         "blurb": "Passwords, two-step login, networks, and updates that keep you safe by default.", "lessons": _CH2},
        {"slug": "smarter-scams", "title": "Smarter scams", "level": "Intermediate",
         "blurb": "Fake invoices, fake shops, long cons, and what to do after a mistake.", "lessons": _CH3},
        {"slug": "ai-fakes", "title": "AI fakes", "level": "Expert",
         "blurb": "Perfect writing, cloned voices, and deepfake faces. Verification beats instinct.", "lessons": _CH4},
    )
    chapters = []
    for index, chapter in enumerate(raw):
        chapters.append(dict(chapter))
        chapters[-1]["lessons"] = tuple(chapter["lessons"]) + (_review(raw, index),)
    result = []
    for number, chapter in enumerate(chapters, start=1):
        result.append(dict(chapter, number=number))
    return tuple(result)


CHAPTERS = _build()
LESSONS = tuple(lesson for chapter in CHAPTERS for lesson in chapter["lessons"])
