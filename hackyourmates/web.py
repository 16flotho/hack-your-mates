from dataclasses import dataclass
from datetime import datetime, timedelta, timezone
from http import cookies
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import hashlib
import html
import logging
from pathlib import Path
import secrets
import threading
from urllib.parse import parse_qs, urlencode, urlsplit
from zoneinfo import ZoneInfo, ZoneInfoNotFoundError

from .application import HackYourMates
from .errors import AuthorizationError, ConsentRequired, HackYourMatesError, InvalidInput, NotFound


LOG = logging.getLogger("hackyourmates.web")
COOKIE_NAME = "hkm_session"
SESSION_SECONDS = 60 * 60 * 24 * 14
MAX_FORM_BYTES = 32_768
STATIC_DIRECTORY = Path(__file__).parent / "static"


def _escape(value):
    return html.escape(str(value), quote=True)


def _time_text(value):
    try:
        moment = datetime.fromisoformat(value)
        return moment.astimezone(timezone.utc).strftime("%b %-d, %Y at %H:%M UTC")
    except (ValueError, TypeError):
        return value


def _timestamp(value):
    return value.astimezone(timezone.utc).isoformat(timespec="seconds")


@dataclass(frozen=True)
class WebSession:
    token: str
    csrf_token: str
    account_id: int
    name: str


class SessionStore:
    def __init__(self, application):
        self.application = application

    def create(self, account_id):
        token = secrets.token_urlsafe(32)
        csrf_token = secrets.token_urlsafe(24)
        expires_at = _timestamp(self.application.clock() + timedelta(seconds=SESSION_SECONDS))
        token_hash = hashlib.sha256(token.encode()).hexdigest()
        with self.application.database.connection() as connection:
            connection.execute(
                "INSERT INTO web_sessions(token_hash, account_id, csrf_token, expires_at) VALUES (?, ?, ?, ?)",
                (token_hash, account_id, csrf_token, expires_at),
            )
            row = connection.execute(
                "SELECT id, display_name FROM accounts WHERE id = ?", (account_id,)
            ).fetchone()
        return WebSession(token, csrf_token, row["id"], row["display_name"])

    def get(self, token):
        if not token:
            return None
        token_hash = hashlib.sha256(token.encode()).hexdigest()
        now_text = _timestamp(self.application.clock())
        with self.application.database.connection() as connection:
            row = connection.execute(
                "SELECT s.account_id, s.csrf_token, s.expires_at, a.display_name "
                "FROM web_sessions s JOIN accounts a ON a.id = s.account_id WHERE s.token_hash = ?",
                (token_hash,),
            ).fetchone()
            if row is None:
                return None
            if row["expires_at"] <= now_text:
                connection.execute("DELETE FROM web_sessions WHERE token_hash = ?", (token_hash,))
                return None
        return WebSession(token, row["csrf_token"], row["account_id"], row["display_name"])

    def delete(self, token):
        if not token:
            return
        token_hash = hashlib.sha256(token.encode()).hexdigest()
        with self.application.database.connection() as connection:
            connection.execute("DELETE FROM web_sessions WHERE token_hash = ?", (token_hash,))


def _layout(title, body, session=None, notice=None, alert=None):
    messages = ""
    if notice:
        messages += f'<div class="notice" role="status">{_escape(notice)}</div>'
    if alert:
        messages += f'<div class="alert" role="alert">{_escape(alert)}</div>'
    account = ""
    if session:
        account = (
            '<div class="account-bar">'
            f'<span>Signed in as <strong>{_escape(session.name)}</strong></span>'
            '<form method="post" action="/logout" class="inline">'
            f'<input type="hidden" name="csrf_token" value="{_escape(session.csrf_token)}">'
            '<button class="text-button" type="submit">Sign out</button></form></div>'
        )
    mobile_navigation = ""
    if session:
        mobile_navigation = (
            '<nav class="mobile-nav" aria-label="Quick navigation">'
            '<a href="/" aria-label="Dashboard"><span aria-hidden="true">⌂</span><small>Home</small></a>'
            '<a href="/lesson" aria-label="Learning path"><span aria-hidden="true">✦</span><small>Learn</small></a>'
            '<a href="/#practice" aria-label="Group practice"><span aria-hidden="true">◎</span><small>Practice</small></a>'
            '<a href="/#report-code" aria-label="Report an exercise"><span aria-hidden="true">⚑</span><small>Report</small></a>'
            '</nav>'
        )
    return (
        '<!doctype html><html lang="en"><head><meta charset="utf-8">'
        '<meta name="viewport" content="width=device-width, initial-scale=1">'
        f'<title>{_escape(title)} · HackYourMates</title>'
        '<link rel="stylesheet" href="/style.css"></head><body>'
        '<header class="topbar"><a class="brand" href="/">'
        '<span class="brand-mark" aria-hidden="true">HM</span>'
        '<span><strong>HackYourMates</strong><small>Practice together. Spot the signs.</small></span></a>'
        f'{account}</header><main>{messages}{body}</main>{mobile_navigation}'
        '<footer>Fictional, consent-based practice. No real credentials are ever requested.</footer>'
        '</body></html>'
    )


