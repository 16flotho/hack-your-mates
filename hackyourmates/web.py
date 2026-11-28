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


_ICONS = {
    "book": '<path d="M5 4h11a3 3 0 0 1 3 3v13H8a3 3 0 0 1-3-3z"/><path d="M5 17a3 3 0 0 1 3-3h11"/>',
    "mail": '<rect x="3" y="5" width="18" height="14" rx="2.5"/><path d="M4 7l8 6 8-6"/>',
    "chat": '<path d="M4 5h16v11H9.5L5 20z"/><path d="M8.5 10.5h7"/>',
    "phone": '<path d="M6.5 3.5h3l1.8 4.6-2.2 1.4a11 11 0 0 0 5.4 5.4l1.4-2.2 4.6 1.8v3a2 2 0 0 1-2 2A16 16 0 0 1 4.5 5.5a2 2 0 0 1 2-2z"/>',
    "qr": '<rect x="4" y="4" width="6" height="6" rx="1"/><rect x="14" y="4" width="6" height="6" rx="1"/><rect x="4" y="14" width="6" height="6" rx="1"/><path d="M14 14h2.5v2.5H14zM20 14v2.5M17.5 20H20M14 20h.5"/>',
    "lock": '<rect x="5" y="11" width="14" height="9.5" rx="2"/><path d="M8.5 11V8a3.5 3.5 0 0 1 7 0v3"/>',
    "check": '<path d="M5 12.5l4.5 4.5L19 7.5"/>',
    "bolt": '<path d="M13.5 2.5L5 13.5h6.5l-1 8 8.5-11h-6.5z" fill="currentColor"/>',
    "trophy": '<path d="M8 4h8v5.5a4 4 0 0 1-8 0z"/><path d="M8 6H5.5a2.5 2.5 0 0 0 2.5 4M16 6h2.5a2.5 2.5 0 0 1-2.5 4M12 13.5V17M8.5 20.5h7M9.5 17h5"/>',
    "flag": '<path d="M5.5 21V4M5.5 4.5h11l-2.2 4 2.2 4h-11"/>',
    "hook": '<circle cx="15" cy="4" r="1.8"/><path d="M15 6v8.5a5.5 5.5 0 0 1-11 0V11l3.2 3.2"/>',
    "target": '<circle cx="12" cy="12" r="8.5"/><circle cx="12" cy="12" r="4.5"/><circle cx="12" cy="12" r="1" fill="currentColor"/>',
    "eye": '<path d="M2.5 12S6 5.5 12 5.5 21.5 12 21.5 12 18 18.5 12 18.5 2.5 12 2.5 12z"/><circle cx="12" cy="12" r="3"/>',
    "users": '<circle cx="9" cy="8.5" r="3.5"/><path d="M2.5 20a6.5 6.5 0 0 1 13 0"/><path d="M16 5a3.5 3.5 0 0 1 0 7M18 14.2a6.5 6.5 0 0 1 3.5 5.8"/>',
    "plus": '<path d="M12 5v14M5 12h14"/>',
    "back": '<path d="M14.5 5l-7 7 7 7"/>',
    "next": '<path d="M9.5 5l7 7-7 7"/>',
    "arrow": '<path d="M4 12h15M14 7l5 5-5 5"/>',
    "send": '<path d="M20.5 3.5L10 14"/><path d="M20.5 3.5l-6.5 17-4-6.5-6.5-4z"/>',
    "shield": '<path d="M12 3l7.5 3v5.5c0 4.8-3.2 8-7.5 9.5-4.3-1.5-7.5-4.7-7.5-9.5V6z"/>',
    "shield-check": '<path d="M12 3l7.5 3v5.5c0 4.8-3.2 8-7.5 9.5-4.3-1.5-7.5-4.7-7.5-9.5V6z"/><path d="M8.5 12l2.5 2.5 4.5-5"/>',
    "flask": '<path d="M9.5 3.5h5M10.5 3.5v5.5L5 19a1.5 1.5 0 0 0 1.3 2h11.4a1.5 1.5 0 0 0 1.3-2l-5.5-10V3.5"/><path d="M7.5 15h9"/>',
}


def _icon(name, size=24):
    return (
        f'<svg class="icon" width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="currentColor" '
        f'stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true" focusable="false">{_ICONS[name]}</svg>'
    )


def _initial(name):
    return _escape((str(name).strip()[:1] or "?").upper())


def _short_date(value):
    try:
        return datetime.fromisoformat(value).astimezone(timezone.utc).strftime("%b %-d")
    except (ValueError, TypeError):
        return ""


