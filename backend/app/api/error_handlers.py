import logging
import uuid
from typing import Any

from fastapi import FastAPI, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse
from starlette.exceptions import HTTPException as StarletteHTTPException

from app.core.errors import AppError
from app.core.logging import redact_text

logger = logging.getLogger("netra.api")

_STATUS_DEFAULTS: dict[int, tuple[str, str]] = {
    400: ("bad_request", "Invalid request"),
    401: ("authentication_required", "Authentication required"),
    403: ("forbidden", "Access denied"),
    404: ("not_found", "Resource not found"),
    405: ("method_not_allowed", "Method not allowed"),
    409: ("conflict", "Request conflicts with the current state"),
    422: ("validation_error", "Request validation failed"),
    429: ("rate_limited", "Too many requests. Try again shortly."),
    500: ("internal_error", "An unexpected error occurred"),
    503: ("service_unavailable", "Service is temporarily unavailable"),
}


def _request_id(request: Request) -> str:
    existing = getattr(request.state, "request_id", None)
    if isinstance(existing, str) and existing:
        return existing
    generated = uuid.uuid4().hex
    request.state.request_id = generated
    return generated


def error_response(
    request: Request,
    *,
    status_code: int,
    code: str,
    message: str,
    details: list[dict[str, Any]] | None = None,
    headers: dict[str, str] | None = None,
) -> JSONResponse:
    body = {
        "error": {
            "code": code,
            "message": message,
            "details": details or [],
            "request_id": _request_id(request),
        }
    }
    return JSONResponse(status_code=status_code, content=body, headers=headers)


async def app_error_handler(request: Request, exc: AppError) -> JSONResponse:
    return error_response(
        request,
        status_code=exc.status_code,
        code=exc.code,
        message=exc.message,
        details=exc.details,
        headers=exc.headers or None,
    )


async def http_exception_handler(request: Request, exc: StarletteHTTPException) -> JSONResponse:
    code, message = _STATUS_DEFAULTS.get(
        exc.status_code,
        ("http_error", "Request could not be completed"),
    )
    headers = dict(exc.headers) if exc.headers else None
    return error_response(
        request,
        status_code=exc.status_code,
        code=code,
        message=message,
        headers=headers,
    )


async def validation_exception_handler(
    request: Request, exc: RequestValidationError
) -> JSONResponse:
    details: list[dict[str, str]] = []
    for error in exc.errors():
        location = [
            str(part)
            for part in error.get("loc", ())
            if part not in {"body", "query", "path", "header", "cookie"}
        ]
        details.append(
            {
                "field": ".".join(location) or "request",
                "issue": redact_text(str(error.get("msg", "Invalid value"))),
            }
        )
    return error_response(
        request,
        status_code=422,
        code="validation_error",
        message="Request validation failed",
        details=details,
    )


async def unhandled_exception_handler(request: Request, _exc: Exception) -> JSONResponse:
    settings = request.app.state.settings
    logger.error(
        "Unhandled server error",
        extra={
            "event": "unhandled_error",
            "request_id": _request_id(request),
            "method": request.method,
            "path": request.url.path,
            "user_id": str(getattr(request.state, "user_id", "")) or None,
        },
    )
    response = error_response(
        request,
        status_code=500,
        code="internal_error",
        message="An unexpected error occurred",
    )
    if not settings.debug:
        response.headers["Cache-Control"] = "no-store"
    return response


def register_exception_handlers(app: FastAPI) -> None:
    app.add_exception_handler(AppError, app_error_handler)  # type: ignore[arg-type]
    app.add_exception_handler(StarletteHTTPException, http_exception_handler)  # type: ignore[arg-type]
    app.add_exception_handler(RequestValidationError, validation_exception_handler)  # type: ignore[arg-type]
    app.add_exception_handler(Exception, unhandled_exception_handler)