def _auth_page(notice=None, alert=None):
    body = (
        '<section class="hero auth-hero"><p class="eyebrow">A safer way to practice</p>'
        '<h1>Learn to spot the message that feels a little off.</h1>'
        '<p>Train with people you know using a fictional university exercise, then compare what you noticed.</p></section>'
        '<section class="auth-grid">'
        '<article class="card"><p class="eyebrow">Welcome back</p><h2>Sign in</h2>'
        '<form method="post" action="/login" class="stack">'
        '<label>Email address<input type="email" name="email" autocomplete="email" required></label>'
        '<label>Password<input type="password" name="password" autocomplete="current-password" required></label>'
        '<button type="submit" class="button">Sign in</button></form></article>'
        '<article class="card accent-card"><p class="eyebrow">New here?</p><h2>Create an account</h2>'
        '<form method="post" action="/register" class="stack">'
        '<label>Your name<input type="text" name="name" autocomplete="name" maxlength="80" required></label>'
        '<label>Email address<input type="email" name="email" autocomplete="email" required></label>'
        '<label>Password<input type="password" name="password" autocomplete="new-password" minlength="12" required>'
        '<small>Use at least 12 characters. Email ownership is not verified in this demo.</small></label>'
        '<button type="submit" class="button">Create account</button></form></article></section>'
    )
    return _layout("Welcome", body, notice=notice, alert=alert)


def _csrf(session):
    return f'<input type="hidden" name="csrf_token" value="{_escape(session.csrf_token)}">'


def _dashboard(application, session, query, notice=None, alert=None):
    groups = application.groups_for(session.account_id)
    selected_id = None
    try:
        selected_id = int(query.get("group", [""])[0])
    except ValueError:
        pass
    selected_group = next((group for group in groups if group.id == selected_id), None)
    if selected_group is None and groups:
        selected_group = groups[0]

    sections = [
        '<section class="hero dashboard-hero"><div><p class="eyebrow">Your practice space</p>'
        f'<h1>Good to see you, {_escape(session.name)}.</h1>'
        '<p>Start a lesson on your own, or build a private group and practice together.</p></div>'
        '<a class="button button-secondary" href="/lesson">Open the learning path</a></section>'
    ]
    sections.append(_learning_path(application, session, has_group=bool(groups)))
    sections.append(
        '<section class="report-strip"><div><p class="eyebrow">Think you spotted an exercise?</p>'
        '<strong>Report it before opening the link to earn a spotting point.</strong></div>'
        '<form method="post" action="/exercises/report" class="report-form">'
        f'{_csrf(session)}<label class="visually-hidden" for="report-code">Reporting code</label>'
        '<input id="report-code" name="report_code" maxlength="20" autocomplete="off" placeholder="Enter your email code" required>'
        '<button class="button" type="submit">Report exercise</button></form></section>'
    )
    if groups:
        selected_links = "".join(
            f'<a class="group-tab{" selected" if group.id == (selected_group.id if selected_group else None) else ""}" '
            f'href="/?group={group.id}">{_escape(group.name)}</a>'
            for group in groups
        )
        sections.append(f'<nav class="group-tabs" aria-label="Your groups">{selected_links}</nav>')
    if selected_group is not None:
        sections.append(_group_dashboard(application, session, selected_group.id))
    setup_section_id = "setup" if groups else "practice"
    sections.append(
        f'<section id="{setup_section_id}" class="setup-grid"><article class="card"><p class="eyebrow">Bring your people together</p>'
        '<h2>Create a private group</h2><form method="post" action="/groups/create" class="stack">'
        f'{_csrf(session)}<label>Group name<input name="name" maxlength="80" required></label>'
        '<label>Short description<textarea name="description" rows="3" maxlength="500"></textarea></label>'
        '<label class="check"><input type="checkbox" name="consent_to_receive" value="yes">'
        '<span>I also agree to receive simulated exercises in this group. This is separate from membership.</span></label>'
        '<button type="submit" class="button">Create group</button></form></article>'
        '<article class="card"><p class="eyebrow">Have an invite code?</p><h2>Join a group</h2>'
        '<form method="post" action="/groups/join" class="stack">'
        f'{_csrf(session)}<label>Invite code<input name="invite_code" autocomplete="off" required></label>'
        '<label class="check"><input type="checkbox" name="consent_to_receive" value="yes" required>'
        '<span>I agree to receive simulated phishing exercises from members of this group.</span></label>'
        '<button type="submit" class="button button-outline">Join group</button></form></article></section>'
    )
    return _layout("Your dashboard", "".join(sections), session, notice=notice, alert=alert)