def _layout(title, body, session=None, notice=None, alert=None, active=None):
    messages = ""
    if notice:
        messages += f'<div class="notice" role="status">{_escape(notice)}</div>'
    if alert:
        messages += f'<div class="alert" role="alert">{_escape(alert)}</div>'
    navigation = ""
    account = ""
    if session:
        tabs = (("learn", "/", "Learn", "book"), ("practice", "/practice", "Practice", "target"))
        navigation = '<nav class="tabs" aria-label="Main">' + "".join(
            f'<a class="tab{" active" if key == active else ""}" href="{href}"'
            f'{" aria-current=\"page\"" if key == active else ""}>{_icon(icon, 20)}<span>{label}</span></a>'
            for key, href, label, icon in tabs
        ) + '</nav>'
        account = (
            '<div class="account">'
            f'<span class="account-name">{_escape(session.name)}</span>'
            '<form method="post" action="/logout">'
            f'<input type="hidden" name="csrf_token" value="{_escape(session.csrf_token)}">'
            '<button class="link-button" type="submit">Sign out</button></form></div>'
        )
    return (
        '<!doctype html><html lang="en"><head><meta charset="utf-8">'
        '<meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">'
        f'<title>{_escape(title)} · HackYourMates</title>'
        f'<link rel="stylesheet" href="/style.css"></head><body class="{"signed-in" if session else "signed-out"}">'
        '<header class="topbar"><a class="brand" href="/">'
        f'<span class="brand-mark" aria-hidden="true">{_icon("shield-check", 20)}</span><strong>HackYourMates</strong></a>'
        f'{navigation}{account}</header><main>{messages}{body}</main>'
        '<footer>Fictional, consent-based practice. No real credentials are ever requested.</footer>'
        '</body></html>'
    )


def _auth_page(notice=None, alert=None):
    body = (
        '<section class="auth-hero"><span class="brand-mark big" aria-hidden="true">' + _icon("shield-check", 32) + '</span>'
        '<h1>Learn to spot the message that feels a little off.</h1>'
        '<p>Short lessons, then friendly practice attacks with people you know. Fictional, opt-in, and a bit competitive.</p></section>'
        '<section class="auth-grid">'
        '<article class="card"><h2>Sign in</h2>'
        '<form method="post" action="/login" class="stack">'
        '<label>Email address<input type="email" name="email" autocomplete="email" required></label>'
        '<label>Password<input type="password" name="password" autocomplete="current-password" required></label>'
        '<button type="submit" class="btn">Sign in</button></form></article>'
        '<article class="card"><h2>Create an account</h2>'
        '<form method="post" action="/register" class="stack">'
        '<label>Your name<input type="text" name="name" autocomplete="name" maxlength="80" required></label>'
        '<label>Email address<input type="email" name="email" autocomplete="email" required></label>'
        '<label>Password<input type="password" name="password" autocomplete="new-password" minlength="12" required>'
        '<small>Use at least 12 characters. Email ownership is not verified in this demo.</small></label>'
        '<button type="submit" class="btn btn-secondary">Create account</button></form></article></section>'
    )
    return _layout("Welcome", body, notice=notice, alert=alert)


def _csrf(session):
    return f'<input type="hidden" name="csrf_token" value="{_escape(session.csrf_token)}">'


def _selected_group(groups, query):
    try:
        selected_id = int(query.get("group", [""])[0])
    except ValueError:
        selected_id = None
    return next((group for group in groups if group.id == selected_id), groups[0] if groups else None)


def _own_scores(application, session, groups):
    scores = []
    for group in groups:
        results = application.group_results(session.account_id, group.id)
        scores.append(next(entry for entry in results.leaderboard if entry.account_id == session.account_id))
    return scores


# --- Learn tab: training modules --------------------------------------------


def _shield_ring(done, total):
    circumference = 263.9  # 2 * pi * 42
    filled = circumference * done / total if total else 0
    percent = round(100 * done / total) if total else 0
    return (
        '<div class="shield-ring">'
        '<svg viewBox="0 0 100 100" aria-hidden="true" focusable="false">'
        '<circle class="ring-track" cx="50" cy="50" r="42"/>'
        f'<circle class="ring-value" cx="50" cy="50" r="42" stroke-dasharray="{filled:.1f} {circumference}" transform="rotate(-90 50 50)"/></svg>'
        f'<span class="ring-center">{_icon("shield-check", 26)}<strong>{percent}%</strong></span>'
        '<small>Shield strength</small></div>'
    )


