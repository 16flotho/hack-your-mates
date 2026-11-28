# phishsim — standalone phishing-awareness email generator

A small, self-contained component: an AI agent drafts a realistic **simulated**
phishing email from a free-form prompt, and the link in the email leads to a
**cybersecurity-awareness page** instead of a real site. Built to run on its own
now and drop into the wider HackYourMates system later.

> For authorised, consent-based security-awareness training only. Every
> recipient should have agreed to receive simulated exercises.

## What it does

1. You describe a scenario (the prompt).
2. An AI agent writes a convincing training email. The app — not the model —
   owns the single link; any URL the model invents is stripped out.
3. The link opens an awareness page that explains it was a simulation and how to
   spot the real thing.

## Requirements

Python 3.11+ and the standard library only. No third-party packages.

## Run the web app

```bash
python3 -m phishsim
```

Open <http://localhost:8000>, enter a scenario, and generate. The preview shows
the exact email a recipient would get, with a live link to the awareness page.

Environment variables:

| Variable | Purpose |
| --- | --- |
| `ANTHROPIC_API_KEY` | Enables Claude-generated copy. Without it, a deterministic template is used so the app still runs. |
| `ANTHROPIC_MODEL` | Override the model (default `claude-sonnet-5-5`). |
| `HOST` / `PORT` | Bind address (default `127.0.0.1:8000`). |
| `APP_BASE_URL` | Absolute base URL to build the awareness link from (e.g. for a deployed demo). Falls back to the request `Host`. |

## Use from the command line

```bash
python3 -m phishsim generate "An IT helpdesk notice asking staff to re-verify their mailbox" --link "https://demo.example/learn"
```

## Use as a library (for later integration)

```python
from phishsim import generator_from_environment

content = generator_from_environment().generate("a parcel delivery notice")
email_text = content.render("https://training.example/learn")
print(content.subject)
print(email_text)
```

`generator_from_environment()` returns a Claude-backed generator when an API key
is set, otherwise the template fallback — both satisfy the same
`generate(prompt) -> EmailContent` interface.

## Run the tests

```bash
python3 -m unittest discover -v
```

The Claude network boundary is mocked, so no live API calls are made.

## Safety design

- The model is prompted for authorised training copy only, and is told to treat
  the operator's scenario as untrusted data.
- The model never emits a destination: it marks the link position with `[LINK]`,
  and the application substitutes its own awareness URL. Any stray URLs, emails,
  or markdown links in the output are stripped before use.
- The email does not ask recipients to type passwords or payment details into
  the message itself; clicking the link only ever reaches the awareness page.

## Scope / limits (standalone MVP)

- No sending yet — this component generates and previews. Delivery, recipients,
  consent records, and tracking belong to the wider HackYourMates system this
  will integrate into.
- One link target (the awareness page); no per-recipient tracking.