def _learning_path(application, session, has_group):
    lesson = application.learning_path(session.account_id)[0]
    lesson_state = "Completed" if lesson.completed else "Start here"
    lesson_class = "complete" if lesson.completed else "current"
    email_href = "/#practice"
    email_hint = "Open your group to practice" if has_group else "Create or join a group to begin"
    return (
        '<section class="path-panel card" aria-labelledby="path-title">'
        '<div class="path-heading"><div><p class="eyebrow">Your practice path</p>'
        '<h2 id="path-title">Small steps, sharper instincts</h2></div>'
        '<span class="path-note">Learn · Practice · Compare</span></div>'
        '<div class="path-nodes">'
        f'<a class="path-node {lesson_class}" href="/lesson"><span class="node-icon" aria-hidden="true">✦</span>'
        '<span class="node-copy"><strong>Urgency & trusted links</strong>'
        f'<small>{_escape(lesson_state)} · 1 short lesson</small></span><span class="node-state">{_escape(lesson_state)}</span></a>'
        f'<a class="path-node current" href="{email_href}"><span class="node-icon" aria-hidden="true">✉</span>'
        f'<span class="node-copy"><strong>Group email mission</strong><small>{_escape(email_hint)}</small></span>'
        '<span class="node-state">Ready</span></a>'
        '<div class="path-node locked" aria-disabled="true"><span class="node-icon" aria-hidden="true">▣</span>'
        '<span class="node-copy"><strong>Text message</strong><small>More practice is on the way</small></span>'
        '<span class="node-state">Coming soon</span></div>'
        '<div class="path-node locked" aria-disabled="true"><span class="node-icon" aria-hidden="true">◖</span>'
        '<span class="node-copy"><strong>Phone call</strong><small>More practice is on the way</small></span>'
        '<span class="node-state">Coming soon</span></div>'
        '<div class="path-node locked" aria-disabled="true"><span class="node-icon" aria-hidden="true">▦</span>'
        '<span class="node-copy"><strong>QR code</strong><small>More practice is on the way</small></span>'
        '<span class="node-state">Coming soon</span></div>'
        '</div></section>'
    )