def _learn_page(application, session, notice=None, alert=None):
    chapters = application.learning_chapters(session.account_id)
    lessons = tuple(lesson for chapter in chapters for lesson in chapter.lessons)
    groups = application.groups_for(session.account_id)
    scores = _own_scores(application, session, groups)
    xp = sum(score.total_points for score in scores)
    first_lesson = lessons[0]
    badges = (
        ("First lesson", "Finish your first lesson", "book", first_lesson.completed),
        ("Well read", "Finish every beginner chapter", "shield", all(item.completed for item in lessons if item.level == "Beginner")),
        ("Clone spotter", "Finish the expert lessons", "eye", all(item.completed for item in lessons if item.level == "Expert")),
        ("Careful eye", "Report an attack before opening it", "flag", any(score.spotting_points for score in scores)),
        ("Practice host", "A mate opens one of your attacks", "target", any(score.launcher_points for score in scores)),
    )
    earned = sum(1 for badge in badges if badge[3])
    launched = any(
        not exercise.is_test
        for group in groups
        for exercise in application.exercises_for_launcher(session.account_id, group.id)
    )

    def _module(lesson):
        kind = "Review" if lesson.is_review else ("" if lesson.level == "Beginner" else lesson.level)
        return {
            "title": lesson.title if not lesson.is_review else "Chapter review",
            "href": f"/lesson?slug={lesson.slug}", "icon": lesson.icon,
            "kind": kind, "done": lesson.completed, "mission": False,
            "meta": f"{len(lesson.questions)} questions",
        }

    mission = {
        "title": "Email attack with mates", "href": "/practice", "icon": "target",
        "kind": "Mission", "done": launched, "mission": True, "meta": "With your group",
    }
    chapter_modules = []
    for chapter in chapters:
        items = [_module(lesson) for lesson in chapter.lessons]
        if chapter.number == 1:
            items.insert(1, mission)
        chapter_modules.append((chapter, items))
    modules = [module for _chapter, items in chapter_modules for module in items]
    next_module = next((module for module in modules if not module["done"]), None)

    sections = ""
    number = 0
    for chapter, items in chapter_modules:
        cards = ""
        for module in items:
            number += 1
            is_next = module is next_module
            state = "done" if module["done"] else ("current" if is_next else "open")
            if module["done"]:
                status = f'<span class="status status-secured">{_icon("shield-check", 15)}Secured</span>'
            elif is_next:
                status = f'<span class="status status-next">{_icon("next", 15)}Start</span>'
            else:
                status = '<span class="status">Not started</span>'
            state_label = {"done": "secured", "current": "up next", "open": "not started"}[state]
            kind_tag = f'<span class="module-kind">{_escape(module["kind"])}</span>' if module["kind"] else ""
            cards += (
                f'<li class="module state-{state}{" mission" if module["mission"] else ""}">'
                f'<a href="{module["href"]}" aria-label="{_escape(module["title"])}, {state_label}">'
                f'<span class="module-top"><span>{"MSN" if module["mission"] else "MOD"} {number:02d}</span>'
                f'{kind_tag}</span>'
                f'<span class="module-icon">{_icon(module["icon"], 24)}</span>'
                f'<strong>{_escape(module["title"])}</strong>'
                f'<small class="module-meta">{_escape(module["meta"])}</small>{status}</a></li>'
            )
        chapter_done = sum(1 for module in items if module["done"])
        is_open = (next_module in items) if next_module is not None else chapter is chapter_modules[-1][0]
        sections += (
            f'<details class="chapter"{" open" if is_open else ""}>'
            f'<summary class="chapter-head"><span class="chapter-no">Chapter {chapter.number}</span>'
            f'<span class="chapter-title"><strong>{_escape(chapter.title)}</strong>'
            f'<span>{_escape(chapter.blurb)}</span></span>'
            f'<span class="level level-{_escape(chapter.level.lower())}">{_escape(chapter.level)}</span>'
            f'<span class="chapter-progress">{chapter_done}/{len(items)}</span>'
            f'<span class="chapter-chevron" aria-hidden="true">{_icon("next", 18)}</span></summary>'
            f'<ol class="modules" aria-label="{_escape(chapter.title)} modules">{cards}</ol></details>'
        )

    badge_items = "".join(
        f'<li class="badge{" earned" if has_badge else ""}"><span class="hex">{_icon(icon if has_badge else "lock", 20)}</span>'
        f'<span><strong>{_escape(name)}</strong><small>{"Earned" if has_badge else _escape(hint)}</small></span></li>'
        for name, hint, icon, has_badge in badges
    )
    done = sum(1 for module in modules if module["done"])
    if next_module is None:
        action = '<a class="btn btn-on-dark" href="/lesson">Review the modules</a>'
    else:
        action = f'<a class="btn btn-on-dark" href="{next_module["href"]}">{"Start training" if done == 0 else "Continue training"}</a>'
    body = (
        '<div class="learn-layout">'
        '<dl class="stat-strip" aria-label="Your progress">'
        f'<div><dt>XP</dt><dd>{_icon("bolt", 18)}{xp}</dd></div>'
        f'<div><dt>Secured</dt><dd>{done}/{len(modules)}</dd></div>'
        f'<div><dt>Badges</dt><dd>{earned}/{len(badges)}</dd></div></dl>'
        '<section class="learn-main">'
        '<header class="briefing"><div class="briefing-copy"><small>Four chapters · beginner to expert</small>'
        '<h1>Train your scam radar</h1>'
        '<p>From passwords to cloned voices and faces: each chapter gets harder, and ends with a review that repeats what you learned.</p>'
        f'{action}</div>{_shield_ring(done, len(modules))}</header>'
        f'{sections}'
        '</section>'
        f'<section class="card badges-card"><h2>Badges</h2><ul class="badge-list">{badge_items}</ul></section>'
        '</div>'
    )
    return _layout("Learn", body, session, notice=notice, alert=alert, active="learn")


# --- Practice tab ----------------------------------------------------------


def _group_switcher(groups, selected_group):
    chips = "".join(
        f'<a class="chip{" selected" if group.id == selected_group.id else ""}" href="/practice?group={group.id}"'
        f'{" aria-current=\"true\"" if group.id == selected_group.id else ""}>{_escape(group.name)}</a>'
        for group in groups
    )
    return (
        f'<nav class="group-switch" aria-label="Your groups">{chips}'
        f'<a class="chip chip-add" href="/groups/new">{_icon("plus", 16)}New group</a></nav>'
    )


