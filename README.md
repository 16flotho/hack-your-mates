# HackYourMates

HackYourMates is a small, consent-based phishing-awareness demo. Participants can join private groups, practice with one fictional university-themed exercise, report or reveal it, and learn from the outcome.

## Run locally

The app uses Python 3.12+ and the standard library. From the repository root:

```sh
python3 -m hackyourmates
```

Open [http://localhost:8000](http://localhost:8000), create an account, and create a group. Share the group's invite code with people you know. Joining requires an explicit agreement to receive simulated exercises. Group membership and consent are stored separately; a creator can opt in after creating a group.

The default database is `hackyourmates.sqlite3` in the repository root. Configure `HOST`, `PORT`, `DATABASE_PATH`, and `APP_BASE_URL` through the environment when needed. Set `APP_BASE_URL` to the address recipients can open from their email.

For a remotely accessible demo, bind the server to the appropriate interface and place it behind HTTPS. Set `APP_BASE_URL` to the HTTPS URL so session cookies use the `Secure` flag.

## Configure email

Exercise delivery uses SMTP with TLS. Set these environment variables before starting the app:

| Variable | Purpose |
| --- | --- |
| `SMTP_HOST` | SMTP server hostname |
| `SMTP_PORT` | SMTP port, default `587` (`465` is supported for implicit TLS) |
| `SMTP_USERNAME` | Optional SMTP username |
| `SMTP_PASSWORD` | SMTP password or app password |
| `SMTP_FROM_ADDRESS` | Sender address on a domain controlled by the operator |

Without `SMTP_HOST` and `SMTP_FROM_ADDRESS`, recipient delivery is recorded as failed and shown to the launcher. A failed delivery does not stop other recipients from receiving their messages.

After configuring SMTP, use **Send a test to me** on the attack screen to send the real exercise email to your own account and try its reveal link and reporting code. Test runs award no points. To check SMTP alone, send a delivery check to an address you choose:

```sh
python3 -m hackyourmates.check_email --to you@example.com
```

This sends one clearly labeled delivery-check email. The generated exercise email uses fictional Northbridge University branding, a recipient-specific link and reporting code, and does not ask for credentials.

## Configure AI-generated copy

AI-generated copy is optional. Set `OPENAI_API_KEY` to generate one structured group-personalized subject and body when an exercise is created. The request uses the group's name and description; recipient names, email addresses, reveal links, and reporting codes remain app-controlled. If generation is unavailable or the result fails validation, the app uses its prepared group-specific copy. Set `OPENAI_MODEL` to override the default `gpt-5.4-mini` model.

## Product and operations docs

- [Runbook](docs/RUNBOOK.md) covers setup, AI and SMTP configuration, the first user flow, privacy, backup, and troubleshooting.
- [UI direction](docs/UI-DIRECTION.md) describes the progression-path design and mobile layout.
- Text-message, phone-call, and QR-code missions are visible as inactive placeholders; the university email exercise is the only delivery scenario in this MVP.

## Exercises and scheduling

Launchers can send immediately or choose a future date and time. Scheduled exercises are stored in SQLite and the running app checks for due deliveries once a second. Keep the app process running for scheduled delivery. Each selected recipient has an independent delivery status and exercise outcome. Unanswered exercises stay pending; the app does not send reminders or expire them.

## Run workflow tests

```sh
python3 -m unittest discover -v
```

The workflow tests use a controllable clock and recording email delivery boundary. They do not send live email.

## Demo limits

- Email ownership is not verified.
- The reporting code is visible in the email, as accepted for this demo.
- There is one prepared scenario and one matching lesson.
- The app does not request or collect credentials, and there are no real organization pages or links in the exercise.