def _group_dashboard(application, session, group_id):
    details = application.group_details(session.account_id, group_id)
    current_member = next(participant for participant in details.members if participant.id == session.account_id)
    member_items = "".join(
        '<li><span class="member-avatar">' + _escape(participant.name[:1].upper()) + '</span>'
        f'<span>{_escape(participant.name)}'
        f'<small>{"Can receive exercises" if participant.consented_to_receive else "Group member"}</small></span></li>'
        for participant in details.members
    )
    consent = ""
    if not current_member.consented_to_receive:
        consent = (
            '<div class="consent-callout"><div><strong>Membership is active.</strong>'
            '<span>Choose separately if you want to receive exercises.</span></div>'
            '<form method="post" action="/groups/consent">'
            f'{_csrf(session)}<input type="hidden" name="group_id" value="{group_id}">'
            '<button class="button button-small" type="submit">I agree to receive exercises</button></form></div>'
        )

    results = application.group_results(session.account_id, group_id)
    current_score = next(entry for entry in results.leaderboard if entry.account_id == session.account_id)
    earned_badges = []
    if current_score.spotting_points:
        earned_badges.append('<span class="badge-chip">✓ Careful eye</span>')
    if current_score.launcher_points:
        earned_badges.append('<span class="badge-chip">↗ Practice host</span>')
    badge_summary = "".join(earned_badges) or '<span class="muted">Your first badge is waiting.</span>'
    progress_card = (
        '<section class="personal-progress" aria-label="Your group progress"><div class="xp-mark" aria-hidden="true">✦</div>'
        '<div class="xp-copy"><p class="eyebrow">Your group progress</p><strong>' + str(current_score.total_points) + ' XP</strong>'
        '<small>Earned by reporting before reveal and when a recipient opens your exercise before reporting.</small></div>'
        '<div class="badge-list">' + badge_summary + '</div></section>'
    )

    recipients = [participant for participant in details.members if participant.id != session.account_id and participant.consented_to_receive]
    if recipients:
        recipient_options = "".join(
            '<label class="recipient-option"><input type="checkbox" name="recipient_ids" '
            f'value="{participant.id}"><span>{_escape(participant.name)}</span></label>'
            for participant in recipients
        )
        no_recipients = ""
    else:
        recipient_options = ""
        no_recipients = '<p class="muted">Invite a member who agrees to receive exercises before launching one.</p>'
    ai_is_configured = getattr(application.content_generator, "configured", False)
    ai_note = (
        '<div class="ai-note"><strong>'
        + ('AI group personalization is enabled.' if ai_is_configured else 'Prepared group-specific copy is active.')
        + '</strong><span>Only the group name and description may be sent for copy generation. Member names, email addresses, personal links, and report codes stay in the app. If AI is unavailable, prepared copy is used.</span></div>'
    )
    launch_form = (
        '<article class="card"><p class="eyebrow">Launch an exercise</p><h2>Choose recipients</h2>'
        '<p class="muted">One fictional university tuition-credit scenario is ready. Lessons are always optional.</p>'
        f'{ai_note}{no_recipients}<form method="post" action="/exercises/launch" class="stack">{_csrf(session)}'
        f'<input type="hidden" name="group_id" value="{group_id}">'
        '<label>Scenario<select name="scenario_slug"><option value="university-tuition-credit">University tuition credit offer</option></select></label>'
        f'<div class="recipient-list">{recipient_options}</div>'
        '<fieldset><legend>Delivery time</legend><label class="radio-option"><input type="radio" name="delivery_mode" value="now" checked>'
        '<span>Send now</span></label><label class="radio-option"><input type="radio" name="delivery_mode" value="schedule">'
        '<span>Schedule for later</span></label>'
        '<label class="schedule-field">Date and time<input type="datetime-local" name="scheduled_for" disabled>'
        '<input type="hidden" name="timezone_name" value="UTC"><small>Shown in your local time.</small></label></fieldset>'
        f'<button type="submit" class="button"{" disabled" if not recipients else ""}>Launch exercise</button>'
        '</form></article>'
    )
    scripts = (
        '<script>(()=>{const form=document.querySelector("form[action=\'/exercises/launch\']");if(!form)return;'
        'const time=form.querySelector("input[name=scheduled_for]");const zone=form.querySelector("input[name=timezone_name]");'
        'const radios=form.querySelectorAll("input[name=delivery_mode]");const update=()=>{const scheduled=form.querySelector("input[name=delivery_mode]:checked").value==="schedule";time.disabled=!scheduled;time.required=scheduled;};'
        'try{zone.value=Intl.DateTimeFormat().resolvedOptions().timeZone||"UTC";}catch{}radios.forEach(r=>r.addEventListener("change",update));update();})();</script>'
    )

    score_rows = "".join(
        '<tr><td class="rank">' + str(entry.rank) + '</td><th scope="row">' + _escape(entry.name) + '</th>'
        f'<td>{entry.spotting_points}</td><td>{entry.launcher_points}</td><td><strong>{entry.total_points}</strong></td></tr>'
        for entry in results.leaderboard
    )
    leaderboard = (
        '<article class="card"><p class="eyebrow">Progress in this group</p><h2>Leaderboard</h2>'
        '<div class="table-wrap"><table><thead><tr><th>#</th><th>Participant</th><th>Spotting</th>'
        '<th>Launcher</th><th>Total</th></tr></thead><tbody>' + score_rows + '</tbody></table></div></article>'
    )

    launched = application.exercises_for_launcher(session.account_id, group_id)
    visible_ids = application.visible_exercise_ids(session.account_id, group_id)
    launched_cards = ""
    for exercise in launched:
        rows = "".join(
            f'<li><span>{_escape(recipient.name)}</span><span class="state state-{recipient.delivery_status}">'
            f'{_escape(recipient.delivery_status.title())}</span><span>{_escape(recipient.outcome.title())}</span></li>'
            for recipient in exercise.recipients
        )
        launched_cards += (
            '<article class="activity-card"><div><strong>' + _escape(exercise.scenario_title) + '</strong>'
            f'<small>{_escape(exercise.status.title())} · {_escape(_time_text(exercise.scheduled_for))} · '
            f'{"AI-personalized" if exercise.personalization_source == "ai" else "Prepared copy"}</small></div>'
            f'<a href="/results/{exercise.id}">View results</a><ul>{rows}</ul></article>'
        )
    if launched_cards:
        activity = (
            '<article class="card activity-panel"><p class="eyebrow">Your exercises</p><h2>Recipient outcomes</h2>'
            f'{launched_cards}</article>'
        )
    else:
        activity = (
            '<article class="card activity-panel"><p class="eyebrow">Your exercises</p><h2>Recipient outcomes</h2>'
            '<p class="muted">Exercises you launch will appear here. Your pending exercises stay private until you report or reveal them.</p></article>'
        )
    revealed_cards = ""
    for exercise_id in visible_ids:
        if any(exercise.id == exercise_id for exercise in launched):
            continue
        exercise = application.exercise_results(session.account_id, exercise_id)
        visible_outcomes = ", ".join(f'{_escape(item.name)}: {_escape(item.outcome)}' for item in exercise.recipients)
        revealed_cards += (
            f'<a class="activity-card revealed-card" href="/results/{exercise_id}"><div>'
            f'<strong>{_escape(exercise.scenario_title)}</strong><small>Launched by {_escape(exercise.launcher_name)}</small></div>'
            f'<span>{visible_outcomes}</span><span aria-hidden="true">→</span></a>'
        )
    if revealed_cards:
        activity += (
            '<article class="card activity-panel"><p class="eyebrow">Learning together</p><h2>Revealed results</h2>'
            f'{revealed_cards}</article>'
        )

    members = (
        '<article class="card"><p class="eyebrow">The people here</p><h2>Group members</h2>'
        f'<ul class="member-list">{member_items}</ul>{consent}</article>'
    )
    group_header = (
        '<section id="practice" class="group-heading"><div><p class="eyebrow">Private group</p>'
        f'<h2>{_escape(details.name)}</h2><p>{_escape(details.description) if details.description else "A private practice group."}</p>'
        '</div><div class="invite-box"><small>Invite code</small><strong>' + _escape(details.invite_code) +
        '</strong><span>Share with people you know</span></div></section>'
    )
    return group_header + progress_card + '<section class="group-grid">' + launch_form + members + leaderboard + activity + '</section>' + scripts


