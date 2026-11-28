import logging
import os

from .application import HackYourMates
from .content_generation import exercise_content_generator_from_environment
from .email_delivery import SMTPEmailDelivery
from .web import serve


def main():
    logging.basicConfig(level=os.environ.get("LOG_LEVEL", "INFO"))
    database_path = os.environ.get("DATABASE_PATH", "hackyourmates.sqlite3")
    public_base_url = os.environ.get("APP_BASE_URL", "http://localhost:8000")
    host = os.environ.get("HOST", "127.0.0.1")
    port = int(os.environ.get("PORT", "8000"))
    application = HackYourMates(
        database_path,
        email_delivery=SMTPEmailDelivery.from_environment(),
        public_base_url=public_base_url,
        content_generator=exercise_content_generator_from_environment(),
    )
    serve(application, host, port)


if __name__ == "__main__":
    main()
