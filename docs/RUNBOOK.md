# HackYourMates runbook

This runbook covers local setup, the MVP user flow, AI and email configuration, and basic operations.

## Requirements

- Python 3.12 or newer.
- No Python packages beyond the standard library.
- SMTP access for real email delivery. Without it, the app records a failed delivery and keeps the exercise visible to its launcher.
- An OpenAI API key is optional. Without one, the app uses deterministic prepared copy personalized with the group's name.

## Start locally

From the repository root:

```sh
python3 -m hackyourmates
```

The default address is `http://127.0.0.1:8000`. Set `HOST=0.0.0.0` only when the server must accept connections from outside the local machine. For a shared demo, put it behind HTTPS, set `APP_BASE_URL` to the public HTTPS address, and configure a trusted reverse proxy and firewall.

The database defaults to `hackyourmates.sqlite3` in the current directory. The server creates tables on startup and applies the exercise-message table for existing databases.

## Configuration

Set configuration in the process environment before starting the app. Do not commit secrets or put them in issue comments.

| Variable | Default | Purpose |
| --- | --- | --- |
| `HOST` | `127.0.0.1` | Interface for the web server. |
| `PORT` | `8000` | HTTP port. |
| `DATABASE_PATH` | `hackyourmates.sqlite3` | SQLite database file. |
| `APP_BASE_URL` | `http://localhost:8000` | Base URL embedded in recipient reveal links. Use the public HTTPS URL for a remote demo. |
| `OPENAI_API_KEY` | unset | Enables AI-generated group-level email subject and body. |
| `OPENAI_MODEL` | `gpt-5.4-mini` | Model used with the OpenAI Responses API. |
| `SMTP_HOST` | unset | SMTP server hostname. |
| `SMTP_PORT` | `587` | SMTP port; port `465` uses implicit TLS. Other supported ports use STARTTLS. |
| `SMTP_USERNAME` | unset | Optional SMTP username. |
| `SMTP_PASSWORD` | unset | Optional SMTP password or app password. |
| `SMTP_FROM_ADDRESS` | unset | Sender address on a domain controlled by the operator. |
| `LOG_LEVEL` | `INFO` | Python logging level. |

Example for a local AI-enabled run:

```sh
export OPENAI_API_KEY='your-key'
export OPENAI_MODEL='gpt-5.4-mini'
python3 -m hackyourmates
```

Configure SMTP separately to deliver mail. Keep credentials in the deployment's secret store or environment, and use a sender address your SMTP provider allows.

## First user flow

1. Register with a name, email, and password of at least 12 characters. Email ownership is not verified in this demo.
2. Create a private group. The creator separately chooses whether to receive exercises. Share the invite code only with people who expect this practice.
3. A person joining must explicitly agree to receive simulated exercises. Group membership and receiving consent are stored separately.
4. Complete the short lesson on the **Learn** tab, or open **Practice** and press **Launch an attack** to start the group email mission. Select only consenting group members; the launcher cannot select themself.
5. Choose immediate delivery or a future local date and time. Scheduled delivery is processed by the running server.
6. Participants can report using the code in the email on the **Practice** tab, or open its unique app reveal link and press **Reveal exercise**. The confirmation records an intentional open, explains the fictional scenario, and links to the lesson. A plain link fetch does not change the outcome, so email security scanners cannot award launcher points by themselves.
7. The **Practice** tab shows the attack log (who attacked whom, color-coded by outcome), the group ranking, and the report form. The **Learn** tab shows the learning path, total XP, and earned badges. Pending recipient outcomes remain private until that person reports or confirms the reveal.

## Test run

On the attack screen, **Send a test to me** sends the group's exercise email to the signed-in account's own address. Use it to check SMTP delivery, the reveal link, and the reporting code end to end. Test runs award no points and appear only in the sender's attack log, marked **Test**. If delivery fails, the Practice tab says so; check the SMTP settings below.

## AI-generated exercise copy