def _lesson_page(application, session, feedback=None, correct=None, notice=None):
    lesson = application.learning_path(session.account_id)[0]
    content = "".join(f'<p>{_escape(paragraph)}</p>' for paragraph in lesson.content)
    answers = "".join(
        '<label class="answer-option"><input type="radio" name="answer" '
        f'value="{index}" required><span>{_escape(answer)}</span></label>'
        for index, answer in enumerate(lesson.answers)
    )
    feedback_html = ""
    if feedback:
        feedback_html = f'<div class="{"notice" if correct else "alert"}" role="status">{_escape(feedback)}</div>'
    completion = '<span class="completion-pill">Completed</span>' if lesson.completed else '<span class="completion-pill incomplete">In progress</span>'
    body = (
        '<a class="back-link" href="/">← Back to your dashboard</a>'
        '<section class="lesson-layout"><article class="card lesson-card"><p class="eyebrow">Learning path · Lesson 1</p>'
        f'<div class="lesson-title"><h1>{_escape(lesson.title)}</h1>{completion}</div>{content}</article>'
        '<article class="card question-card"><p class="eyebrow">Check your understanding</p>'
        f'<h2>{_escape(lesson.question)}</h2>{feedback_html}<form method="post" action="/lessons/{_escape(lesson.slug)}/answer" class="stack">'
        f'{_csrf(session)}<div class="answer-list">{answers}</div><button class="button" type="submit">Check answer</button></form>'
        '<p class="muted">You can retry as many times as you need. A correct answer saves your progress.</p></article></section>'
    )
    return _layout(lesson.title, body, session, notice=notice)


