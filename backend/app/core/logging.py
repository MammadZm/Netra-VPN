import json
import logging
import re
from datetime import UTC, datetime
from typing import Any

SENSITIVE_KEYS = frozenset(
    {
        "password",
        "password_hash",
        "passwd",
        "psk",
        "preshared_key",
        "secret",
        "token",
        "access_token",
        "refresh_token",
        "authorization",
        "private_key",
        "encrypted_credentials",
        "credentials",
        "vpn_encryption_key",
        "jwt_secret_key",
    }
)

_BEARER_PATTERN = re.compile(r"(?i)Bearer\s+[A-Za-z0-9._~+/=-]+")
_SECRET_PAIR_PATTERN = re.compile(
    r"(?i)\b(password|passwd|psk|preshared|secret|token|access_token|refresh_token|authorization)\b"
    r"\"?\s*[=:]\s*\"?[^\s\"&;,}]+"
)
_ALLOWED_EXTRA_FIELDS = (
    "event",
    "user_id",
    "request_id",
    "method",
    "path",
    "status_code",
    "duration_ms",
)


def redact_text(value: str) -> str:
    redacted = _BEARER_PATTERN.sub("Bearer [REDACTED]", value)
    return _SECRET_PAIR_PATTERN.sub(lambda match: f"{match.group(1)}=[REDACTED]", redacted)


def redact_value(value: Any) -> Any:
    if isinstance(value, str):
        return redact_text(value)
    if isinstance(value, dict):
        return redact_mapping(value)
    if isinstance(value, (list, tuple)):
        return [redact_value(item) for item in value]
    return value


def redact_mapping(data: dict[str, Any]) -> dict[str, Any]:
    clean: dict[str, Any] = {}
    for key, value in data.items():
        if key.lower() in SENSITIVE_KEYS:
            clean[key] = "[REDACTED]"
        else:
            clean[key] = redact_value(value)
    return clean


class JsonFormatter(logging.Formatter):
    def format(self, record: logging.LogRecord) -> str:
        payload: dict[str, Any] = {
            "timestamp": datetime.now(UTC).isoformat(),
            "level": record.levelname,
            "logger": record.name,
            "message": redact_text(record.getMessage()),
        }
        for field in _ALLOWED_EXTRA_FIELDS:
            value = record.__dict__.get(field)
            if value is not None:
                payload[field] = redact_text(str(value)) if isinstance(value, str) else value
        if record.exc_info:
            payload["exception"] = redact_text(self.formatException(record.exc_info))
        return json.dumps(payload, default=str)


def configure_logging(level: str = "INFO") -> None:
    handler = logging.StreamHandler()
    handler.setFormatter(JsonFormatter())
    root = logging.getLogger()
    root.handlers = [handler]
    root.setLevel(level.upper())
    # Keep noisy third-party loggers at WARNING unless debugging.
    logging.getLogger("uvicorn.access").setLevel(logging.WARNING)
