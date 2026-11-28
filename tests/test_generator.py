import json
import unittest

from phishsim.content import LINK_MARKER
from phishsim.generator import (
    ClaudeEmailGenerator,
    GenerationError,
    TemplateEmailGenerator,
    generator_from_environment,
)


class TemplateGeneratorTests(unittest.TestCase):
    def test_produces_usable_email_with_marker(self):
        content = TemplateEmailGenerator().generate("a storage upgrade notice")
        self.assertEqual(content.source, "template")
        self.assertIn(LINK_MARKER, content.body)
        self.assertTrue(content.subject)

    def test_handles_empty_prompt(self):
        content = TemplateEmailGenerator().generate("")
        self.assertIn(LINK_MARKER, content.body)


class FakeClaude(ClaudeEmailGenerator):
    """Claude generator with the network boundary replaced by a canned reply."""

    def __init__(self, text):
        super().__init__(api_key="test-key")
        self._text = text

    def _call_api(self, prompt):
        return self._text


class ClaudeGeneratorTests(unittest.TestCase):
    def test_parses_valid_json_response(self):
        reply = json.dumps(
            {
                "subject": "Mailbox re-verification required",
                "body": f"Hello team, please re-verify your mailbox. {LINK_MARKER} Thanks, IT.",
            }
        )
        content = FakeClaude(reply).generate("mailbox re-verification")
        self.assertEqual(content.source, "ai")
        self.assertEqual(content.subject, "Mailbox re-verification required")
        self.assertIn(LINK_MARKER, content.body)

    def test_extracts_json_from_surrounding_text(self):
        reply = 'Sure!\n{"subject": "A short notice here", "body": "' + "x" * 60 + '"}\nDone.'
        content = FakeClaude(reply).generate("anything")
        self.assertEqual(content.subject, "A short notice here")

    def test_strips_model_invented_link(self):
        reply = json.dumps(
            {
                "subject": "Please review",
                "body": "Visit https://evil.example/login now to keep your access active today please.",
            }
        )
        content = FakeClaude(reply).generate("x")
        self.assertNotIn("http", content.body)

    def test_invalid_json_raises(self):
        with self.assertRaises(GenerationError):
            FakeClaude("not json at all").generate("x")

    def test_unusable_copy_raises(self):
        reply = json.dumps({"subject": "ok subject", "body": "short"})
        with self.assertRaises(GenerationError):
            FakeClaude(reply).generate("x")

    def test_unconfigured_raises(self):
        with self.assertRaises(GenerationError):
            ClaudeEmailGenerator(api_key="").generate("x")


class FactoryTests(unittest.TestCase):
    def test_falls_back_to_template_without_key(self):
        import os

        saved = os.environ.pop("ANTHROPIC_API_KEY", None)
        try:
            self.assertIsInstance(generator_from_environment(), TemplateEmailGenerator)
        finally:
            if saved is not None:
                os.environ["ANTHROPIC_API_KEY"] = saved

    def test_uses_claude_with_key(self):
        import os

        saved = os.environ.get("ANTHROPIC_API_KEY")
        os.environ["ANTHROPIC_API_KEY"] = "test-key"
        try:
            self.assertIsInstance(generator_from_environment(), ClaudeEmailGenerator)
        finally:
            if saved is None:
                os.environ.pop("ANTHROPIC_API_KEY", None)
            else:
                os.environ["ANTHROPIC_API_KEY"] = saved


if __name__ == "__main__":
    unittest.main()