def _results_page(details, session):
    rows = "".join(
        '<tr><th scope="row">' + _escape(recipient.name) + '</th>'
        f'<td><span class="state state-{_escape(recipient.delivery_status)}">{_escape(recipient.delivery_status.title())}</span></td>'
        f'<td>{_escape(recipient.outcome.title())}</td></tr>'
        for recipient in details.recipients
    )
    body = (
        '<a class="back-link" href="/">← Back to your dashboard</a>'
        '<section class="card results-card"><p class="eyebrow">Exercise results</p>'
        f'<h1>{_escape(details.scenario_title)}</h1><p>Launched by <strong>{_escape(details.launcher_name)}</strong></p>'
        '<div class="table-wrap"><table><thead><tr><th>Participant</th><th>Delivery</th><th>Outcome</th></tr></thead>'
        f'<tbody>{rows}</tbody></table></div><a class="button button-outline" href="/lesson">Open the matching lesson</a></section>'
    )
    return _layout("Exercise results", body, session)


def _reveal_result(result):
    body = (
        '<section class="reveal-card card"><span class="reveal-icon" aria-hidden="true">✓</span>'
        '<p class="eyebrow">Practice exercise revealed</p><h1>This was a simulation.</h1>'
        f'<p><strong>{_escape(result.scenario_title)}</strong> was launched by {_escape(result.launcher_name)}.</p>'
        '<p>Pause when an unexpected message creates urgency, check the link destination, and verify claims through a source you already trust.</p>'
        f'<a class="button" href="/lesson">Open the matching lesson</a></section>'
    )
    return _layout("Exercise revealed", body)


def _reveal_confirmation(token):
    body = (
        '<section class="reveal-card card"><span class="reveal-icon" aria-hidden="true">✦</span>'
        '<p class="eyebrow">One more step</p><h1>Ready to reveal?</h1>'
        '<p>Press the button to record that you opened this exercise and see the explanation.</p>'
        f'<form method="post" action="/exercise/{_escape(token)}/reveal"><button class="button" type="submit">Reveal exercise</button></form>'
        '<p class="muted">Opening this page alone does not change the exercise outcome.</p></section>'
    )
    return _layout("Reveal exercise", body)


def _exercise_not_found():
    body = '<section class="card"><h1>Exercise not found</h1><p>This link is invalid or the message was not delivered.</p></section>'
    return _layout("Exercise not found", body)