_LOG_KIND = {
    "hooked": "Took the bait",
    "spotted": "Spotted it",
    "waiting": "Waiting",
    "scheduled": "Scheduled",
    "sending": "Sending",
    "failed": "Not delivered",
}


LOG_PREVIEW = 6


def _log_kind(entry):
    if entry.delivery_status == "failed":
        return "failed"
    if entry.delivery_status == "scheduled":
        return "scheduled"
    if entry.delivery_status == "pending":
        return "sending"
    if entry.outcome == "clicked":
        return "hooked"
    if entry.outcome == "reported":
        return "spotted"
    return "waiting"


def _attack_log(application, session, group_id):
    entries = application.attack_log(session.account_id, group_id)

    def person(account_id, name):
        label = "You" if account_id == session.account_id else name
        return f'<span class="avatar sm" aria-hidden="true">{_initial(name)}</span><span class="log-name">{_escape(label)}</span>'

    rows = []
    for entry in entries:
        kind = _log_kind(entry)
        test_tag = '<span class="pill pill-test">Test</span>' if entry.is_test else ""
        inner = (
            f'<span class="log-pair">{person(entry.launcher_id, entry.launcher_name)}'
            f'<span class="log-arrow">{_icon("arrow", 16)}<span class="visually-hidden">attacked</span></span>'
            f'{person(entry.recipient_id, entry.recipient_name)}</span>'
            f'<span class="log-meta">{test_tag}<span class="pill pill-{kind}">{_LOG_KIND[kind]}</span>'
            f'<small>{_escape(_short_date(entry.happened_at))}</small></span>'
        )
        if entry.launcher_id == session.account_id:
            rows.append(f'<li class="log-row log-{kind}"><a href="/results/{entry.exercise_id}">{inner}</a></li>')
        else:
            rows.append(f'<li class="log-row log-{kind}"><div>{inner}</div></li>')
    resolved = [entry for entry in entries if not entry.is_test]
    hooked = sum(1 for entry in resolved if _log_kind(entry) == "hooked")
    spotted = sum(1 for entry in resolved if _log_kind(entry) == "spotted")
    summary = (
        f'<p class="log-summary"><span class="dot dot-hooked"></span>{hooked} took the bait'
        f'<span class="dot dot-spotted"></span>{spotted} spotted it</p>'
    )
    return (
        '<section class="card log-card" aria-labelledby="log-title">'
        f'<div class="card-title">{_icon("hook")}<h2 id="log-title">Attack log</h2></div>'
        + summary
        + (f'<ul class="log-list">{"".join(rows[:LOG_PREVIEW])}</ul>' if rows else
           '<p class="muted">No attacks yet. Results show up here once someone spots one or takes the bait.</p>')
        + (f'<details class="log-more"><summary>Show {len(rows) - LOG_PREVIEW} more</summary>'
           f'<ul class="log-list">{"".join(rows[LOG_PREVIEW:])}</ul></details>' if len(rows) > LOG_PREVIEW else "")
        + '<p class="fine-print">Open attacks stay hidden until the target reports or reveals them. Only the sender sees them before then.</p>'
        '</section>'
    )


def _report_card(session):
    return (
        '<section class="card report-card" id="report" aria-labelledby="report-title">'
        f'<div class="card-title">{_icon("flag")}<h2 id="report-title">Got a suspicious email?</h2></div>'
        '<p>Report it with the code in the email <strong>before</strong> you open the link. Spotting it first earns +1 XP.</p>'
        '<form method="post" action="/exercises/report" class="report-form">'
        f'{_csrf(session)}<label class="visually-hidden" for="report-code">Reporting code</label>'
        '<input id="report-code" name="report_code" maxlength="20" autocomplete="off" placeholder="Code from the email" required>'
        '<button class="btn btn-secondary" type="submit">Report</button></form></section>'
    )


