import unittest

from phishsim.content import (
    ContentError,
    EmailContent,
    LINK_MARKER,
    MAX_BODY_LENGTH,
    sanitise,
)


class SanitiseTests(unittest.TestCase):
    def test_strips_model_invented_urls_and_emails(self):
        content = sanitise(
            "Verify now",
            "Please visit https://evil.example/login or email help@evil.example today. " + "x" * 50,
        )
        self.assertNotIn("http", content.body)
        self.assertNotIn("@evil", content.body)

    def test_unwraps_markdown_links_to_text(self):
        content = sanitise(
            "Notice",
            "Click [here](https://evil.example) to continue with the review process now. " + "x" * 30,
        )
        self.assertIn("here", content.body)
        self.assertNotIn("evil.example", content.body)

    def test_keeps_single_link_marker_in_body_only(self):
        content = sanitise(
            f"Subject {LINK_MARKER}",
            f"Line one {LINK_MARKER} and line two {LINK_MARKER} with enough padding text here.",
        )
        self.assertNotIn(LINK_MARKER, content.subject)
        self.assertEqual(content.body.count(LINK_MARKER), 1)

    def test_rejects_too_short_body(self):
        with self.assertRaises(ContentError):
            sanitise("A valid subject", "too short")

    def test_rejects_too_long_body(self):
        with self.assertRaises(ContentError):
            sanitise("A valid subject", "x" * (MAX_BODY_LENGTH + 1))

    def test_rejects_non_string_input(self):
        with self.assertRaises(ContentError):
            sanitise(None, None)


class RenderTests(unittest.TestCase):
    def test_substitutes_marker(self):
        content = EmailContent("Subject", f"Before {LINK_MARKER} after")
        rendered = content.render("https://safe.test/learn")
        self.assertIn("https://safe.test/learn", rendered)
        self.assertNotIn(LINK_MARKER, rendered)

    def test_appends_cta_when_no_marker(self):
        content = EmailContent("Subject", "A body with no marker at all.")
        rendered = content.render("https://safe.test/learn")
        self.assertIn("https://safe.test/learn", rendered)

    def test_render_requires_url(self):
        with self.assertRaises(ContentError):
            EmailContent("Subject", "body").render("")


if __name__ == "__main__":
    unittest.main()
