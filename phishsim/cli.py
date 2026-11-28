"""Command-line entry point: generate one email from a prompt, or run the web app."""

from __future__ import annotations

import argparse
import sys

from .generator import GenerationError, generator_from_environment
from . import web


def _generate(args) -> int:
    generator = generator_from_environment()
    try:
        content = generator.generate(args.prompt)
    except GenerationError as error:
        print(f"Generation failed: {error}", file=sys.stderr)
        return 1
    email_text = content.render(args.link)
    print(f"[{content.source}] Subject: {content.subject}\n")
    print(email_text)
    return 0


def main(argv=None) -> int:
    parser = argparse.ArgumentParser(
        prog="phishsim",
        description="Standalone phishing-awareness email generator.",
    )
    sub = parser.add_subparsers(dest="command")

    gen = sub.add_parser("generate", help="Generate one email from a prompt and print it.")
    gen.add_argument("prompt", help="The scenario to base the email on.")
    gen.add_argument(
        "--link",
        default="http://localhost:8000/learn",
        help="Awareness URL to insert as the call-to-action link.",
    )
    gen.set_defaults(func=_generate)

    serve = sub.add_parser("serve", help="Run the web app (default).")
    serve.add_argument("--host", default=None)
    serve.add_argument("--port", type=int, default=None)
    serve.set_defaults(func=None)

    args = parser.parse_args(argv)

    if args.command == "generate":
        return args.func(args)
    # Default and "serve" both start the web app.
    web.run(getattr(args, "host", None), getattr(args, "port", None))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
