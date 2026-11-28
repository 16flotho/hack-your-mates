import tempfile
import unittest
from datetime import datetime, timedelta, timezone
from http.client import HTTPConnection
from http.server import ThreadingHTTPServer
from pathlib import Path
from threading import Thread

from hackyourmates.application import HackYourMates
from hackyourmates.content_generation import ExerciseEmailContent
from hackyourmates.errors import AuthorizationError, ConsentRequired, InvalidInput
from hackyourmates.web import make_handler


class ControllableClock:
    def __init__(self):
        self.current = datetime(2026, 1, 1, 12, 0, tzinfo=timezone.utc)

    def __call__(self):
        return self.current

    def advance(self, **parts):
        self.current += timedelta(**parts)


class RecordingEmailDelivery:
    def __init__(self):
        self.attempted = []
        self.fail_for = set()

    def send(self, message):
        self.attempted.append(message)
        if message.recipient_email in self.fail_for:
            raise RuntimeError("mailbox rejected the message")


class RecordingContentGenerator:
    def __init__(self, content=None, error=None):
        self.content = content or ExerciseEmailContent(
            "A tuition notice for the chess group",
            "Northbridge University has prepared a tuition-credit notice related to the group's shared interest in chess. Review the notice below and verify unexpected offers through a contact method you already trust.",
            "ai",
        )
        self.error = error
        self.calls = []

    def generate(self, group_name, group_description):
        self.calls.append((group_name, group_description))
        if self.error:
            raise self.error
        return self.content