def _practice_page(application, session, query, notice=None, alert=None):
    groups = application.groups_for(session.account_id)
    selected = _selected_group(groups, query)
    if selected is None:
        body = (
            '<section class="card empty-state">'
            f'<span class="empty-icon">{_icon("users", 36)}</span>'
            '<h1>Practice with your mates</h1>'
            '<p>Start a private group, share the invite code, and take turns sending each other fictional phishing emails. Whoever spots them earns XP.</p>'
            '<div class="button-row"><a class="btn" href="/groups/new#create">Create a group</a>'
            '<a class="btn btn-secondary" href="/groups/new#join">Join with a code</a></div></section>'
            + _report_card(session)
        )
        return _layout("Practice", body, session, notice=notice, alert=alert, active="practice")

    group_id = selected.id
    details = application.group_details(session.account_id, group_id)
    members = {participant.id: participant for participant in details.members}
    me = members[session.account_id]
    receiving = sum(1 for participant in details.members if participant.consented_to_receive)
    targets = sum(1 for participant in details.members if participant.consented_to_receive and participant.id != session.account_id)

    consent = ""
    if not me.consented_to_receive:
        consent = (
            '<section class="consent-callout"><div><strong>You are not receiving attacks in this group.</strong>'
            '<span>Membership and receiving are separate. Opt in to be a target and earn spotting XP.</span></div>'
            '<form method="post" action="/groups/consent">'
            f'{_csrf(session)}<input type="hidden" name="group_id" value="{group_id}">'
            '<button class="btn btn-small" type="submit">I agree to receive attacks</button></form></section>'
        )

    group_hero = (
        '<section class="group-hero">'
        f'<span class="group-avatar" aria-hidden="true">{_initial(details.name)}</span>'
        f'<div class="group-copy"><h1>{_escape(details.name)}</h1>'
        f'<p>{len(details.members)} member{"s" if len(details.members) != 1 else ""} · {receiving} receiving attacks</p></div>'
        f'<div class="invite"><small>Invite code</small><strong>{_escape(details.invite_code)}</strong></div></section>'
    )

    attack_hint = (
        "Send a fictional phishing email to mates who opted in."
        if targets else "Nobody else can receive attacks yet. Share the invite code, or send a test to yourself."
    )
    attack_cta = (
        f'<a class="attack-cta" href="/practice/attack?group={group_id}">'
        f'<span class="attack-icon">{_icon("target", 28)}</span>'
        f'<span class="attack-copy"><strong>Launch an attack</strong><small>{attack_hint}</small></span>'
        f'<span class="attack-go" aria-hidden="true">{_icon("arrow", 22)}</span></a>'
    )

    results = application.group_results(session.account_id, group_id)
    rank_rows = ""
    for entry in results.leaderboard:
        is_me = entry.account_id == session.account_id
        participant = members.get(entry.account_id)
        detail = f"{entry.spotting_points} spotted · {entry.launcher_points} hooked"
        if participant is not None and not participant.consented_to_receive:
            detail += " · not receiving"
        rank_rows += (
            f'<li class="rank-row{" me" if is_me else ""}">'
            f'<span class="rank-pos pos-{min(entry.rank, 4)}">{entry.rank}</span>'
            f'<span class="avatar" aria-hidden="true">{_initial(entry.name)}</span>'
            f'<span class="rank-name"><strong>{_escape(entry.name)}{" <em>You</em>" if is_me else ""}</strong><small>{detail}</small></span>'
            f'<span class="rank-xp">{entry.total_points}<small>XP</small></span></li>'
        )
    ranking = (
        '<section class="card ranking" aria-labelledby="ranking-title">'
        f'<div class="card-title">{_icon("trophy")}<h2 id="ranking-title">Ranking</h2></div>'
        '<p class="hint">Spot an attack first: +1 XP · Hook a mate: +1 XP</p>'
        f'<ol class="rank-list">{rank_rows}</ol></section>'
    )

    body = (
        _group_switcher(groups, selected) + group_hero + consent +
        '<div class="practice-grid"><div class="practice-main">' + attack_cta
        + _attack_log(application, session, group_id) + '</div>'
        '<div class="practice-side">' + ranking + _report_card(session) + '</div></div>'
    )
    return _layout("Practice", body, session, notice=notice, alert=alert, active="practice")


