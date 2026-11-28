"""Standalone phishing-awareness email generator for HackYourMates.

Public interface, designed to drop into the wider HackYourMates system:

    from phishsim import generator_from_environment
    content = generator_from_environment().generate("an IT helpdesk notice")
    email_text = content.render("https://example.test/learn")
"""

from .content import EmailContent, ContentError, LINK_MARKER, sanitise
from .generator import (
    ClaudeEmailGenerator,
    EmailGenerator,
    GenerationError,
    TemplateEmailGenerator,
    generator_from_environment,
)

__all__ = [
    "EmailContent",
    "ContentError",
    "LINK_MARKER",
    "sanitise",
    "EmailGenerator",
    "ClaudeEmailGenerator",
    "TemplateEmailGenerator",
    "GenerationError",
    "generator_from_environment",
]