class WorkflowTests(unittest.TestCase):
    def setUp(self):
        self.directory = tempfile.TemporaryDirectory()
        self.database_path = Path(self.directory.name) / "demo.sqlite3"
        self.clock = ControllableClock()
        self.email_delivery = RecordingEmailDelivery()
        self.app = HackYourMates(
            self.database_path,
            email_delivery=self.email_delivery,
            clock=self.clock,
            public_base_url="https://training.example.test",
        )

    def tearDown(self):
        self.directory.cleanup()

    def test_participant_can_create_account_and_join_with_explicit_consent(self):
        owner = self.app.create_account("Alice", "alice@example.test", "correct horse battery")
        member = self.app.create_account("Bob", "bob@example.test", "battery horse correct")
        group = self.app.create_group(owner.id, "Study group", "Practice together")

        with self.assertRaises(ConsentRequired):
            self.app.join_group(member.id, group.invite_code, consent_to_receive=False)

        joined = self.app.join_group(member.id, group.invite_code, consent_to_receive=True)
        details = self.app.group_details(member.id, joined.id)

        self.assertEqual("Study group", details.name)
        self.assertEqual({"Alice", "Bob"}, {participant.name for participant in details.members})
        self.assertTrue(next(p for p in details.members if p.id == member.id).consented_to_receive)

        reopened = HackYourMates(self.database_path)
        self.assertEqual(member.id, reopened.authenticate("bob@example.test", "battery horse correct").id)
        self.assertEqual({"Alice", "Bob"}, {participant.name for participant in reopened.group_details(member.id, joined.id).members})

    def test_learner_can_complete_the_lesson_without_an_exercise(self):
        learner = self.app.create_account("Casey", "casey@example.test", "learning is a long journey")
        lesson = self.app.learning_path(learner.id)[0]

        incorrect = self.app.answer_lesson(learner.id, lesson.slug, 0)
        self.assertFalse(incorrect.correct)
        self.assertFalse(incorrect.completed)

        correct = self.app.answer_lesson(learner.id, lesson.slug, lesson.correct_answer)
        self.assertTrue(correct.correct)
        self.assertTrue(correct.completed)
        self.assertTrue(self.app.learning_path(learner.id)[0].completed)
        self.assertTrue(HackYourMates(self.database_path).learning_path(learner.id)[0].completed)

    def test_launcher_sends_recipient_specific_emails_and_failures_are_independent(self):
        launcher = self.app.create_account("Alex", "alex@example.test", "a long demo password")
        first = self.app.create_account("Blair", "blair@example.test", "another long password")
        second = self.app.create_account("Cameron", "cameron@example.test", "third long password")
        group = self.app.create_group(launcher.id, "Friends", consent_to_receive=True)
        self.app.join_group(first.id, group.invite_code, consent_to_receive=True)
        self.app.join_group(second.id, group.invite_code, consent_to_receive=True)
        self.email_delivery.fail_for.add(second.email)

        exercise = self.app.launch_exercise(launcher.id, group.id, [first.id, second.id])

        self.assertEqual("partial", exercise.status)
        self.assertEqual({"sent", "failed"}, {recipient.delivery_status for recipient in exercise.recipients})
        self.assertEqual(2, len(self.email_delivery.attempted))
        first_message, second_message = self.email_delivery.attempted
        self.assertNotEqual(first_message.report_code, second_message.report_code)
        self.assertNotEqual(first_message.reveal_url, second_message.reveal_url)
        self.assertIn(first_message.report_code, first_message.text)
        self.assertIn("tuition", first_message.text.lower())
        self.assertNotIn("practice exercise", first_message.text.lower())
        self.assertNotIn("password", first_message.text.lower())

    def test_ai_copy_uses_group_context_once_and_app_adds_recipient_controls(self):
        generator = RecordingContentGenerator()
        app = HackYourMates(
            self.database_path,
            email_delivery=self.email_delivery,
            clock=self.clock,
            public_base_url="https://training.example.test",
            content_generator=generator,
        )
        launcher = app.create_account("Taylor", "taylor@example.test", "launcher password long")
        recipient = app.create_account("Uma", "uma@example.test", "recipient password long")
        group = app.create_group(launcher.id, "Weekend chess", "A local chess club that meets on Saturdays")
        app.join_group(recipient.id, group.invite_code, consent_to_receive=True)

        exercise = app.launch_exercise(launcher.id, group.id, [recipient.id])
        email = self.email_delivery.attempted[0]

        self.assertEqual([("Weekend chess", "A local chess club that meets on Saturdays")], generator.calls)
        self.assertEqual("ai", exercise.personalization_source)
        self.assertEqual("A tuition notice for the chess group", email.subject)
        self.assertIn("shared interest in chess", email.text)
        self.assertIn(email.reveal_url, email.text)
        self.assertIn(email.report_code, email.text)
        self.assertIn("Uma", email.text)
        self.assertNotIn("taylor@example.test", email.text)

    def test_ai_failure_uses_a_group_personalized_prepared_message(self):
        generator = RecordingContentGenerator(error=TimeoutError("generation timed out"))
        app = HackYourMates(
            self.database_path,
            email_delivery=self.email_delivery,
            clock=self.clock,
            content_generator=generator,
        )
        launcher = app.create_account("Vega", "vega@example.test", "launcher password long")
        recipient = app.create_account("Wren", "wren@example.test", "recipient password long")
        group = app.create_group(launcher.id, "Garden club")
        app.join_group(recipient.id, group.invite_code, consent_to_receive=True)

        exercise = app.launch_exercise(launcher.id, group.id, [recipient.id])

        self.assertEqual("template", exercise.personalization_source)
        self.assertIn("Garden club", self.email_delivery.attempted[0].subject)

    def test_launcher_cannot_select_themselves_or_a_non_member(self):
        launcher = self.app.create_account("Riley", "riley@example.test", "launcher password long")
        other = self.app.create_account("Sam", "sam@example.test", "another password long")
        group = self.app.create_group(launcher.id, "Small group")

        with self.assertRaises(InvalidInput):
            self.app.launch_exercise(launcher.id, group.id, [launcher.id])
        with self.assertRaises(InvalidInput):
            self.app.launch_exercise(launcher.id, group.id, [other.id])

    def test_recipient_can_report_their_own_exercise_once_before_clicking(self):
        launcher = self.app.create_account("Drew", "drew@example.test", "the launcher password")
        recipient = self.app.create_account("Eli", "eli@example.test", "the recipient password")
        group = self.app.create_group(launcher.id, "Book club")
        self.app.join_group(recipient.id, group.invite_code, consent_to_receive=True)
        self.app.launch_exercise(launcher.id, group.id, [recipient.id])
        code = self.email_delivery.attempted[0].report_code

        with self.assertRaises(AuthorizationError):
            self.app.report_exercise(launcher.id, code)

        first_report = self.app.report_exercise(recipient.id, code)
        repeated_report = self.app.report_exercise(recipient.id, code)

        self.assertEqual("reported", first_report.outcome)
        self.assertTrue(first_report.spotting_point_awarded)
        self.assertFalse(repeated_report.spotting_point_awarded)

    def test_click_reveals_the_lesson_and_late_reports_do_not_award_spotting_points(self):
        launcher = self.app.create_account("Fin", "fin@example.test", "launcher password long")
        recipient = self.app.create_account("Gray", "gray@example.test", "recipient password long")
        group = self.app.create_group(launcher.id, "Weekend crew")
        self.app.join_group(recipient.id, group.invite_code, consent_to_receive=True)
        self.app.launch_exercise(launcher.id, group.id, [recipient.id])
        code = self.email_delivery.attempted[0].report_code
        token = self.email_delivery.attempted[0].reveal_url.rsplit("/", 1)[1]

        reveal = self.app.reveal_exercise(token)
        repeated_reveal = self.app.reveal_exercise(token)
        late_report = self.app.report_exercise(recipient.id, code)

        self.assertEqual("Fin", reveal.launcher_name)
        self.assertEqual("university-link", reveal.lesson_slug)
        self.assertEqual(reveal, repeated_reveal)
        self.assertEqual("clicked", late_report.outcome)
        self.assertFalse(late_report.spotting_point_awarded)
        scores = {entry.name: entry for entry in self.app.group_results(launcher.id, group.id).leaderboard}
        self.assertEqual(1, scores["Fin"].launcher_points)
        self.assertEqual(0, scores["Gray"].spotting_points)

    def test_previewing_a_reveal_link_does_not_record_a_click(self):
        launcher = self.app.create_account("Lee", "lee@example.test", "launcher password long")
        recipient = self.app.create_account("Morgan", "morgan@example.test", "recipient password long")
        group = self.app.create_group(launcher.id, "Practice friends")
        self.app.join_group(recipient.id, group.invite_code, consent_to_receive=True)
        self.app.launch_exercise(launcher.id, group.id, [recipient.id])
        token = self.email_delivery.attempted[0].reveal_url.rsplit("/", 1)[1]

        preview = self.app.preview_exercise_reveal(token)
        pending = self.app.exercises_for_launcher(launcher.id, group.id)[0]
        scores_before_open = {entry.name: entry for entry in self.app.group_results(launcher.id, group.id).leaderboard}

        self.assertEqual("Lee", preview.launcher_name)
        self.assertEqual("pending", pending.recipients[0].outcome)
        self.assertEqual(0, scores_before_open["Lee"].launcher_points)

        self.app.reveal_exercise(token)
        scores_after_open = {entry.name: entry for entry in self.app.group_results(launcher.id, group.id).leaderboard}
        self.assertEqual(1, scores_after_open["Lee"].launcher_points)

    def test_reveal_link_get_is_read_only_and_confirmation_post_records_the_click(self):
        launcher = self.app.create_account("Nico", "nico@example.test", "launcher password long")
        recipient = self.app.create_account("Oak", "oak@example.test", "recipient password long")
        group = self.app.create_group(launcher.id, "Practice friends")
        self.app.join_group(recipient.id, group.invite_code, consent_to_receive=True)
        self.app.launch_exercise(launcher.id, group.id, [recipient.id])
        token = self.email_delivery.attempted[0].reveal_url.rsplit("/", 1)[1]

        server = ThreadingHTTPServer(("127.0.0.1", 0), make_handler(self.app))
        server.daemon_threads = True
        server_thread = Thread(target=server.serve_forever, daemon=True)
        server_thread.start()
        try:
            connection = HTTPConnection(*server.server_address)
            connection.request("GET", f"/exercise/{token}")
            preview_response = connection.getresponse()
            preview_body = preview_response.read().decode("utf-8")
            self.assertEqual(200, preview_response.status)
            self.assertIn(f'action="/exercise/{token}/reveal"', preview_body)
            self.assertNotIn("This was a simulation.", preview_body)
            self.assertEqual("pending", self.app.exercises_for_launcher(launcher.id, group.id)[0].recipients[0].outcome)

            connection.request("POST", f"/exercise/{token}/reveal", body="")
            reveal_response = connection.getresponse()
            reveal_body = reveal_response.read().decode("utf-8")
            self.assertEqual(200, reveal_response.status)
            self.assertIn("This was a simulation.", reveal_body)
            score = next(entry for entry in self.app.group_results(launcher.id, group.id).leaderboard if entry.account_id == launcher.id)
            self.assertEqual(1, score.launcher_points)
            connection.close()
        finally:
            server.shutdown()
            server.server_close()
            server_thread.join(timeout=2)

    def test_leaderboard_and_revealed_results_do_not_spoil_pending_recipients(self):
        launcher = self.app.create_account("Harper", "harper@example.test", "launcher password long")
        spotted = self.app.create_account("Indigo", "indigo@example.test", "spotted password long")
        clicked = self.app.create_account("Jordan", "jordan@example.test", "clicked password long")
        pending = self.app.create_account("Kai", "kai@example.test", "pending password long")
        group = self.app.create_group(launcher.id, "Practice group", consent_to_receive=True)
        self.app.join_group(spotted.id, group.invite_code, consent_to_receive=True)
        self.app.join_group(clicked.id, group.invite_code, consent_to_receive=True)
        self.app.join_group(pending.id, group.invite_code, consent_to_receive=True)
        exercise = self.app.launch_exercise(launcher.id, group.id, [spotted.id, clicked.id, pending.id])
        messages = {message.recipient_email: message for message in self.email_delivery.attempted}
        self.app.report_exercise(spotted.id, messages[spotted.email].report_code)
        self.app.reveal_exercise(messages[clicked.email].reveal_url.rsplit("/", 1)[1])

        with self.assertRaises(AuthorizationError):
            self.app.exercise_results(pending.id, exercise.id)

        revealed = self.app.exercise_results(spotted.id, exercise.id)
        launcher_view = self.app.exercise_results(launcher.id, exercise.id)
        scoreboard = self.app.group_results(spotted.id, group.id)
        points = {entry.name: (entry.spotting_points, entry.launcher_points, entry.total_points) for entry in scoreboard.leaderboard}

        self.assertEqual("Harper", revealed.launcher_name)
        self.assertEqual({"Indigo", "Jordan"}, {recipient.name for recipient in revealed.recipients})
        self.assertEqual(3, len(launcher_view.recipients))
        self.assertEqual((1, 0, 1), points["Indigo"])
        self.assertEqual((0, 1, 1), points["Harper"])
        self.assertEqual("Harper", scoreboard.leaderboard[0].name)

    def test_scheduled_exercise_waits_until_due_and_unanswered_recipients_remain_pending(self):
        launcher = self.app.create_account("Lee", "lee@example.test", "launcher password long")
        first = self.app.create_account("Morgan", "morgan@example.test", "first password long here")
        second = self.app.create_account("Nico", "nico@example.test", "second password long here")
        group = self.app.create_group(launcher.id, "Evening group")
        self.app.join_group(first.id, group.invite_code, consent_to_receive=True)
        self.app.join_group(second.id, group.invite_code, consent_to_receive=True)
        send_at = self.clock() + timedelta(minutes=10)

        exercise = self.app.launch_exercise(launcher.id, group.id, [first.id, second.id], scheduled_for=send_at)
        self.clock.advance(minutes=9)
        sent_early = self.app.process_due_exercises()
        self.clock.advance(minutes=1)
        sent_at_time = self.app.process_due_exercises()
        self.clock.advance(days=30)
        sent_reminder = self.app.process_due_exercises()
        results = self.app.exercise_results(launcher.id, exercise.id)

        self.assertEqual("scheduled", exercise.status)
        self.assertEqual(0, sent_early)
        self.assertEqual(1, sent_at_time)
        self.assertEqual(0, sent_reminder)
        self.assertEqual(2, len(self.email_delivery.attempted))
        self.assertTrue(all(recipient.delivery_status == "sent" for recipient in results.recipients))
        self.assertTrue(all(recipient.outcome == "pending" for recipient in results.recipients))


if __name__ == "__main__":
    unittest.main()
