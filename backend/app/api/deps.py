import uuid
from typing import Annotated

from fastapi import Depends, Request
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer
from sqlalchemy import select
from sqlalchemy.ext.asyncio import AsyncSession

from app.core.config import Settings
from app.core.errors import AppError
from app.core.rate_limit import InMemoryRateLimiter
from app.core.security import decode_access_token
from app.db.session import get_db
from app.models.user import User

_bearer = HTTPBearer(auto_error=False, scheme_name="BearerAuth")


def get_app_settings(request: Request) -> Settings:
    settings: Settings = request.app.state.settings
    return settings


def get_rate_limiter(request: Request) -> InMemoryRateLimiter:
    limiter: InMemoryRateLimiter = request.app.state.rate_limiter
    return limiter


def enforce_rate_limit(request: Request, key: str, *, limit: int, window_seconds: int) -> None:
    settings = get_app_settings(request)
    if not settings.rate_limit_enabled:
        return
    if not get_rate_limiter(request).allow(key, limit=limit, window_seconds=window_seconds):
        raise AppError(
            429,
            "rate_limited",
            "Too many requests. Try again shortly.",
            headers={"Retry-After": str(window_seconds)},
        )


def auth_rate_limit(request: Request) -> None:
    settings = get_app_settings(request)
    client_ip = request.client.host if request.client else "unknown"
    enforce_rate_limit(
        request,
        f"auth:{client_ip}",
        limit=settings.auth_rate_limit_requests,
        window_seconds=settings.auth_rate_limit_window_seconds,
    )


def _unauthorized(
    code: str = "authentication_required", message: str = "Authentication required"
) -> AppError:
    return AppError(
        401,
        code,
        message,
        headers={"WWW-Authenticate": "Bearer"},
    )


async def get_current_user(
    request: Request,
    credentials: Annotated[HTTPAuthorizationCredentials | None, Depends(_bearer)],
    db: Annotated[AsyncSession, Depends(get_db)],
) -> User:
    if credentials is None or credentials.scheme.lower() != "bearer" or not credentials.credentials:
        raise _unauthorized()
    settings = get_app_settings(request)
    try:
        payload = decode_access_token(credentials.credentials, settings)
        user_id = uuid.UUID(str(payload["sub"]))
    except (KeyError, TypeError, ValueError):
        raise _unauthorized("invalid_token", "Invalid or expired access token") from None
    result = await db.execute(select(User).where(User.id == user_id, User.is_active.is_(True)))
    user = result.scalar_one_or_none()
    if user is None:
        raise _unauthorized("invalid_token", "Invalid or expired access token")
    return user
