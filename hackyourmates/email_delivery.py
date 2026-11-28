from dataclasses import dataclass
from email.message import EmailMessage as SMTPMessage
import os
import smtplib
import ssl


class EmailDeliveryNotConfigured(RuntimeError):
    pass


@dataclass(frozen=True)
class ExerciseEmail:
    recipient_email: str
    recipient_name: str
    launcher_name: str
    report_code: str
    reveal_url: str
    text: str
    subject: str = "A message from Northbridge University"


class SMTPEmailDelivery:
    """SMTP boundary for sending the demo's prepared exercise email."""

    def __init__(self, host, port, username, password, from_address, timeout=15):
        self.host = (host or "").strip()
        self.port = int(port or 587)
        self.username = username or ""
        self.password = password or ""
        self.from_address = (from_address or "").strip()
        self.timeout = timeout

    @classmethod
    def from_environment(cls):
        return cls(
            os.environ.get("SMTP_HOST"),
            os.environ.get("SMTP_PORT", "587"),
            os.environ.get("SMTP_USERNAME"),
            os.environ.get("SMTP_PASSWORD"),
            os.environ.get("SMTP_FROM_ADDRESS"),
        )

    @property
    def configured(self):
        return bool(self.host and self.from_address)

    def send(self, exercise_email):
        if not self.configured:
            raise EmailDeliveryNotConfigured("Email delivery is not configured.")
        message = SMTPMessage()
        message["From"] = self.from_address
        message["To"] = exercise_email.recipient_email
        message["Subject"] = exercise_email.subject
        message.set_content(exercise_email.text)
        context = ssl.create_default_context()
        smtp_class = smtplib.SMTP_SSL if self.port == 465 else smtplib.SMTP
        with smtp_class(self.host, self.port, timeout=self.timeout, **({"context": context} if self.port == 465 else {})) as smtp:
            if self.port != 465:
                smtp.ehlo()
                smtp.starttls(context=context)
                smtp.ehlo()
            if self.username:
                smtp.login(self.username, self.password)
            smtp.send_message(message)
