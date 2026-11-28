"""The cybersecurity-awareness landing page shown when a link is clicked.

Kept as a standalone function returning an HTML string so it can be served by
the bundled web app now and reused by the wider system later.
"""

from __future__ import annotations


AWARENESS_TIPS = [
    (
        "Check the sender, not just the name",
        "A display name is easy to fake. Look at the actual email address and "
        "hover over it before trusting it.",
    ),
    (
        "Be suspicious of urgency",
        "\"Act now\" or \"your account will be closed\" is pressure designed to "
        "stop you thinking. Slow down.",
    ),
    (
        "Hover before you click",
        "Check where a link really goes before clicking. The visible text and the "
        "real destination are often different.",
    ),
    (
        "Never enter credentials from an email link",
        "Open the site yourself in a new tab, or use a bookmark, instead of "
        "following a link to \"log in\" or \"verify\".",
    ),
    (
        "When in doubt, report it",
        "Forward anything suspicious to your IT or security team. Reporting a real "
        "attack early protects everyone.",
    ),
]


def awareness_page(back_url: str = "/") -> str:
    """Return the full HTML for the awareness landing page."""
    tips = "".join(
        f"<li><strong>{title}</strong><span>{body}</span></li>"
        for title, body in AWARENESS_TIPS
    )
    return f"""<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>You clicked a simulated phishing link</title>
<link rel="stylesheet" href="/static/app.css">
</head>
<body>
<main class="wrap">
  <section class="card reveal">
    <p class="eyebrow">Security awareness</p>
    <h1>Gotcha &mdash; this was a phishing simulation.</h1>
    <p class="lede">
      No harm done. This email was a safe training exercise, and the link you
      clicked led here instead of to an attacker. Here is how to spot the real
      thing next time.
    </p>
    <ul class="tips">
      {tips}
    </ul>
    <p class="muted">
      If this had been a genuine attack, clicking could have handed over your
      password or installed malware. A moment's pause is your best defence.
    </p>
    <a class="button" href="{back_url}">Back to start</a>
  </section>
</main>
</body>
</html>"""