def _attack_page(application, session, group_id, alert=None):
    details = application.group_details(session.account_id, group_id)
    account = application.account(session.account_id)
    targets = [participant for participant in details.members if participant.id != session.account_id and participant.consented_to_receive]
    if targets:
        target_options = '<div class="target-grid">' + "".join(
            '<label class="target"><input type="checkbox" name="recipient_ids" '
            f'value="{participant.id}"><span class="avatar" aria-hidden="true">{_initial(participant.name)}</span>'
            f'<span class="target-name">{_escape(participant.name)}</span>'
            f'<span class="target-check" aria-hidden="true">{_icon("check", 16)}</span></label>'
            for participant in targets
        ) + '</div>'
    else:
        target_options = (
            '<p class="empty-note">Nobody else in this group has agreed to receive attacks yet. '
            f'Share the invite code <strong>{_escape(details.invite_code)}</strong>, or send a test run to yourself below.</p>'
        )
    locked_baits = "".join(
        f'<div class="bait locked" aria-disabled="true"><span class="bait-icon">{_icon(icon)}</span>'
        f'<strong>{label}</strong><small>Soon</small></div>'
        for icon, label in (("chat", "Text message"), ("phone", "Phone call"), ("qr", "QR code"))
    )
    ai_is_configured = getattr(application.content_generator, "configured", False)
    ai_note = (
        ("The email text is personalized by AI from the group's name and description. " if ai_is_configured
         else "The email uses prepared text that mentions this group. ")
        + "Member names, email addresses, personal links, and report codes never leave the app. "
        "If AI is unavailable, prepared text is used."
    )
    body = (
        f'<a class="back-link" href="/practice?group={group_id}">{_icon("back", 18)}{_escape(details.name)}</a>'
        '<div class="attack-layout"><div>'
        '<header class="attack-head">'
        '<h1>Launch an attack</h1>'
        '<p>Pick the bait, choose your targets, and see who spots it. It is fictional and only reaches mates who opted in.</p></header>'
        '<form method="post" action="/exercises/launch" class="attack-form">'
        f'{_csrf(session)}<input type="hidden" name="group_id" value="{group_id}">'
        '<fieldset class="card form-step"><legend><span class="step-num">1</span>Pick the bait</legend>'
        '<div class="bait-grid"><label class="bait"><input type="radio" name="scenario_slug" value="university-tuition-credit" checked>'
        f'<span class="bait-icon">{_icon("mail")}</span><strong>University tuition credit</strong><small>Email</small></label>'
        f'{locked_baits}</div></fieldset>'
        '<fieldset class="card form-step"><legend><span class="step-num">2</span>Choose your targets</legend>'
        f'{target_options}</fieldset>'
        '<fieldset class="card form-step"><legend><span class="step-num">3</span>When should it land?</legend>'
        '<div class="segmented"><label><input type="radio" name="delivery_mode" value="now" checked><span>Right now</span></label>'
        '<label><input type="radio" name="delivery_mode" value="schedule"><span>Later</span></label></div>'
        '<label class="schedule-field">Date and time<input type="datetime-local" name="scheduled_for" disabled>'
        '<input type="hidden" name="timezone_name" value="UTC"><small>In your local time.</small></label></fieldset>'
        f'<p class="fine-print">{_icon("shield", 18)}<span>{_escape(ai_note)}</span></p>'
        f'<button type="submit" class="btn btn-attack btn-block"{" disabled" if not targets else ""}>{_icon("send", 20)}Send attack</button>'
        '</form></div>'
        '<aside class="card test-card" aria-labelledby="test-title">'
        f'<div class="card-title">{_icon("flask")}<h2 id="test-title">Test run</h2></div>'
        f'<p>Send the same email to yourself at <strong>{_escape(account.email)}</strong> to check that delivery, the reveal link, and the report code work.</p>'
        '<ul class="test-points"><li>No XP for anyone</li><li>Only you see it in the attack log</li></ul>'
        '<form method="post" action="/exercises/test">'
        f'{_csrf(session)}<input type="hidden" name="group_id" value="{group_id}">'
        f'<button type="submit" class="btn btn-secondary btn-block">{_icon("mail", 20)}Send a test to me</button></form>'
        '</aside></div>'
        '<script>(()=>{const form=document.querySelector("form[action=\'/exercises/launch\']");if(!form)return;'
        'const time=form.querySelector("input[name=scheduled_for]");const zone=form.querySelector("input[name=timezone_name]");'
        'const radios=form.querySelectorAll("input[name=delivery_mode]");const update=()=>{const scheduled=form.querySelector("input[name=delivery_mode]:checked").value==="schedule";time.disabled=!scheduled;time.required=scheduled;};'
        'try{zone.value=Intl.DateTimeFormat().resolvedOptions().timeZone||"UTC";}catch{}radios.forEach(r=>r.addEventListener("change",update));update();})();</script>'
    )
    return _layout("Launch an attack", body, session, alert=alert, active="practice")


def _groups_page(session, notice=None, alert=None):
    body = (
        f'<a class="back-link" href="/practice">{_icon("back", 18)}Practice</a>'
        '<section class="auth-grid">'
        '<article class="card" id="create"><h1 class="h2">Create a private group</h1>'
        '<form method="post" action="/groups/create" class="stack">'
        f'{_csrf(session)}<label>Group name<input name="name" maxlength="80" required></label>'
        '<label>Short description<textarea name="description" rows="3" maxlength="500"></textarea>'
        '<small>May be used to personalize attack emails. Keep private details out.</small></label>'
        '<label class="check"><input type="checkbox" name="consent_to_receive" value="yes">'
        '<span>I also agree to receive simulated attacks in this group. This is separate from membership.</span></label>'
        '<button type="submit" class="btn">Create group</button></form></article>'
        '<article class="card" id="join"><h2>Join with an invite code</h2>'
        '<form method="post" action="/groups/join" class="stack">'
        f'{_csrf(session)}<label>Invite code<input name="invite_code" autocomplete="off" required></label>'
        '<label class="check"><input type="checkbox" name="consent_to_receive" value="yes" required>'
        '<span>I agree to receive simulated phishing exercises from members of this group.</span></label>'
        '<button type="submit" class="btn btn-secondary">Join group</button></form></article></section>'
    )
    return _layout("New group", body, session, notice=notice, alert=alert, active="practice")


# --- Other pages -----------------------------------------------------------


