"""A minimal standard-library web app for the standalone generator.

Routes:
  GET  /            prompt form
  POST /generate    generate an email and show a preview with the live link
  GET  /learn       the awareness landing page (the link target)
  GET  /static/...  static assets

The server owns the awareness link, so the email a preview shows is exactly
what a recipient would receive.
"""

from __future__ import annotations

from html import escape
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import os
from pathlib import Path
from urllib.parse import parse_qs, urlsplit

from .awareness import awareness_page
from .generator import EmailGenerator, GenerationError, generator_from_environment


STATIC_DIR = Path(__file__).resolve().parent / "static"
AWARENESS_PATH = "/learn"


def _page(title: str, body: str) -> str:
    return f"""<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>{escape(title)}</title>
<link rel="stylesheet" href="/static/app.css">
</head>
<body><main class="wrap">{body}</main></body>
</html>"""


def _form(prompt: str = "", alert: str = "") -> str:
    alert_html = f'<div class="alert">{escape(alert)}</div>' if alert else ""
    return _page(
        "Phishing-awareness email generator",
        f"""
<section class="card">
  <p class="eyebrow">HackYourMates &middot; standalone</p>
  <h1>Generate a simulated phishing email</h1>
  <p class="muted">Describe the scenario. An AI agent drafts a realistic training
  email; the link it contains leads to an awareness page, never to a real site.</p>
  {alert_html}
  <form method="post" action="/generate">
    <label for="prompt">Scenario prompt</label>
    <textarea id="prompt" name="prompt" placeholder="e.g. An IT helpdesk notice asking staff to re-verify their mailbox before a storage upgrade this Friday." required>{escape(prompt)}</textarea>
    <p class="hint">Treated as a training scenario. Do not include real names,
    addresses, or links &mdash; the tool adds the awareness link itself.</p>
    <button class="button" type="submit">Generate email</button>
  </form>
</section>
""",
    )


def _preview(subject: str, email_text: str, source: str, awareness_url: str, prompt: str) -> str:
    badge_class = "ai" if source == "ai" else "template"
    badge_label = "AI-generated" if source == "ai" else "Template fallback"
    return _page(
        "Preview",
        f"""
<section class="card">
  <p class="eyebrow">Preview</p>
  <h1>Simulated email</h1>
  <span class="badge {badge_class}">{escape(badge_label)}</span>
  <div class="preview">
    <div class="subject">{escape(subject)}</div>
    <div class="meta">To: a consenting recipient &middot; link points to
      <a href="{escape(awareness_url)}">{escape(awareness_url)}</a></div>
    <pre>{escape(email_text)}</pre>
  </div>
  <p class="hint">The link above is live &mdash; open it to see the awareness page
  a recipient would land on.</p>
  <a class="button" href="{escape(awareness_url)}">Open the awareness page</a>
</section>
<section class="card">
  <form method="post" action="/generate">
    <label for="prompt">Adjust the scenario and regenerate</label>
    <textarea id="prompt" name="prompt" required>{escape(prompt)}</textarea>
    <button class="button button-outline" type="submit">Regenerate</button>
  </form>
</section>
""",
    )


class _Handler(BaseHTTPRequestHandler):
    generator: EmailGenerator = None  # type: ignore[assignment]  # set per-server
    base_url: str = ""

    def log_message(self, *args):  # keep the console quiet
        pass

    # -- helpers -------------------------------------------------------------
    def _awareness_url(self) -> str:
        if self.base_url:
            return self.base_url.rstrip("/") + AWARENESS_PATH
        host = self.headers.get("Host", "")
        if host:
            return f"http://{host}{AWARENESS_PATH}"
        return AWARENESS_PATH

    def _send(self, body: str, status: int = 200, content_type: str = "text/html; charset=utf-8"):
        encoded = body.encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", content_type)
        self.send_header("Content-Length", str(len(encoded)))
        self.end_headers()
        self.wfile.write(encoded)

    def _send_static(self, name: str):
        path = (STATIC_DIR / name).resolve()
        if STATIC_DIR not in path.parents or not path.is_file():
            return self._send(_page("Not found", "<h1>404</h1>"), status=404)
        ctype = "text/css; charset=utf-8" if path.suffix == ".css" else "application/octet-stream"
        self._send(path.read_text(encoding="utf-8"), content_type=ctype)

    # -- routing -------------------------------------------------------------
    def do_GET(self):
        path = urlsplit(self.path).path
        if path == "/":
            return self._send(_form())
        if path == AWARENESS_PATH:
            return self._send(awareness_page(back_url="/"))
        if path.startswith("/static/"):
            return self._send_static(path[len("/static/"):])
        return self._send(_page("Not found", "<h1>404</h1>"), status=404)

    def do_POST(self):
        path = urlsplit(self.path).path
        if path != "/generate":
            return self._send(_page("Not found", "<h1>404</h1>"), status=404)
        length = int(self.headers.get("Content-Length", 0) or 0)
        raw = self.rfile.read(length).decode("utf-8") if length else ""
        fields = parse_qs(raw, keep_blank_values=True)
        prompt = (fields.get("prompt", [""])[0] or "").strip()
        if not prompt:
            return self._send(_form(alert="Please describe a scenario first."))
        try:
            content = self.generator.generate(prompt)
        except GenerationError as error:
            return self._send(_form(prompt=prompt, alert=str(error)))
        awareness_url = self._awareness_url()
        email_text = content.render(awareness_url)
        return self._send(_preview(content.subject, email_text, content.source, awareness_url, prompt))


def make_server(host: str, port: int, generator: EmailGenerator, base_url: str = "") -> ThreadingHTTPServer:
    """Build (but do not start) the HTTP server with the given generator."""

    class Handler(_Handler):
        pass

    Handler.generator = generator
    Handler.base_url = base_url
    return ThreadingHTTPServer((host, port), Handler)


def run(host: str | None = None, port: int | None = None) -> None:
    host = host or os.environ.get("HOST", "127.0.0.1")
    port = int(port or os.environ.get("PORT", "8000"))
    base_url = os.environ.get("APP_BASE_URL", "")
    generator = generator_from_environment()
    server = make_server(host, port, generator, base_url)
    kind = "Claude" if generator.configured and generator.__class__.__name__ == "ClaudeEmailGenerator" else "template fallback"
    print(f"HackYourMates standalone generator running on http://{host}:{port} ({kind})")
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        print("\nShutting down.")
        server.shutdown()
