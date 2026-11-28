import re
import tempfile
import unittest
from datetime import datetime, timedelta, timezone
from http.client import HTTPConnection
from http.server import ThreadingHTTPServer
from pathlib import Path
from threading import Thread
from urllib.parse import urlencode

from hackyourmates.application import HackYourMates
from hackyourmates.content_generation import ExerciseEmailContent
from hackyourmates.errors import AuthorizationError, ConsentRequired, InvalidInput, NotFound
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

    def _right_answers(self, lesson):
        return {index: question.answers for index, question in enumerate(lesson.questions)}

    def _wrong_answers(self, lesson):
        wrong = {}
        for index, question in enumerate(lesson.questions):
            options = range(len(question.options))
            wrong[index] = next((o,) for o in options if (o,) != tuple(question.answers))
        return wrong

    def test_learner_can_complete_the_lesson_without_an_exercise(self):
        learner = self.app.create_account("Casey", "casey@example.test", "learning is a long journey")
        lesson = self.app.learning_path(learner.id)[0]
        self.assertGreaterEqual(len(lesson.questions), 3)

        incorrect = self.app.answer_lesson(learner.id, lesson.slug, self._wrong_answers(lesson))
        self.assertFalse(incorrect.correct)
        self.assertFalse(incorrect.completed)
        self.assertEqual(0, incorrect.score)

        correct = self.app.answer_lesson(learner.id, lesson.slug, self._right_answers(lesson))
        self.assertTrue(correct.correct)
        self.assertTrue(correct.completed)
        self.assertEqual(correct.total, correct.score)
        self.assertTrue(self.app.learning_path(learner.id)[0].completed)
        self.assertTrue(HackYourMates(self.database_path).learning_path(learner.id)[0].completed)

    def test_partially_correct_lesson_is_not_completed_and_all_questions_are_required(self):
        learner = self.app.create_account("Eli", "eli@example.test", "learning is a long journey")
        lesson = self.app.learning_path(learner.id)[0]
        answers = self._right_answers(lesson)
        answers[0] = self._wrong_answers(lesson)[0]

        partial = self.app.answer_lesson(learner.id, lesson.slug, answers)
        self.assertFalse(partial.completed)
        self.assertEqual(len(lesson.questions) - 1, partial.score)
        self.assertFalse(partial.results[0].correct)
        self.assertTrue(all(result.correct for result in partial.results[1:]))

        del answers[1]
        with self.assertRaises(InvalidInput):
            self.app.answer_lesson(learner.id, lesson.slug, answers)

    def test_learning_path_has_progressive_chapters_with_reviews_and_expert_ai_topics(self):
        learner = self.app.create_account("Dana", "dana@example.test", "learning is a long journey")
        chapters = self.app.learning_chapters(learner.id)
        self.assertEqual(["Beginner", "Beginner", "Intermediate", "Expert"], [c.level for c in chapters])
        for chapter in chapters:
            self.assertTrue(chapter.lessons[-1].is_review)
            self.assertGreaterEqual(len(chapter.lessons[-1].questions), len(chapter.lessons) - 1)
        self.assertGreater(len(chapters[1].lessons[-1].questions), len(chapters[0].lessons[-1].questions) - 1)
        slugs = [lesson.slug for lesson in self.app.learning_path(learner.id)]
        self.assertEqual(len(slugs), len(set(slugs)))
        self.assertTrue({"voice-cloning", "face-cloning"} <= set(slugs))

        for lesson in self.app.learning_path(learner.id):
            self.assertFalse(lesson.completed)
            self.assertTrue(all(len(q.options) >= 2 for q in lesson.questions))
            self.assertFalse(self.app.answer_lesson(learner.id, lesson.slug, self._wrong_answers(lesson)).completed)
            self.assertTrue(self.app.answer_lesson(learner.id, lesson.slug, self._right_answers(lesson)).completed)
        self.assertTrue(all(lesson.completed for lesson in self.app.learning_path(learner.id)))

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

    def test_learn_and_practice_tabs_lead_to_the_attack_screen(self):
        server = ThreadingHTTPServer(("127.0.0.1", 0), make_handler(self.app))
        server.daemon_threads = True
        server_thread = Thread(target=server.serve_forever, daemon=True)
        server_thread.start()
        try:
            connection = HTTPConnection(*server.server_address)

            def request(method, path, body=None, cookie=None):
                headers = {"Content-Type": "application/x-www-form-urlencoded"}
                if cookie:
                    headers["Cookie"] = cookie
                connection.request(method, path, body=body and urlencode(body), headers=headers)
                response = connection.getresponse()
                return response, response.read().decode("utf-8")

            response, _ = request("POST", "/register", {"name": "Quinn", "email": "quinn@example.test", "password": "a long tab password"})
            cookie = response.getheader("Set-Cookie").split(";", 1)[0]
            _, learn = request("GET", "/", cookie=cookie)
            self.assertIn('class="modules"', learn)
            self.assertIn('href="/lesson?slug=university-link"', learn)
            self.assertIn('href="/practice"', learn)
            self.assertNotIn('action="/exercises/report"', learn)

            _, empty_practice = request("GET", "/practice", cookie=cookie)
            self.assertIn('href="/groups/new#create"', empty_practice)
            self.assertIn('action="/exercises/report"', empty_practice)
            csrf = re.search(r'name="csrf_token" value="([^"]+)"', empty_practice).group(1)

            response, _ = request("POST", "/groups/create", {"csrf_token": csrf, "name": "Tab testers"}, cookie)
            self.assertEqual(303, response.status)
            location = response.getheader("Location")
            self.assertTrue(location.startswith("/practice?"))
            group = self.app.groups_for(self.app.authenticate("quinn@example.test", "a long tab password").id)[0]

            _, practice = request("GET", location, cookie=cookie)
            self.assertIn("Ranking", practice)
            self.assertIn(f'href="/practice/attack?group={group.id}"', practice)
            self.assertIn('action="/exercises/report"', practice)

            _, attack = request("GET", f"/practice/attack?group={group.id}", cookie=cookie)
            self.assertIn('action="/exercises/launch"', attack)
            self.assertIn("Nobody else in this group has agreed", attack)
            self.assertIn('action="/exercises/test"', attack)
            self.assertIn("quinn@example.test", attack)

            response, _ = request("POST", "/exercises/test", {"csrf_token": csrf, "group_id": group.id}, cookie)
            self.assertEqual(303, response.status)
            self.assertEqual("quinn@example.test", self.email_delivery.attempted[-1].recipient_email)
            _, practice_after_test = request("GET", response.getheader("Location"), cookie=cookie)
            self.assertIn("Test email sent to you.", practice_after_test)
            self.assertIn("pill-test", practice_after_test)

            response, attack_error = request("POST", "/exercises/launch", {"csrf_token": csrf, "group_id": group.id}, cookie)
            self.assertEqual(400, response.status)
            self.assertIn('action="/exercises/launch"', attack_error)
            connection.close()
        finally:
            server.shutdown()
            server.server_close()
            server_thread.join(timeout=2)

    def test_test_send_reaches_the_launcher_and_never_awards_points(self):
        launcher = self.app.create_account("Pat", "pat@example.test", "launcher password long")
        mate = self.app.create_account("Remy", "remy@example.test", "mate password long here")
        group = self.app.create_group(launcher.id, "Solo testers")
        self.app.join_group(mate.id, group.invite_code, consent_to_receive=True)

        reported = self.app.send_test_exercise(launcher.id, group.id)
        report_email = self.email_delivery.attempted[-1]
        clicked = self.app.send_test_exercise(launcher.id, group.id)
        reveal_token = self.email_delivery.attempted[-1].reveal_url.rsplit("/", 1)[1]

        self.assertTrue(reported.is_test)
        self.assertEqual("pat@example.test", report_email.recipient_email)
        self.assertEqual([launcher.id], [recipient.account_id for recipient in clicked.recipients])
        report = self.app.report_exercise(launcher.id, report_email.report_code)
        self.app.reveal_exercise(reveal_token)
        self.assertEqual("reported", report.outcome)
        self.assertFalse(report.spotting_point_awarded)
        self.assertTrue(all(entry.total_points == 0 for entry in self.app.group_results(launcher.id, group.id).leaderboard))
        self.assertEqual(2, len(self.app.attack_log(launcher.id, group.id)))
        self.assertEqual((), self.app.attack_log(mate.id, group.id))

    def test_attack_log_shows_resolved_attacks_to_the_group_and_hides_pending_ones(self):
        launcher = self.app.create_account("Sky", "sky@example.test", "launcher password long")
        spotter = self.app.create_account("Tam", "tam@example.test", "spotter password long")
        clicker = self.app.create_account("Uri", "uri@example.test", "clicker password long")
        waiting = self.app.create_account("Val", "val@example.test", "waiting password long")
        bystander = self.app.create_account("Wes", "wes@example.test", "bystander password long")
        group = self.app.create_group(launcher.id, "Log group")
        for member in (spotter, clicker, waiting, bystander):
            self.app.join_group(member.id, group.invite_code, consent_to_receive=True)
        self.app.launch_exercise(launcher.id, group.id, [spotter.id, clicker.id, waiting.id])
        messages = {message.recipient_email: message for message in self.email_delivery.attempted}
        self.app.report_exercise(spotter.id, messages[spotter.email].report_code)
        self.app.reveal_exercise(messages[clicker.email].reveal_url.rsplit("/", 1)[1])

        def outcomes(viewer):
            return {(entry.launcher_name, entry.recipient_name, entry.outcome) for entry in self.app.attack_log(viewer.id, group.id)}

        resolved = {("Sky", "Tam", "reported"), ("Sky", "Uri", "clicked")}
        self.assertEqual(resolved, outcomes(bystander))
        self.assertEqual(resolved, outcomes(waiting))
        self.assertEqual(resolved | {("Sky", "Val", "pending")}, outcomes(launcher))
        outsider = self.app.create_account("Xan", "xan@example.test", "outsider password long")
        with self.assertRaises(NotFound):
            self.app.attack_log(outsider.id, group.id)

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
