from dataclasses import dataclass
from datetime import datetime, timezone
import hashlib
import hmac
import secrets

from .database import Database
from .content_generation import (
    ExerciseEmailContent,
    PreparedExerciseContentGenerator,
)
from .email_delivery import EmailDeliveryNotConfigured, ExerciseEmail
from .lessons import CHAPTERS, LESSONS
from .errors import AuthorizationError, ConsentRequired, InvalidInput, NotFound


def _now():
    return datetime.now(timezone.utc)


def _timestamp(value):
    return value.astimezone(timezone.utc).isoformat(timespec="seconds")


def _new_password_hash(password):
    salt = secrets.token_bytes(16)
    digest = hashlib.pbkdf2_hmac("sha256", password.encode(), salt, 210_000)
    return f"pbkdf2_sha256${salt.hex()}${digest.hex()}"


def _password_matches(password, encoded):
    if not isinstance(password, str):
        return False
    try:
        algorithm, salt_hex, digest_hex = encoded.split("$", 2)
        if algorithm != "pbkdf2_sha256":
            return False
        candidate = hashlib.pbkdf2_hmac("sha256", password.encode(), bytes.fromhex(salt_hex), 210_000)
        return hmac.compare_digest(candidate.hex(), digest_hex)
    except (ValueError, TypeError):
        return False


@dataclass(frozen=True)
class Account:
    id: int
    name: str
    email: str


@dataclass(frozen=True)
class Group:
    id: int
    name: str
    description: str
    invite_code: str


@dataclass(frozen=True)
class Participant:
    id: int
    name: str
    consented_to_receive: bool


@dataclass(frozen=True)
class GroupDetails:
    id: int
    name: str
    description: str
    invite_code: str
    members: tuple[Participant, ...]


@dataclass(frozen=True)
class Question:
    kind: str
    prompt: str
    scene: tuple | None
    options: tuple[str, ...]
    answers: tuple[int, ...]


@dataclass(frozen=True)
class Lesson:
    slug: str
    title: str
    content: tuple[str, ...]
    questions: tuple[Question, ...]
    completed: bool
    icon: str = "book"
    level: str = "Beginner"
    chapter_slug: str = ""
    is_review: bool = False


@dataclass(frozen=True)
class Chapter:
    slug: str
    number: int
    title: str
    blurb: str
    level: str
    lessons: tuple[Lesson, ...]


@dataclass(frozen=True)
class QuestionResult:
    correct: bool
    selected: tuple[int, ...]
    explanation: str


@dataclass(frozen=True)
class LessonAnswer:
    correct: bool
    completed: bool
    feedback: str
    results: tuple[QuestionResult, ...] = ()
    score: int = 0
    total: int = 0


@dataclass(frozen=True)
class ExerciseRecipient:
    id: int
    account_id: int
    name: str
    delivery_status: str
    delivery_error: str | None
    outcome: str


@dataclass(frozen=True)
class Exercise:
    id: int
    group_id: int
    scenario_title: str
    scheduled_for: str
    status: str
    personalization_source: str
    recipients: tuple[ExerciseRecipient, ...]
    is_test: bool = False


@dataclass(frozen=True)
class ReportResult:
    outcome: str
    spotting_point_awarded: bool
    lesson_slug: str


@dataclass(frozen=True)
class RevealResult:
    exercise_id: int
    scenario_title: str
    launcher_name: str
    lesson_slug: str


@dataclass(frozen=True)
class ScoreEntry:
    rank: int
    account_id: int
    name: str
    spotting_points: int
    launcher_points: int
    total_points: int


@dataclass(frozen=True)
class GroupResults:
    group_id: int
    group_name: str
    leaderboard: tuple[ScoreEntry, ...]


@dataclass(frozen=True)
class AttackLogEntry:
    exercise_id: int
    launcher_id: int
    launcher_name: str
    recipient_id: int
    recipient_name: str
    delivery_status: str
    outcome: str
    happened_at: str
    is_test: bool


@dataclass(frozen=True)
class ResultRecipient:
    account_id: int
    name: str
    delivery_status: str
    outcome: str


@dataclass(frozen=True)
class ExerciseDetails:
    id: int
    group_id: int
    scenario_title: str
    launcher_name: str
    recipients: tuple[ResultRecipient, ...]


LESSONS_BY_SLUG = {lesson["slug"]: lesson for lesson in LESSONS}
UNIVERSITY_LESSON = LESSONS[0]

