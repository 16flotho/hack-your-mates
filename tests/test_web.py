import threading
import unittest
from urllib.request import urlopen, Request
from urllib.error import HTTPError

from phishsim.content import LINK_MARKER, sanitise
from phishsim.generator import EmailGenerator
from phishsim.web import make_server


class StubGenerator(EmailGenerator):
    source = "ai"

    def generate(self, prompt):
        return sanitise(
            "Stub subject line",
            f"A stubbed body referencing {prompt} with a {LINK_MARKER} call to action here.",
            source="ai",
        )


class WebTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.server = make_server("127.0.0.1", 0, StubGenerator(), base_url="")
        cls.port = cls.server.server_address[1]
        cls.thread = threading.Thread(target=cls.server.serve_forever, daemon=True)
        cls.thread.start()

    @classmethod
    def tearDownClass(cls):
        cls.server.shutdown()
        cls.thread.join(timeout=5)

    def _url(self, path):
        return f"http://127.0.0.1:{self.port}{path}"

    def test_form_page(self):
        with urlopen(self._url("/")) as resp:
            html = resp.read().decode("utf-8")
        self.assertIn("Generate a simulated phishing email", html)

    def test_awareness_page(self):
        with urlopen(self._url("/learn")) as resp:
            html = resp.read().decode("utf-8")
        self.assertIn("phishing simulation", html)

    def test_generate_shows_preview_with_live_link(self):
        data = b"prompt=mailbox+re-verification"
        req = Request(self._url("/generate"), data=data, method="POST")
        with urlopen(req) as resp:
            html = resp.read().decode("utf-8")
        self.assertIn("Stub subject line", html)
        self.assertIn("/learn", html)
        self.assertNotIn(LINK_MARKER, html)

    def test_generate_requires_prompt(self):
        req = Request(self._url("/generate"), data=b"prompt=", method="POST")
        with urlopen(req) as resp:
            html = resp.read().decode("utf-8")
        self.assertIn("describe a scenario", html)

    def test_static_css_served(self):
        with urlopen(self._url("/static/app.css")) as resp:
            self.assertEqual(resp.headers.get("Content-Type"), "text/css; charset=utf-8")

    def test_unknown_path_404(self):
        with self.assertRaises(HTTPError) as ctx:
            urlopen(self._url("/nope"))
        self.assertEqual(ctx.exception.code, 404)


if __name__ == "__main__":
    unittest.main()
