"""Email content model, sanitisation, and awareness-link assembly.

This module is deliberately free of any network or framework code so it can be
reused unchanged when the standalone generator is integrated into the wider
HackYourMates system.
"""

from __future__ import annotations

from dataclasses import dataclass
import re


# The literal marker the model is asked to place where the call-to-action link
# belongs. The application controls the real URL; the model never emits one.
LINK_MARKER = "[LINK]"

MAX_SUBJECT_LENGTH = 120
MAX_BODY_LENGTH = 2000
MIN_SUBJECT_LENGTH = 4
MIN_BODY_LENGTH = 40

_CONTROL_CHARS = re.compile(r"[\x00-\x08\x0b\x0c\x0e-\x1f\x7f]")
_URLS = re.compile(r"(?:https?://\S+|www\.\S+)", re.IGNORECASE)
_EMAILS = re.compile(r"[\w.+-]+@[\w.-]+\.[A-Za-z]{2,}")
_MARKDOWN_LINK = re.compile(r"\[([^\]]+)\]\((?:https?://|www\.)[^)]+\)", re.IGNORECASE)


class ContentError(ValueError):
    """Raised when generated copy cannot be turned into a usable exercise email."""


@dataclass(frozen=True)
class EmailContent:
    """A generated exercise email, before the awareness link is substituted in.

    ``body`` may contain exactly one ``LINK_MARKER`` placeholder indicating where
    the call-to-action link should go. ``source`` records how it was produced
    ("ai" or "template") for reporting and tests.
    """

    subject: str
    body: str
    source: str = "ai"

    def render(self, awareness_url: str) -> str:
        """Return the final email text with the awareness link substituted in.

        A single ``LINK_MARKER`` is replaced with the URL. If the model did not
        include a marker, a standard call-to-action line is appended so every
        exercise email always carries the (app-controlled) link.
        """
        if not awareness_url:
            raise ContentError("An awareness URL is required to render the email.")
        body = self.body
        if LINK_MARKER in body:
            body = body.replace(LINK_MARKER, awareness_url)
        else:
            body = body.rstrip() + f"\n\nReview the details here: {awareness_url}"
        return body


def _strip_links(value: str) -> str:
    """Remove any model-invented URLs, emails, and markdown links.

    The simulation's only link is the awareness URL the application inserts, so
    anything that looks like a destination the model made up is stripped. A bare
    ``LINK_MARKER`` is preserved.
    """
    value = _MARKDOWN_LINK.sub(r"\1", value)
    value = _URLS.sub("", value)
    value = _EMAILS.sub("", value)
    return value


def sanitise(subject: str, body: str, *, source: str = "ai") -> EmailContent:
    """Clean and validate raw subject/body text into an :class:`EmailContent`.

    Raises :class:`ContentError` if the text cannot be made usable.
    """
    if not isinstance(subject, str) or not isinstance(body, str):
        raise ContentError("Generated copy must provide subject and body text.")

    subject = _CONTROL_CHARS.sub(" ", subject)
    body = _CONTROL_CHARS.sub("", body)

    # The subject is a single header line; collapse any whitespace runs.
    subject = " ".join(_strip_links(subject).split())
    # Preserve paragraph breaks in the body but normalise trailing space.
    body = "\n".join(line.rstrip() for line in _strip_links(body).splitlines()).strip()

    # Keep at most one link marker, and only in the body.
    subject = subject.replace(LINK_MARKER, "").strip()
    first = body.find(LINK_MARKER)
    if first != -1:
        before = body[: first + len(LINK_MARKER)]
        after = body[first + len(LINK_MARKER) :].replace(LINK_MARKER, "")
        body = before + after

    if not MIN_SUBJECT_LENGTH <= len(subject) <= MAX_SUBJECT_LENGTH:
        raise ContentError("The generated subject was not a usable length.")
    if not MIN_BODY_LENGTH <= len(body) <= MAX_BODY_LENGTH:
        raise ContentError("The generated body was not a usable length.")

    return EmailContent(subject=subject, body=body, source=source)