UNIVERSITY_SCENARIO = {
    "slug": "university-tuition-credit",
    "title": "University tuition credit offer",
}


class HackYourMates:
    """Application interface for the demo's account, group, learning, and exercise flows."""

    def __init__(
        self,
        database_path,
        email_delivery=None,
        clock=_now,
        public_base_url="http://localhost:8000",
        content_generator=None,
    ):
        self.database = Database(database_path)
        self.database.initialize()
        self.email_delivery = email_delivery
        self.clock = clock
        self.public_base_url = public_base_url.rstrip("/")
        self.fallback_content_generator = PreparedExerciseContentGenerator()
        self.content_generator = content_generator or self.fallback_content_generator
        self._backfill_legacy_exercise_messages()

    def _group_email_content(self, group_name, group_description):
        try:
            content = self.content_generator.generate(group_name, group_description)
            if not isinstance(content, ExerciseEmailContent) or content.source not in {"ai", "template"}:
                raise ValueError("The content generator returned an invalid result.")
            return content
        except Exception:
            return self.fallback_content_generator.generate(group_name, group_description)

    def _backfill_legacy_exercise_messages(self):
        with self.database.connection() as connection:
            rows = connection.execute(
                "SELECT e.id, e.created_at, g.name FROM exercises e "
                "JOIN groups g ON g.id = e.group_id "
                "LEFT JOIN exercise_messages m ON m.exercise_id = e.id "
                "WHERE m.exercise_id IS NULL"
            ).fetchall()
            for row in rows:
                content = self.fallback_content_generator.generate(row["name"])
                connection.execute(
                    "INSERT INTO exercise_messages(exercise_id, subject, body, personalization_source, created_at) "
                    "VALUES (?, ?, ?, 'template', ?)",
                    (row["id"], content.subject, content.body, row["created_at"]),
                )

    def create_account(self, name, email, password):
        name = (name or "").strip()
        email = (email or "").strip().lower()
        if not name or not email or "@" not in email or len(name) > 80:
            raise InvalidInput("Enter your name and a valid email address.")
        if len(password or "") < 12:
            raise InvalidInput("Use a password with at least 12 characters.")
        now = _timestamp(self.clock())
        try:
            with self.database.connection() as connection:
                cursor = connection.execute(
                    "INSERT INTO accounts(display_name, email, password_hash, created_at) VALUES (?, ?, ?, ?)",
                    (name, email, _new_password_hash(password), now),
                )
                return Account(cursor.lastrowid, name, email)
        except Exception as error:
            if "UNIQUE constraint failed: accounts.email" in str(error):
                raise InvalidInput("An account with that email address already exists.") from error
            raise

    def account(self, account_id):
        with self.database.connection() as connection:
            row = connection.execute(
                "SELECT id, display_name, email FROM accounts WHERE id = ?", (account_id,)
            ).fetchone()
        if row is None:
            raise NotFound("Account not found.")
        return Account(row["id"], row["display_name"], row["email"])

    def authenticate(self, email, password):
        with self.database.connection() as connection:
            row = connection.execute(
                "SELECT id, display_name, email, password_hash FROM accounts WHERE email = ? COLLATE NOCASE",
                ((email or "").strip(),),
            ).fetchone()
        if row is None or not _password_matches(password, row["password_hash"]):
            return None
        return Account(row["id"], row["display_name"], row["email"])

    def create_group(self, owner_id, name, description="", consent_to_receive=False):
        name = (name or "").strip()
        description = (description or "").strip()
        if not name or len(name) > 80 or len(description) > 500:
            raise InvalidInput("Enter a group name of at most 80 characters and a description of at most 500 characters.")
        invite_code = secrets.token_urlsafe(8).replace("-", "").replace("_", "")[:10].upper()
        now = _timestamp(self.clock())
        with self.database.connection() as connection:
            account = connection.execute("SELECT id FROM accounts WHERE id = ?", (owner_id,)).fetchone()
            if account is None:
                raise NotFound("Account not found.")
            cursor = connection.execute(
                "INSERT INTO groups(name, description, invite_code, created_by, created_at) VALUES (?, ?, ?, ?, ?)",
                (name, description, invite_code, owner_id, now),
            )
            group_id = cursor.lastrowid
            consented_at = now if consent_to_receive else None
            connection.execute(
                "INSERT INTO memberships(group_id, account_id, consented_at) VALUES (?, ?, ?)",
                (group_id, owner_id, consented_at),
            )
        return Group(group_id, name, description, invite_code)

    def join_group(self, account_id, invite_code, consent_to_receive):
        with self.database.connection() as connection:
            group = connection.execute(
                "SELECT id, name, description, invite_code FROM groups WHERE invite_code = ? COLLATE NOCASE",
                ((invite_code or "").strip(),),
            ).fetchone()
            if group is None:
                raise NotFound("That invite code is not valid.")
            account = connection.execute("SELECT id FROM accounts WHERE id = ?", (account_id,)).fetchone()
            if account is None:
                raise NotFound("Account not found.")
            if not consent_to_receive:
                raise ConsentRequired("Accept the simulated-exercise consent before joining this group.")
            now = _timestamp(self.clock())
            connection.execute(
                "INSERT INTO memberships(group_id, account_id, consented_at) VALUES (?, ?, ?) "
                "ON CONFLICT(group_id, account_id) DO UPDATE SET consented_at = excluded.consented_at",
                (group["id"], account_id, now),
            )
        return Group(group["id"], group["name"], group["description"], group["invite_code"])

    def group_details(self, account_id, group_id):
        with self.database.connection() as connection:
            group = connection.execute(
                "SELECT g.id, g.name, g.description, g.invite_code FROM groups g "
                "JOIN memberships mine ON mine.group_id = g.id "
                "WHERE g.id = ? AND mine.account_id = ?",
                (group_id, account_id),
            ).fetchone()
            if group is None:
                raise NotFound("Group not found.")
            rows = connection.execute(
                "SELECT a.id, a.display_name, m.consented_at FROM memberships m "
                "JOIN accounts a ON a.id = m.account_id WHERE m.group_id = ? ORDER BY a.display_name COLLATE NOCASE",
                (group_id,),
            ).fetchall()
        members = tuple(
            Participant(row["id"], row["display_name"], row["consented_at"] is not None)
            for row in rows
        )
        return GroupDetails(group["id"], group["name"], group["description"], group["invite_code"], members)

    def groups_for(self, account_id):
        with self.database.connection() as connection:
            rows = connection.execute(
                "SELECT g.id, g.name, g.description, g.invite_code FROM groups g "
                "JOIN memberships m ON m.group_id = g.id WHERE m.account_id = ? ORDER BY g.name COLLATE NOCASE",
                (account_id,),
            ).fetchall()
        return tuple(Group(row["id"], row["name"], row["description"], row["invite_code"]) for row in rows)

    def consent_to_receive(self, account_id, group_id):
        with self.database.connection() as connection:
            result = connection.execute(
                "UPDATE memberships SET consented_at = ? WHERE account_id = ? AND group_id = ?",
                (_timestamp(self.clock()), account_id, group_id),
            )
            if result.rowcount == 0:
                raise NotFound("Group membership not found.")

    def exercises_for_launcher(self, account_id, group_id):
        with self.database.connection() as connection:
            rows = connection.execute(
                "SELECT id FROM exercises WHERE group_id = ? AND launcher_id = ? ORDER BY created_at DESC, id DESC",
                (group_id, account_id),
            ).fetchall()
        return tuple(self._exercise_snapshot(row["id"]) for row in rows)

    def visible_exercise_ids(self, account_id, group_id):
        with self.database.connection() as connection:
            member = connection.execute(
                "SELECT 1 FROM memberships WHERE group_id = ? AND account_id = ?",
                (group_id, account_id),
            ).fetchone()
            if member is None:
                raise NotFound("Group not found.")
            rows = connection.execute(
                "SELECT e.id FROM exercises e WHERE e.group_id = ? AND "
                "(e.launcher_id = ? OR EXISTS (SELECT 1 FROM exercise_recipients r WHERE r.exercise_id = e.id "
                "AND r.account_id = ? AND (r.reported_at IS NOT NULL OR r.clicked_at IS NOT NULL))) "
                "ORDER BY e.created_at DESC, e.id DESC",
                (group_id, account_id, account_id),
            ).fetchall()
        return tuple(row["id"] for row in rows)

    def learning_chapters(self, account_id):
        with self.database.connection() as connection:
            account = connection.execute("SELECT id FROM accounts WHERE id = ?", (account_id,)).fetchone()
            if account is None:
                raise NotFound("Account not found.")
            rows = connection.execute(
                "SELECT lesson_slug FROM lesson_completions WHERE account_id = ?",
                (account_id,),
            ).fetchall()
        completed = {row["lesson_slug"] for row in rows}
        chapters = []
        for chapter in CHAPTERS:
            lessons = tuple(
                Lesson(
                    lesson["slug"], lesson["title"], lesson["content"],
                    tuple(
                        Question(q["kind"], q["prompt"], q["scene"], q["options"], q["answers"])
                        for q in lesson["questions"]
                    ),
                    lesson["slug"] in completed, lesson["icon"], chapter["level"], chapter["slug"],
                    lesson["slug"].endswith("-review") and lesson["title"] == "Chapter review",
                )
                for lesson in chapter["lessons"]
            )
            chapters.append(
                Chapter(chapter["slug"], chapter["number"], chapter["title"], chapter["blurb"], chapter["level"], lessons)
            )
        return tuple(chapters)

    def learning_path(self, account_id):
        return tuple(lesson for chapter in self.learning_chapters(account_id) for lesson in chapter.lessons)

    def answer_lesson(self, account_id, lesson_slug, answers):
        """Grade every question of a lesson. `answers` maps question index to the selected option indexes."""
        lesson = LESSONS_BY_SLUG.get(lesson_slug)
        if lesson is None:
            raise NotFound("Lesson not found.")
        questions = lesson["questions"]
        results = []
        for index, question in enumerate(questions):
            raw = (answers or {}).get(index, ())
            if isinstance(raw, (str, int)):
                raw = (raw,)
            try:
                selected = tuple(sorted({int(value) for value in raw}))
            except (TypeError, ValueError) as error:
                raise InvalidInput("Choose one of the lesson answers.") from error
            if not selected or any(not 0 <= value < len(question["options"]) for value in selected):
                raise InvalidInput("Answer every question before checking.")
            correct = selected == tuple(sorted(question["answers"]))
            prefix = "Correct. " if correct else "Not quite. "
            results.append(QuestionResult(correct, selected, prefix + question["explanation"]))
        score = sum(1 for result in results if result.correct)
        all_correct = score == len(results)
        now = _timestamp(self.clock())
        with self.database.connection() as connection:
            account = connection.execute("SELECT id FROM accounts WHERE id = ?", (account_id,)).fetchone()
            if account is None:
                raise NotFound("Account not found.")
            if all_correct:
                connection.execute(
                    "INSERT OR IGNORE INTO lesson_completions(account_id, lesson_slug, completed_at) VALUES (?, ?, ?)",
                    (account_id, lesson_slug, now),
                )
            completed = connection.execute(
                "SELECT 1 FROM lesson_completions WHERE account_id = ? AND lesson_slug = ?",
                (account_id, lesson_slug),
            ).fetchone() is not None
        feedback = (
            f"{score} of {len(results)} correct. Lesson complete."
            if all_correct
            else f"{score} of {len(results)} correct. Fix the marked questions and check again."
        )
        return LessonAnswer(all_correct, completed, feedback, tuple(results), score, len(results))

    def launch_exercise(
        self,
        launcher_id,
        group_id,
        recipient_ids,
        scheduled_for=None,
        scenario_slug=UNIVERSITY_SCENARIO["slug"],
    ):
        recipient_ids = list(recipient_ids or [])
        if not recipient_ids or len(recipient_ids) != len(set(recipient_ids)):
            raise InvalidInput("Choose one or more different group members.")
        if scenario_slug != UNIVERSITY_SCENARIO["slug"]:
            raise NotFound("Scenario not found.")
        now = self.clock()
        if scheduled_for is None:
            send_at = now
        else:
            if scheduled_for.tzinfo is None or scheduled_for.utcoffset() is None:
                raise InvalidInput("Choose a scheduled time with a time zone.")
            send_at = scheduled_for.astimezone(timezone.utc)
            if send_at <= now.astimezone(timezone.utc):
                raise InvalidInput("Choose a time in the future, or send the exercise now.")
        now_text = _timestamp(now)
        scheduled_text = _timestamp(send_at)
        initial_status = "sending" if scheduled_for is None else "scheduled"
        initial_delivery_status = "pending" if scheduled_for is None else "scheduled"

        with self.database.connection() as connection:
            group = connection.execute(
                "SELECT g.name, g.description FROM groups g JOIN memberships m ON m.group_id = g.id "
                "WHERE g.id = ? AND m.account_id = ?",
                (group_id, launcher_id),
            ).fetchone()
            if group is None:
                raise NotFound("Group not found.")
            placeholders = ",".join("?" for _ in recipient_ids)
            selected = connection.execute(
                f"SELECT a.id, m.consented_at FROM memberships m "
                f"JOIN accounts a ON a.id = m.account_id WHERE m.group_id = ? AND a.id IN ({placeholders})",
                (group_id, *recipient_ids),
            ).fetchall()
        selected_by_id = {row["id"]: row for row in selected}
        if len(selected_by_id) != len(recipient_ids):
            raise InvalidInput("Choose recipients who belong to this group; you cannot send an exercise to yourself.")
        if launcher_id in selected_by_id:
            raise InvalidInput("You cannot send an exercise to yourself.")
        if any(row["consented_at"] is None for row in selected):
            raise ConsentRequired("Only group members who agreed to receive exercises can be selected.")

        exercise_id = self._create_exercise(
            group, group_id, launcher_id, recipient_ids, scheduled_text, initial_status, initial_delivery_status, now_text
        )
        if scheduled_for is None:
            self._deliver_exercise(exercise_id)
        return self._exercise_snapshot(exercise_id)

    def send_test_exercise(self, account_id, group_id):
        """Send the group's exercise email to the account's own address. Test sends never award points."""
        now_text = _timestamp(self.clock())
        with self.database.connection() as connection:
            group = connection.execute(
                "SELECT g.name, g.description FROM groups g JOIN memberships m ON m.group_id = g.id "
                "WHERE g.id = ? AND m.account_id = ?",
                (group_id, account_id),
            ).fetchone()
        if group is None:
            raise NotFound("Group not found.")
        exercise_id = self._create_exercise(
            group, group_id, account_id, [account_id], now_text, "sending", "pending", now_text, is_test=True
        )
        self._deliver_exercise(exercise_id)
        return self._exercise_snapshot(exercise_id)

    def _create_exercise(
        self, group, group_id, launcher_id, recipient_ids, scheduled_text, initial_status, initial_delivery_status,
        now_text, is_test=False,
    ):
        content = self._group_email_content(group["name"], group["description"])
        with self.database.connection() as connection:
            cursor = connection.execute(
                "INSERT INTO exercises(group_id, launcher_id, scenario_slug, scheduled_for, status, created_at, is_test) "
                "VALUES (?, ?, ?, ?, ?, ?, ?)",
                (group_id, launcher_id, UNIVERSITY_SCENARIO["slug"], scheduled_text, initial_status, now_text, int(is_test)),
            )
            exercise_id = cursor.lastrowid
            connection.execute(
                "INSERT INTO exercise_messages(exercise_id, subject, body, personalization_source, created_at) "
                "VALUES (?, ?, ?, ?, ?)",
                (exercise_id, content.subject, content.body, content.source, now_text),
            )
            for recipient_id in recipient_ids:
                connection.execute(
                    "INSERT INTO exercise_recipients(exercise_id, account_id, report_code, reveal_token, delivery_status) "
                    "VALUES (?, ?, ?, ?, ?)",
                    (exercise_id, recipient_id, secrets.token_hex(5).upper(), secrets.token_urlsafe(32), initial_delivery_status),
                )
        return exercise_id

    def process_due_exercises(self):
        now_text = _timestamp(self.clock())
        with self.database.connection() as connection:
            connection.execute("BEGIN IMMEDIATE")
            due = connection.execute(
                "SELECT id FROM exercises WHERE status = 'scheduled' AND scheduled_for <= ? ORDER BY scheduled_for, id",
                (now_text,),
            ).fetchall()
            exercise_ids = [row["id"] for row in due]
            for exercise_id in exercise_ids:
                connection.execute("UPDATE exercises SET status = 'sending' WHERE id = ?", (exercise_id,))
                connection.execute(
                    "UPDATE exercise_recipients SET delivery_status = 'pending' WHERE exercise_id = ? AND delivery_status = 'scheduled'",
                    (exercise_id,),
                )
        for exercise_id in exercise_ids:
            self._deliver_exercise(exercise_id)
        return len(exercise_ids)

    def _deliver_exercise(self, exercise_id):
        with self.database.connection() as connection:
            rows = connection.execute(
                "SELECT e.id, launcher.display_name AS launcher_name, m.subject AS message_subject, "
                "m.body AS message_body, r.id AS recipient_id, r.report_code, r.reveal_token, "
                "recipient.display_name AS recipient_name, recipient.email "
                "FROM exercises e JOIN accounts launcher ON launcher.id = e.launcher_id "
                "JOIN exercise_messages m ON m.exercise_id = e.id "
                "JOIN exercise_recipients r ON r.exercise_id = e.id "
                "JOIN accounts recipient ON recipient.id = r.account_id "
                "WHERE e.id = ? AND r.delivery_status = 'pending' ORDER BY r.id",
                (exercise_id,),
            ).fetchall()
        for row in rows:
            reveal_url = f"{self.public_base_url}/exercise/{row['reveal_token']}"
            email = ExerciseEmail(
                row["email"],
                row["recipient_name"],
                row["launcher_name"],
                row["report_code"],
                reveal_url,
                "".join((
                    f"Hello {row['recipient_name']},\n\n",
                    f"{row['message_body']}\n\n",
                    f"Review the notice: {reveal_url}\n\n",
                    "You can verify the offer through contact details on the university's official website.\n\n",
                    "---\n",
                    f"Reference code: {row['report_code']}\n",
                )),
                subject=row["message_subject"],
            )
            try:
                if self.email_delivery is None:
                    raise EmailDeliveryNotConfigured("Email delivery is not configured.")
                self.email_delivery.send(email)
                with self.database.connection() as connection:
                    connection.execute(
                        "UPDATE exercise_recipients SET delivery_status = 'sent', delivered_at = ? WHERE id = ?",
                        (_timestamp(self.clock()), row["recipient_id"]),
                    )
            except Exception as error:
                with self.database.connection() as connection:
                    connection.execute(
                        "UPDATE exercise_recipients SET delivery_status = 'failed', delivery_error = ? WHERE id = ?",
                        ("Email delivery failed.", row["recipient_id"]),
                    )
        with self.database.connection() as connection:
            counts = connection.execute(
                "SELECT delivery_status, COUNT(*) AS count FROM exercise_recipients WHERE exercise_id = ? GROUP BY delivery_status",
                (exercise_id,),
            ).fetchall()
            delivery_counts = {row["delivery_status"]: row["count"] for row in counts}
            sent = delivery_counts.get("sent", 0)
            failed = delivery_counts.get("failed", 0)
            status = "sent" if sent and not failed else "partial" if sent else "failed"
            connection.execute("UPDATE exercises SET status = ? WHERE id = ?", (status, exercise_id))

    def _exercise_snapshot(self, exercise_id):
        with self.database.connection() as connection:
            exercise = connection.execute(
                "SELECT e.id, e.group_id, e.scheduled_for, e.status, e.is_test, "
                "COALESCE(m.personalization_source, 'template') AS personalization_source "
                "FROM exercises e LEFT JOIN exercise_messages m ON m.exercise_id = e.id WHERE e.id = ?",
                (exercise_id,),
            ).fetchone()
            if exercise is None:
                raise NotFound("Exercise not found.")
            rows = connection.execute(
                "SELECT r.id, r.account_id, r.delivery_status, r.delivery_error, "
                "r.outcome, a.display_name FROM exercise_recipients r JOIN accounts a ON a.id = r.account_id "
                "WHERE r.exercise_id = ? ORDER BY a.display_name COLLATE NOCASE",
                (exercise_id,),
            ).fetchall()
        recipients = tuple(
            ExerciseRecipient(
                row["id"], row["account_id"], row["display_name"],
                row["delivery_status"], row["delivery_error"], row["outcome"],
            )
            for row in rows
        )
        return Exercise(
            exercise["id"], exercise["group_id"], UNIVERSITY_SCENARIO["title"],
            exercise["scheduled_for"], exercise["status"], exercise["personalization_source"], recipients,
            bool(exercise["is_test"]),
        )

    def report_exercise(self, account_id, reporting_code):
        code = (reporting_code or "").strip().upper()
        now_text = _timestamp(self.clock())
        with self.database.connection() as connection:
            connection.execute("BEGIN IMMEDIATE")
            row = connection.execute(
                "SELECT r.id, r.account_id, r.delivery_status, r.reported_at, r.clicked_at, r.outcome, "
                "e.id AS exercise_id, e.group_id, e.is_test FROM exercise_recipients r "
                "JOIN exercises e ON e.id = r.exercise_id WHERE r.report_code = ?",
                (code,),
            ).fetchone()
            if row is None or row["account_id"] != account_id or row["delivery_status"] != "sent":
                raise AuthorizationError("That reporting code is not valid for your account.")
            first_report = row["reported_at"] is None
            spotted_first = first_report and row["outcome"] == "pending" and row["clicked_at"] is None
            award_spotting_point = spotted_first and not row["is_test"]
            if first_report:
                connection.execute(
                    "UPDATE exercise_recipients SET reported_at = ?, outcome = ? WHERE id = ?",
                    (now_text, "reported" if spotted_first else row["outcome"], row["id"]),
                )
            point_awarded = False
            if award_spotting_point:
                result = connection.execute(
                    "INSERT OR IGNORE INTO points(group_id, exercise_id, recipient_id, account_id, kind, created_at) "
                    "VALUES (?, ?, ?, ?, 'spotting', ?)",
                    (row["group_id"], row["exercise_id"], row["id"], account_id, now_text),
                )
                point_awarded = result.rowcount == 1
            updated = connection.execute("SELECT outcome FROM exercise_recipients WHERE id = ?", (row["id"],)).fetchone()
        return ReportResult(updated["outcome"], point_awarded, UNIVERSITY_LESSON["slug"])

    def preview_exercise_reveal(self, reveal_token):
        return self._exercise_reveal(reveal_token, record_click=False)

    def reveal_exercise(self, reveal_token):
        return self._exercise_reveal(reveal_token, record_click=True)

    def _exercise_reveal(self, reveal_token, record_click):
        token = (reveal_token or "").strip()
        now_text = _timestamp(self.clock())
        with self.database.connection() as connection:
            if record_click:
                connection.execute("BEGIN IMMEDIATE")
            row = connection.execute(
                "SELECT r.id, r.delivery_status, r.reported_at, r.clicked_at, r.outcome, "
                "e.id AS exercise_id, e.group_id, e.launcher_id, e.is_test, launcher.display_name AS launcher_name "
                "FROM exercise_recipients r JOIN exercises e ON e.id = r.exercise_id "
                "JOIN accounts launcher ON launcher.id = e.launcher_id WHERE r.reveal_token = ?",
                (token,),
            ).fetchone()
            if row is None or row["delivery_status"] != "sent":
                raise NotFound("Exercise not found.")
            point_awarded = (
                record_click
                and row["clicked_at"] is None
                and row["reported_at"] is None
                and row["outcome"] == "pending"
                and not row["is_test"]
            )
            if record_click and row["clicked_at"] is None:
                connection.execute(
                    "UPDATE exercise_recipients SET clicked_at = ?, outcome = ? WHERE id = ? AND clicked_at IS NULL",
                    (now_text, "clicked" if row["outcome"] == "pending" else row["outcome"], row["id"]),
                )
                if point_awarded:
                    connection.execute(
                        "INSERT OR IGNORE INTO points(group_id, exercise_id, recipient_id, account_id, kind, created_at) "
                        "VALUES (?, ?, ?, ?, 'launcher', ?)",
                        (row["group_id"], row["exercise_id"], row["id"], row["launcher_id"], now_text),
                    )
        return RevealResult(
            row["exercise_id"], UNIVERSITY_SCENARIO["title"], row["launcher_name"], UNIVERSITY_LESSON["slug"]
        )

    def group_results(self, account_id, group_id):
        with self.database.connection() as connection:
            group = connection.execute(
                "SELECT g.id, g.name FROM groups g JOIN memberships m ON m.group_id = g.id "
                "WHERE g.id = ? AND m.account_id = ?",
                (group_id, account_id),
            ).fetchone()
            if group is None:
                raise NotFound("Group not found.")
            rows = connection.execute(
                "SELECT a.id, a.display_name, "
                "COALESCE(SUM(CASE WHEN p.kind = 'spotting' THEN 1 ELSE 0 END), 0) AS spotting_points, "
                "COALESCE(SUM(CASE WHEN p.kind = 'launcher' THEN 1 ELSE 0 END), 0) AS launcher_points "
                "FROM memberships m JOIN accounts a ON a.id = m.account_id "
                "LEFT JOIN points p ON p.group_id = m.group_id AND p.account_id = a.id "
                "WHERE m.group_id = ? GROUP BY a.id, a.display_name",
                (group_id,),
            ).fetchall()
        ordered = sorted(
            rows,
            key=lambda row: (
                -(row["spotting_points"] + row["launcher_points"]),
                row["display_name"].casefold(),
            ),
        )
        leaderboard = tuple(
            ScoreEntry(
                index,
                row["id"],
                row["display_name"],
                row["spotting_points"],
                row["launcher_points"],
                row["spotting_points"] + row["launcher_points"],
            )
            for index, row in enumerate(ordered, start=1)
        )
        return GroupResults(group["id"], group["name"], leaderboard)

    def attack_log(self, account_id, group_id, limit=50):
        """Who launched an exercise on whom in a group.

        Every member sees resolved outcomes (reported or clicked). Pending, scheduled, and failed
        deliveries, and test sends, are visible only to their launcher, so recipients are not spoiled.
        """
        with self.database.connection() as connection:
            member = connection.execute(
                "SELECT 1 FROM memberships WHERE group_id = ? AND account_id = ?",
                (group_id, account_id),
            ).fetchone()
            if member is None:
                raise NotFound("Group not found.")
            rows = connection.execute(
                "SELECT e.id AS exercise_id, e.launcher_id, launcher.display_name AS launcher_name, e.is_test, "
                "r.account_id AS recipient_id, recipient.display_name AS recipient_name, r.delivery_status, r.outcome, "
                "COALESCE(CASE WHEN r.outcome = 'reported' THEN r.reported_at ELSE r.clicked_at END, "
                "r.delivered_at, e.scheduled_for) AS happened_at "
                "FROM exercise_recipients r JOIN exercises e ON e.id = r.exercise_id "
                "JOIN accounts launcher ON launcher.id = e.launcher_id "
                "JOIN accounts recipient ON recipient.id = r.account_id "
                "WHERE e.group_id = ? AND (e.launcher_id = ? OR (r.outcome != 'pending' AND e.is_test = 0)) "
                "ORDER BY happened_at DESC, r.id DESC LIMIT ?",
                (group_id, account_id, limit),
            ).fetchall()
        return tuple(
            AttackLogEntry(
                row["exercise_id"], row["launcher_id"], row["launcher_name"], row["recipient_id"],
                row["recipient_name"], row["delivery_status"], row["outcome"], row["happened_at"], bool(row["is_test"]),
            )
            for row in rows
        )

    def exercise_results(self, account_id, exercise_id):
        with self.database.connection() as connection:
            exercise = connection.execute(
                "SELECT e.id, e.group_id, e.launcher_id, launcher.display_name AS launcher_name "
                "FROM exercises e JOIN accounts launcher ON launcher.id = e.launcher_id WHERE e.id = ?",
                (exercise_id,),
            ).fetchone()
            if exercise is None:
                raise NotFound("Exercise not found.")
            member = connection.execute(
                "SELECT 1 FROM memberships WHERE group_id = ? AND account_id = ?",
                (exercise["group_id"], account_id),
            ).fetchone()
            if member is None:
                raise AuthorizationError("You do not have access to these exercise results.")
            is_launcher = exercise["launcher_id"] == account_id
            own_result = connection.execute(
                "SELECT reported_at, clicked_at FROM exercise_recipients WHERE exercise_id = ? AND account_id = ?",
                (exercise_id, account_id),
            ).fetchone()
            if not is_launcher and (own_result is None or (own_result["reported_at"] is None and own_result["clicked_at"] is None)):
                raise AuthorizationError("Reveal your own exercise before viewing its results.")
            condition = "" if is_launcher else "AND (r.reported_at IS NOT NULL OR r.clicked_at IS NOT NULL)"
            rows = connection.execute(
                "SELECT r.account_id, r.delivery_status, r.outcome, a.display_name FROM exercise_recipients r "
                "JOIN accounts a ON a.id = r.account_id WHERE r.exercise_id = ? " + condition +
                " ORDER BY a.display_name COLLATE NOCASE",
                (exercise_id,),
            ).fetchall()
        recipients = tuple(
            ResultRecipient(row["account_id"], row["display_name"], row["delivery_status"], row["outcome"])
            for row in rows
        )
        return ExerciseDetails(exercise["id"], exercise["group_id"], UNIVERSITY_SCENARIO["title"], exercise["launcher_name"], recipients)
