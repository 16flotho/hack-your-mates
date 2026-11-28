import argparse

from .email_delivery import ExerciseEmail, SMTPEmailDelivery


def main():
    parser = argparse.ArgumentParser(description="Send an email delivery check to an address you choose.")
    parser.add_argument("--to", required=True, help="Recipient address for the one-time delivery check")
    args = parser.parse_args()
    delivery = SMTPEmailDelivery.from_environment()
    delivery.send(
        ExerciseEmail(
            args.to,
            "there",
            "",
            "",
            "",
            "This is a one-time HackYourMates email delivery check. No exercise has been launched.\n",
            subject="HackYourMates email delivery check",
        )
    )
    print(f"Email delivery check sent to {args.to}.")


if __name__ == "__main__":
    main()