def _lesson_page(application, session, answer=None, notice=None, alert=None, slug=None):
    lessons = application.learning_path(session.account_id)
    index = next((i for i, item in enumerate(lessons) if item.slug == slug), 0)
    lesson = lessons[index]
    content = "".join(f'<p>{_escape(paragraph)}</p>' for paragraph in lesson.content)
    results = answer.results if answer else ()
    blocks = ""
    for number, question in enumerate(lesson.questions):
        result = results[number] if number < len(results) else None
        selected = set(result.selected) if result else set()
        input_type = "checkbox" if question.kind == "spot" else "radio"
        required = ' required' if input_type == "radio" else ""
        options = "".join(
            f'<label class="answer-option"><input type="{input_type}" name="answer_{number}" value="{option_index}"'
            f'{" checked" if option_index in selected else ""}{required}><span>{_escape(option)}</span></label>'
            for option_index, option in enumerate(question.options)
        )
        scene = ""
        if question.scene:
            label, text = question.scene
            scene = (
                f'<figure class="scene"><figcaption>{_escape(label)}</figcaption>'
                f'<pre>{_escape(text)}</pre></figure>'
            )
        hint = "Select every red flag." if question.kind == "spot" else "Pick one answer."
        verdict = ""
        state = ""
        if result:
            state = " is-correct" if result.correct else " is-wrong"
            verdict = (
                f'<p class="verdict{" verdict-ok" if result.correct else " verdict-bad"}" role="status">'
                f'{_icon("shield-check" if result.correct else "flag", 16)}{_escape(result.explanation)}</p>'
            )
        blocks += (
            f'<div class="question{state}" role="group" aria-labelledby="q{number}-title">'
            f'<p class="q-title" id="q{number}-title"><span class="q-no">Q{number + 1}</span>{_escape(question.prompt)}</p>'
            f'{scene}<small class="q-hint">{hint}</small><div class="answer-list">{options}</div>{verdict}</div>'
        )
    summary = ""
    if answer:
        summary = f'<div class="{"notice" if answer.correct else "alert"}" role="status">{_escape(answer.feedback)}</div>'
    following = lessons[index + 1] if index + 1 < len(lessons) else None
    finish = ""
    if answer and answer.correct:
        finish = f'<a class="btn btn-block" href="/lesson?slug={_escape(following.slug)}">{_icon("next", 18)}Next: {_escape(following.title)}</a>' if following else ""
        finish += f'<a class="btn btn-secondary btn-block" href="/">{_icon("shield-check", 18)}Back to training</a>'
    dots = "".join(
        f'<span class="dot{" dot-ok" if results and results[n].correct else (" dot-bad" if results else "")}"></span>'
        for n in range(len(lesson.questions))
    )
    completion = (f'<span class="status status-secured">{_icon("shield-check", 15)}Secured</span>' if lesson.completed
                  else '<span class="status">Not started</span>')
    kicker_level = "Review" if lesson.is_review else lesson.level
    body = (
        f'<a class="back-link" href="/">{_icon("back", 18)}Training</a>'
        '<section class="lesson-layout"><article class="card lesson-card">'
        f'<div class="lesson-head"><span class="module-icon">{_icon(lesson.icon, 24)}</span>'
        f'<small class="kicker">{_escape(kicker_level)} · Module {index + 1} of {len(lessons)}</small>{completion}</div>'
        f'<h1>{_escape(lesson.title)}</h1>{content}</article>'
        '<article class="card question-card"><div class="q-head"><small class="kicker">Check your understanding</small>'
        f'<span class="dots" aria-hidden="true">{dots}</span></div>{summary}'
        f'<form method="post" action="/lessons/{_escape(lesson.slug)}/answer" class="stack">'
        f'{_csrf(session)}{blocks}<button class="btn btn-block" type="submit">Check answers</button></form>'
        f'{finish}<p class="muted">Answer every question. You can retry as often as you like; the lesson is secured when all answers are correct.</p></article></section>'
    )
    return _layout(lesson.title, body, session, notice=notice, alert=alert, active="learn")


def _results_page(details, session):
    outcome_text = {"clicked": ("hooked", "Took the bait"), "reported": ("spotted", "Spotted it")}
    rows = ""
    for recipient in details.recipients:
        kind, text = outcome_text.get(recipient.outcome, ("waiting", "No answer yet"))
        rows += (
            f'<li class="rank-row log-{kind}">'
            f'<span class="avatar" aria-hidden="true">{_initial(recipient.name)}</span>'
            f'<span class="rank-name"><strong>{_escape(recipient.name)}</strong>'
            f'<small>Delivery: <span class="state state-{_escape(recipient.delivery_status)}">{_escape(recipient.delivery_status.title())}</span></small></span>'
            f'<span class="pill pill-{kind}">{_escape(text)}</span></li>'
        )
    body = (
        f'<a class="back-link" href="/practice?group={details.group_id}">{_icon("back", 18)}Practice</a>'
        '<section class="card results-card"><small class="kicker">Attack results</small>'
        f'<h1>{_escape(details.scenario_title)}</h1><p>Launched by <strong>{_escape(details.launcher_name)}</strong></p>'
        f'<ul class="rank-list">{rows}</ul>'
        '<a class="btn btn-secondary" href="/lesson">Open the matching lesson</a></section>'
    )
    return _layout("Attack results", body, session, active="practice")


def _reveal_result(result):
    body = (
        f'<section class="reveal-card card"><span class="reveal-icon">{_icon("shield-check", 30)}</span>'
        '<small class="kicker">Practice exercise revealed</small><h1>This was a simulation.</h1>'
        f'<p><strong>{_escape(result.scenario_title)}</strong> was launched by {_escape(result.launcher_name)}.</p>'
        '<p>Pause when an unexpected message creates urgency, check the link destination, and verify claims through a source you already trust.</p>'
        '<a class="btn" href="/lesson">Open the matching lesson</a></section>'
    )
    return _layout("Exercise revealed", body)


def _reveal_confirmation(token):
    body = (
        f'<section class="reveal-card card"><span class="reveal-icon">{_icon("eye", 30)}</span>'
        '<small class="kicker">One more step</small><h1>Ready to reveal?</h1>'
        '<p>Press the button to record that you opened this exercise and see the explanation.</p>'
        f'<form method="post" action="/exercise/{_escape(token)}/reveal"><button class="btn" type="submit">Reveal exercise</button></form>'
        '<p class="muted">Opening this page alone does not change the exercise outcome.</p></section>'
    )
    return _layout("Reveal exercise", body)


