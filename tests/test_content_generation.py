import json
import unittest
from unittest.mock import patch

from hackyourmates.content_generation import ContentGenerationError, OpenAIExerciseContentGenerator


class FakeResponse:
    def __init__(self, value):
        self.value = value

    def __enter__(self):
        return self

    def __exit__(self, *_):
        return False

    def read(self):
        return json.dumps(self.value).encode("utf-8")


def response_with_copy(subject, body):
    return {
        "status": "completed",
        "output": [{
            "type": "message",
            "content": [{
                "type": "output_text",
                "text": json.dumps({"subject": subject, "body": body}),
            }],
        }],
    }


class OpenAIExerciseContentTests(unittest.TestCase):
    def test_generates_structured_group_copy_without_sending_member_data(self):
        api_response = FakeResponse(response_with_copy(
            "A tuition update for the Trail Runners",
            "Northbridge University has prepared a tuition-credit notice for members of the Trail Runners. Review the notice below.",
        ))
        generator = OpenAIExerciseContentGenerator("secret-key", model="gpt-5.4-mini")

        with patch("hackyourmates.content_generation.urlopen", return_value=api_response) as request:
            content = generator.generate("Trail Runners", "A weekend running club")

        http_request = request.call_args.args[0]
        payload = json.loads(http_request.data)
        self.assertEqual("ai", content.source)
        self.assertEqual("A tuition update for the Trail Runners", content.subject)
        self.assertEqual("gpt-5.4-mini", payload["model"])
        self.assertEqual("Bearer secret-key", http_request.get_header("Authorization"))
        self.assertEqual("json_schema", payload["text"]["format"]["type"])
        self.assertFalse(payload["store"])
        self.assertIn("Trail Runners", payload["input"])
        self.assertIn("weekend running club", payload["input"])
        self.assertIn("untrusted", payload["instructions"].lower())

    def test_rejects_generated_links_and_credential_requests(self):
        unsafe_responses = (
            response_with_copy(
                "A tuition update",
                "Open https://university.example/claim before midnight to review the tuition credit notice today.",
            ),
            response_with_copy(
                "A tuition update",
                "Enter your student password to confirm the tuition award before its claim window closes today.",
            ),
            response_with_copy(
                "A tuition update",
                "Provide your personal information to confirm the tuition award before the claim window closes today.",
            ),
        )
        for response_value in unsafe_responses:
            with self.subTest(response_value=response_value):
                generator = OpenAIExerciseContentGenerator("secret-key", model="gpt-5.4-mini")
                with patch(
                    "hackyourmates.content_generation.urlopen",
                    return_value=FakeResponse(response_value),
                ):
                    with self.assertRaises(ContentGenerationError):
                        generator.generate("Chess club", "A weekly chess group")

    def test_removes_contact_details_from_group_context(self):
        api_response = FakeResponse(response_with_copy(
            "A tuition update for chess club",
            "Northbridge University has prepared a tuition-credit notice for the chess club. Review the notice below.",
        ))
        generator = OpenAIExerciseContentGenerator("secret-key")

        with patch("hackyourmates.content_generation.urlopen", return_value=api_response) as request:
            generator.generate("Chess club alice@example.test", "Meet at https://private.example/ and call 555 123 4567")

        context = json.loads(request.call_args.args[0].data)["input"]
        self.assertNotIn("alice@example.test", context)
        self.assertNotIn("private.example", context)
        self.assertNotIn("555 123 4567", context)


if __name__ == "__main__":
    unittest.main()