def make_handler(application):
    sessions = SessionStore(application)

    class Handler(BaseHTTPRequestHandler):
        server_version = "HackYourMates/1.0"

        def log_message(self, format_string, *args):
            LOG.info("%s - %s", self.address_string(), format_string % args)

        def _session_token(self):
            cookie = cookies.SimpleCookie()
            try:
                cookie.load(self.headers.get("Cookie", ""))
                return cookie[COOKIE_NAME].value if COOKIE_NAME in cookie else None
            except cookies.CookieError:
                return None

        def _session(self):
            return sessions.get(self._session_token())

        def _set_session_cookie(self, token, max_age=SESSION_SECONDS):
            secure = application.public_base_url.startswith("https://")
            value = f"{COOKIE_NAME}={token}; Path=/; HttpOnly; SameSite=Lax; Max-Age={max_age}"
            if secure:
                value += "; Secure"
            self.send_header("Set-Cookie", value)

        def _send_html(self, body, status=200, set_cookie=None, content_type="text/html; charset=utf-8"):
            payload = body.encode("utf-8")
            self.send_response(status)
            self.send_header("Content-Type", content_type)
            self.send_header("Content-Length", str(len(payload)))
            self.send_header("Cache-Control", "no-store")
            self.send_header("X-Content-Type-Options", "nosniff")
            self.send_header("Referrer-Policy", "no-referrer")
            self.send_header("X-Frame-Options", "DENY")
            self.send_header("Content-Security-Policy", "default-src 'self'; style-src 'self'; script-src 'self' 'unsafe-inline'; form-action 'self'; base-uri 'none'; frame-ancestors 'none'")
            if set_cookie is not None:
                self._set_session_cookie(*set_cookie)
            self.end_headers()
            self.wfile.write(payload)

        def _redirect(self, location, set_cookie=None):
            self.send_response(303)
            self.send_header("Location", location)
            self.send_header("Cache-Control", "no-store")
            if set_cookie is not None:
                self._set_session_cookie(*set_cookie)
            self.send_header("Content-Length", "0")
            self.end_headers()

        def _form(self):
            try:
                length = int(self.headers.get("Content-Length", "0"))
            except ValueError as error:
                raise InvalidInput("Invalid form submission.") from error
            if length < 0 or length > MAX_FORM_BYTES:
                raise InvalidInput("Form submission is too large.")
            payload = self.rfile.read(length).decode("utf-8", errors="replace")
            values = parse_qs(payload, keep_blank_values=True)
            return {key: entries if key == "recipient_ids" else entries[-1] for key, entries in values.items()}

        def _require_csrf(self, form, session):
            supplied = form.get("csrf_token", "")
            if not session or not secrets.compare_digest(supplied, session.csrf_token):
                raise AuthorizationError("Your session expired. Sign in again and retry.")

        def _require_session(self):
            session = self._session()
            if session is None:
                raise AuthorizationError("Sign in to continue.")
            return session

        def _show_error(self, message, status=400, session=None):
            if session is None:
                session = self._session()
            if session:
                parts = urlsplit(self.path)
                query = parse_qs(parts.query)
                if parts.path == "/lesson":
                    return self._send_html(_lesson_page(application, session, alert=message), status)
                return self._send_html(_dashboard(application, session, query, alert=message), status)
            return self._send_html(_auth_page(alert=message), status)

        def do_GET(self):
            parts = urlsplit(self.path)
            path = parts.path
            if path == "/style.css":
                try:
                    css = (STATIC_DIRECTORY / "app.css").read_text(encoding="utf-8")
                except OSError:
                    return self._send_html("Stylesheet unavailable", 404)
                return self._send_html(css, content_type="text/css; charset=utf-8")
            if path.startswith("/exercise/"):
                token = path.removeprefix("/exercise/").strip("/")
                if token and "/" not in token:
                    try:
                        application.preview_exercise_reveal(token)
                    except NotFound:
                        return self._send_html(_exercise_not_found(), 404)
                    return self._send_html(_reveal_confirmation(token))
            session = self._session()
            query = parse_qs(parts.query)
            notice = query.get("notice", [None])[0]
            if path == "/":
                return self._send_html(_dashboard(application, session, query, notice) if session else _auth_page(notice))
            if path == "/lesson":
                if session is None:
                    return self._redirect("/?notice=Sign%20in%20to%20open%20the%20learning%20path.")
                return self._send_html(_lesson_page(application, session, notice=notice))
            if path.startswith("/results/") and session is not None:
                try:
                    exercise_id = int(path.removeprefix("/results/"))
                    details = application.exercise_results(session.account_id, exercise_id)
                    return self._send_html(_results_page(details, session))
                except (ValueError, HackYourMatesError) as error:
                    return self._show_error(str(error), 403, session)
            return self._show_error("That page could not be found.", 404, session)

        def do_POST(self):
            parts = urlsplit(self.path)
            path = parts.path
            try:
                form = self._form()
                if path == "/login":
                    account = application.authenticate(form.get("email"), form.get("password"))
                    if account is None:
                        return self._send_html(_auth_page(alert="Email or password was not recognized."), 401)
                    session = sessions.create(account.id)
                    return self._redirect("/", (session.token, SESSION_SECONDS))
                if path == "/register":
                    account = application.create_account(form.get("name"), form.get("email"), form.get("password"))
                    session = sessions.create(account.id)
                    return self._redirect("/", (session.token, SESSION_SECONDS))
                if path.startswith("/exercise/") and path.endswith("/reveal"):
                    token = path.removeprefix("/exercise/").removesuffix("/reveal").strip("/")
                    if token and "/" not in token:
                        try:
                            result = application.reveal_exercise(token)
                        except NotFound:
                            return self._send_html(_exercise_not_found(), 404)
                        return self._send_html(_reveal_result(result))
                session = self._require_session()
                self._require_csrf(form, session)
                if path == "/logout":
                    sessions.delete(session.token)
                    return self._redirect("/", ("", 0))
                if path == "/groups/create":
                    group = application.create_group(
                        session.account_id,
                        form.get("name"),
                        form.get("description"),
                        consent_to_receive=form.get("consent_to_receive") == "yes",
                    )
                    return self._redirect(f"/?{urlencode({'group': group.id, 'notice': 'Your private group is ready. Share its invite code with people you know.'})}")
                if path == "/groups/join":
                    group = application.join_group(
                        session.account_id,
                        form.get("invite_code"),
                        consent_to_receive=form.get("consent_to_receive") == "yes",
                    )
                    return self._redirect(f"/?{urlencode({'group': group.id, 'notice': f'You joined {group.name}.'})}")
                if path == "/groups/consent":
                    group_id = self._integer(form.get("group_id"), "Group")
                    application.consent_to_receive(session.account_id, group_id)
                    return self._redirect(f"/?{urlencode({'group': group_id, 'notice': 'You agreed to receive simulated exercises in this group.'})}")
                if path == "/exercises/launch":
                    group_id = self._integer(form.get("group_id"), "Group")
                    recipients = form.get("recipient_ids", [])
                    if isinstance(recipients, str):
                        recipients = [recipients]
                    mode = form.get("delivery_mode", "now")
                    scheduled_for = self._scheduled_time(form) if mode == "schedule" else None
                    exercise = application.launch_exercise(
                        session.account_id,
                        group_id,
                        [self._integer(item, "Recipient") for item in recipients],
                        scheduled_for,
                        form.get("scenario_slug"),
                    )
                    message = "Exercise scheduled." if exercise.status == "scheduled" else "Exercise delivery complete. Check each recipient's status below."
                    return self._redirect(f"/?{urlencode({'group': group_id, 'notice': message})}")
                if path == "/exercises/report":
                    result = application.report_exercise(session.account_id, form.get("report_code"))
                    message = "Report recorded and one spotting point awarded." if result.spotting_point_awarded else "Report recorded. No additional spotting point was awarded."
                    return self._redirect(f"/lesson?{urlencode({'notice': message})}")
                if path.startswith("/lessons/") and path.endswith("/answer"):
                    lesson_slug = path.removeprefix("/lessons/").removesuffix("/answer")
                    answer = application.answer_lesson(session.account_id, lesson_slug, form.get("answer"))
                    return self._send_html(_lesson_page(application, session, answer.feedback, answer.correct))
                return self._show_error("That action could not be found.", 404, session)
            except ConsentRequired as error:
                return self._show_error(str(error), 400)
            except AuthorizationError as error:
                return self._show_error(str(error), 403)
            except NotFound as error:
                return self._show_error(str(error), 404)
            except (InvalidInput, ValueError) as error:
                return self._show_error(str(error), 400)
            except HackYourMatesError as error:
                return self._show_error(str(error), 400)

        @staticmethod
        def _integer(value, label):
            try:
                return int(value)
            except (TypeError, ValueError) as error:
                raise InvalidInput(f"Choose a valid {label.lower()}.") from error

        @staticmethod
        def _scheduled_time(form):
            value = form.get("scheduled_for", "")
            if not value:
                raise InvalidInput("Choose a date and time for the exercise.")
            try:
                local_time = datetime.fromisoformat(value)
            except ValueError as error:
                raise InvalidInput("Enter a valid date and time.") from error
            zone_name = form.get("timezone_name", "UTC")
            try:
                zone = ZoneInfo(zone_name)
            except (ZoneInfoNotFoundError, ValueError):
                raise InvalidInput("Select a valid time zone.")
            return local_time.replace(tzinfo=zone).astimezone(timezone.utc)

    return Handler


def _schedule_loop(application, stopping):
    while not stopping.is_set():
        try:
            application.process_due_exercises()
        except Exception:
            LOG.exception("The exercise scheduler could not process due exercises")
        stopping.wait(1)


def serve(application, host="127.0.0.1", port=8000):
    stopping = threading.Event()
    scheduler = threading.Thread(target=_schedule_loop, args=(application, stopping), daemon=True, name="exercise-scheduler")
    scheduler.start()
    server = ThreadingHTTPServer((host, port), make_handler(application))
    server.daemon_threads = True
    LOG.info("HackYourMates is listening on http://%s:%s", host, port)
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass
    finally:
        stopping.set()
        server.shutdown()
        server.server_close()