When `OPENAI_API_KEY` is set, creating an exercise requests one structured subject/body pair from the OpenAI Responses API. The request contains the group's name and short description, which are cleaned and length-limited. It does not send member names, addresses, reporting codes, or reveal tokens. Group owners should avoid putting private facts in the group description because that text can be included in the generation request.

The model writes only the group-level copy. The app validates it, rejects links, contact details, credential requests, and training-disclosure phrases, then stores that copy with the exercise. The app adds each recipient's greeting, unique app reveal link, and reporting code during delivery. Generation happens when the exercise is created, including when a delivery is scheduled; later recipients of that exercise share the same generated copy.

If the key is absent, generation times out, the API refuses, or the response fails validation, the app uses its prepared group-specific copy. The activity card labels the source. The Responses request sets `store` to `false`; API use is still subject to the operator's OpenAI account and applicable service terms.

## Email and scheduling behavior

- Email delivery uses SMTP with TLS. Port `465` uses implicit TLS; other ports use STARTTLS.
- Delivery is tracked per recipient. A recipient's failure does not stop other selected recipients from receiving mail.
- To verify SMTP configuration, run `python3 -m hackyourmates.check_email --to you@example.com`. This sends one clearly labeled test email to the chosen address.
- The scheduler checks for due exercises once per second in the app process. Keep that process running through the scheduled time. Stopping it pauses scheduled sends until it starts again.
- There are no reminders, automatic expiry, or retry jobs. Unanswered exercises remain pending.

## Points and privacy

- A recipient earns one spotting point for their first valid report before confirming the reveal.
- The launcher earns one launcher point when a recipient confirms the reveal before reporting. Points are recorded once per recipient and exercise.
- Test runs never award points.
- Every group member sees reported and revealed outcomes in the attack log, including who launched the exercise and who received it. Pending, scheduled, and failed deliveries are visible only to the launcher until the recipient reports or reveals.
- The email uses fictional Northbridge University branding and a unique link on this app. It does not request credentials or payment details.
- The database contains account email addresses, consent, group descriptions, exercise copy, reporting codes, reveal tokens, and outcomes. Treat it as personal data: restrict filesystem access and protect backups.
- Use the app only with people who have explicitly agreed to participate. Do not use real organization branding or real login pages.

## Backup and restore

Stop the server before making a filesystem copy of the SQLite database so the backup includes all committed state:

```sh
cp "${DATABASE_PATH:-hackyourmates.sqlite3}" /secure/location/hackyourmates.sqlite3.backup
```

If `DATABASE_PATH` is unset, the default file is `hackyourmates.sqlite3` in the current working directory. To restore, stop the server, replace the database file with the protected backup, then start the app again. Keep backups access-controlled and delete old copies according to the operator's retention policy.

## Troubleshooting

| Symptom | Check |
| --- | --- |
| Recipient shows `Failed` | Confirm `SMTP_HOST`, `SMTP_FROM_ADDRESS`, port, credentials, TLS support, and provider logs. The UI does not expose raw server errors. |
| Copy is marked `Prepared copy` | Confirm `OPENAI_API_KEY` is present in the running process. A prepared-copy label can also mean the model response timed out, was refused, or failed validation. |
| Scheduled exercise did not send | Confirm the app process stayed running, the saved date was in the future, and SMTP was configured. Check server logs for scheduler errors. |
| Reveal link does not open | Check that `APP_BASE_URL` is reachable from the recipient's device and points to this app. |
| Port is already in use | Change `PORT` or stop the process using the configured port. |

## Verification

Run the workflow and content-generation tests from the repository root:

```sh
python3 -m unittest discover -v
```

These tests use a recording mail boundary and mocked OpenAI HTTP responses. They do not send real email or call OpenAI. A production-like smoke check needs operator-provided SMTP and OpenAI configuration.

## Current limits

Only the university tuition-credit email and its matching lesson are implemented. Text-message, phone-call, and QR-code missions are UI placeholders. Email verification, password reset, account deletion, role administration, background retries, and a multi-worker scheduler are not included in this MVP.
