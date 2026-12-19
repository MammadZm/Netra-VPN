import logging
import re
import time
import uuid
from collections.abc import AsyncIterator
from contextlib import asynccontextmanager

from fastapi import FastAPI, Request
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import Response

import app.models  # noqa: F401
from app.api.error_handlers import register_exception_handlers
from app.api.router import build_api_router
from app.core.config import Settings, get_settings
from app.core.crypto import SecretCipher
from app.core.logging import configure_logging
from app.core.rate_limit import InMemoryRateLimiter
from app.db.base import Base
from app.db.session import Database

logger = logging.getLogger("netra.http")
_REQUEST_ID_PATTERN = re.compile(r"^[A-Za-z0-9._-]{8,64}$")


@asynccontextmanager
async def lifespan(app: FastAPI) -> AsyncIterator[None]:
    settings: Settings = app.state.settings
    database: Database = app.state.database
    if settings.auto_create_tables:
        async with database.engine.begin() as connection:
            await connection.run_sync(Base.metadata.create_all)
    yield
    await database.dispose()


def create_app(settings: Settings | None = None) -> FastAPI:
    resolved_settings = settings or get_settings()
    configure_logging(resolved_settings.log_level)
    is_production = resolved_settings.environment == "production"

    application = FastAPI(
        title=resolved_settings.app_name,
        version=resolved_settings.app_version,
        docs_url=None if is_production else "/docs",
        redoc_url=None if is_production else "/redoc",
        openapi_url=None if is_production else "/openapi.json",
        lifespan=lifespan,
    )
    application.state.settings = resolved_settings
    application.state.database = Database(resolved_settings.database_url)
    application.state.cipher = SecretCipher(resolved_settings.vpn_encryption_key)
    application.state.rate_limiter = InMemoryRateLimiter()

    if resolved_settings.cors_origins:
        application.add_middleware(
            CORSMiddleware,
            allow_origins=resolved_settings.cors_origins,
            allow_credentials=True,
            allow_methods=["GET", "POST", "PATCH", "DELETE", "OPTIONS"],
            allow_headers=["Authorization", "Content-Type", "X-Request-ID"],
        )

    @application.middleware("http")
    async def request_context(request: Request, call_next: object) -> Response:
        incoming = request.headers.get("X-Request-ID", "")
        request.state.request_id = (
            incoming if _REQUEST_ID_PATTERN.fullmatch(incoming) else uuid.uuid4().hex
        )
        started = time.perf_counter()
        try:
            response: Response = await call_next(request)  # type: ignore[operator]
        except Exception:
            logger.error(
                "Request failed",
                extra={
                    "event": "request_failed",
                    "request_id": request.state.request_id,
                    "method": request.method,
                    "path": request.url.path,
                    "duration_ms": round((time.perf_counter() - started) * 1000, 2),
                },
            )
            raise
        response.headers["X-Request-ID"] = request.state.request_id
        response.headers.setdefault("X-Content-Type-Options", "nosniff")
        response.headers.setdefault("X-Frame-Options", "DENY")
        response.headers.setdefault("Referrer-Policy", "no-referrer")
        if is_production:
            response.headers.setdefault("Cache-Control", "no-store")
        logger.info(
            "HTTP request completed",
            extra={
                "event": "http_request",
                "request_id": request.state.request_id,
                "method": request.method,
                "path": request.url.path,
                "status_code": response.status_code,
                "duration_ms": round((time.perf_counter() - started) * 1000, 2),
            },
        )
        return response

    register_exception_handlers(application)
    application.include_router(build_api_router(resolved_settings))
    return application
