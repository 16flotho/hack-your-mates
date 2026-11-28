class HackYourMatesError(Exception):
    """Base class for errors the web interface can present to a participant."""


class NotFound(HackYourMatesError):
    pass


class AuthorizationError(HackYourMatesError):
    pass


class ConsentRequired(HackYourMatesError):
    pass


class InvalidInput(HackYourMatesError):
    pass