def _exercise_not_found():
    body = '<section class="card reveal-card"><h1>Exercise not found</h1><p>This link is invalid or the message was not delivered.</p></section>'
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
            return {key: entries if key == "recipient_ids" or key.startswith("answer_") else entries[-1] for key, entries in values.items()}

        def _require_csrf(self, form, session):
            supplied = form.get("csrf_token", "")
            if not session or not secrets.compare_digest(supplied, session.csrf_token):
                raise AuthorizationError("Your session expired. Sign in again and retry.")

        def _require_session(self):
            session = self._session()
            if session is None:
                raise AuthorizationError("Sign in to continue.")
            return session

        posted_form = {}

        def _show_error(self, message, status=400, session=None):
            if session is None:
                session = self._session()
            if not session:
                return self._send_html(_auth_page(alert=message), status)
            parts = urlsplit(self.path)
            path = parts.path
            query = parse_qs(parts.query)
            group_id = self.posted_form.get("group_id") or query.get("group", [""])[0]
            if group_id:
                query["group"] = [str(group_id)]
            if path == "/lesson" or path.startswith("/lessons/"):
                return self._send_html(_lesson_page(application, session, alert=message, slug=query.get("slug", [None])[0]), status)
            if path in ("/groups/new", "/groups/create", "/groups/join"):
                return self._send_html(_groups_page(session, alert=message), status)
            if path in ("/practice/attack", "/exercises/launch", "/exercises/test"):
                try:
                    return self._send_html(_attack_page(application, session, int(group_id), alert=message), status)
                except (ValueError, HackYourMatesError):
                    pass
            if path.startswith(("/practice", "/results/", "/groups/", "/exercises/")):
                return self._send_html(_practice_page(application, session, query, alert=message), status)
            return self._send_html(_learn_page(application, session, alert=message), status)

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
                return self._send_html(_learn_page(application, session, notice) if session else _auth_page(notice))
            if path in ("/lesson", "/practice", "/practice/attack", "/groups/new") and session is None:
                return self._redirect("/?notice=Sign%20in%20to%20continue.")
            if path == "/lesson":
                return self._send_html(_lesson_page(application, session, notice=notice, slug=query.get("slug", [None])[0]))
            if path == "/practice":
                return self._send_html(_practice_page(application, session, query, notice))
            if path == "/practice/attack":
                try:
                    group_id = int(query.get("group", [""])[0])
                    return self._send_html(_attack_page(application, session, group_id))
                except (ValueError, HackYourMatesError):
                    return self._redirect("/practice")
            if path == "/groups/new":
                return self._send_html(_groups_page(session, notice))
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
            self.posted_form = {}
            try:
                form = self._form()
                self.posted_form = form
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
                    return self._redirect(f"/practice?{urlencode({'group': group.id, 'notice': 'Your private group is ready. Share its invite code with people you know.'})}")
                if path == "/groups/join":
                    group = application.join_group(
                        session.account_id,
                        form.get("invite_code"),
                        consent_to_receive=form.get("consent_to_receive") == "yes",
                    )
                    return self._redirect(f"/practice?{urlencode({'group': group.id, 'notice': f'You joined {group.name}.'})}")
                if path == "/groups/consent":
                    group_id = self._integer(form.get("group_id"), "Group")
                    application.consent_to_receive(session.account_id, group_id)
                    return self._redirect(f"/practice?{urlencode({'group': group_id, 'notice': 'You agreed to receive simulated attacks in this group.'})}")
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
                    message = "Attack scheduled." if exercise.status == "scheduled" else "Attack sent. Watch the outcomes under Your attacks."
                    return self._redirect(f"/practice?{urlencode({'group': group_id, 'notice': message})}")
                if path == "/exercises/test":
                    group_id = self._integer(form.get("group_id"), "Group")
                    exercise = application.send_test_exercise(session.account_id, group_id)
                    if exercise.recipients[0].delivery_status == "sent":
                        message = "Test email sent to you. Open it and try the reveal link, or report its code here. No XP is awarded."
                    else:
                        message = "The test email could not be delivered. Check the SMTP settings in the runbook."
                    return self._redirect(f"/practice?{urlencode({'group': group_id, 'notice': message})}")
                if path == "/exercises/report":
                    result = application.report_exercise(session.account_id, form.get("report_code"))
                    message = "Report recorded and one spotting point awarded." if result.spotting_point_awarded else "Report recorded. No spotting point was awarded."
                    return self._redirect(f"/practice?{urlencode({'notice': message})}")
                if path.startswith("/lessons/") and path.endswith("/answer"):
                    lesson_slug = path.removeprefix("/lessons/").removesuffix("/answer")
                    chosen = {}
                    for key, value in form.items():
                        if key.startswith("answer_") and key.removeprefix("answer_").isdigit():
                            chosen[int(key.removeprefix("answer_"))] = value
                    answer = application.answer_lesson(session.account_id, lesson_slug, chosen)
                    return self._send_html(_lesson_page(application, session, answer, slug=lesson_slug))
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
