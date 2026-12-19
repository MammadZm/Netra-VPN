import logging
import secrets
import uuid
from datetime import timedelta

from sqlalchemy import select, update
from sqlalchemy.exc import IntegrityError
from sqlalchemy.ext.asyncio import AsyncSession
from starlette.concurrency import run_in_threadpool

from app.core.config import Settings
from app.core.errors import AppError
from app.core.security import (
    as_utc,
    create_access_token,
    generate_refresh_token,
    hash_password,
    hash_refresh_token,
    utcnow,
    verify_password,
)
from app.models.device import Device
from app.models.subscription import Subscription
from app.models.token import RefreshToken
from app.models.user import User
from app.schemas.auth import LoginRequest, RegisterRequest, TokenResponse

logger = logging.getLogger("netra.auth")
_DUMMY_PASSWORD_HASH = hash_password(secrets.token_urlsafe(32))


def _invalid_credentials() -> AppError:
    return AppError(
        401,
        "invalid_credentials",
        "Incorrect email or password",
        headers={"WWW-Authenticate": "Bearer"},
    )


def _invalid_refresh_token() -> AppError:
    return AppError(
        401,
        "invalid_refresh_token",
        "Refresh token is invalid or expired",
        headers={"WWW-Authenticate": "Bearer"},
    )


async def _issue_token_pair(
    db: AsyncSession,
    *,
    user_id: uuid.UUID,
    settings: Settings,
    family_id: uuid.UUID | None = None,
    device_id: uuid.UUID | None = None,
) -> tuple[TokenResponse, RefreshToken]:
    access_token, expires_in = create_access_token(user_id, settings)
    raw_refresh = generate_refresh_token()
    refresh_row = RefreshToken(
        user_id=user_id,
        device_id=device_id,
        token_hash=hash_refresh_token(raw_refresh),
        family_id=family_id or uuid.uuid4(),
        expires_at=utcnow() + timedelta(days=settings.refresh_token_expire_days),
    )
    db.add(refresh_row)
    await db.flush()
    token_response = TokenResponse(
        access_token=access_token,
        refresh_token=raw_refresh,
        expires_in=expires_in,
    )
    return token_response, refresh_row


async def register_user(db: AsyncSession, payload: RegisterRequest) -> User:
    existing = await db.execute(select(User.id).where(User.email == payload.email))
    if existing.scalar_one_or_none() is not None:
        raise AppError(409, "email_exists", "An account with this email already exists")
    user = User(
        email=payload.email,
        password_hash=await run_in_threadpool(hash_password, payload.password),
        display_name=payload.display_name,
    )
    db.add(user)
    try:
        await db.flush()
        now = utcnow()
        db.add(
            Subscription(
                user_id=user.id,
                plan="free",
                status="active",
                starts_at=now,
                expires_at=now + timedelta(days=30),
                traffic_used_bytes=0,
                traffic_limit_bytes=0,
                device_limit=2,
            )
        )
        await db.commit()
    except IntegrityError:
        await db.rollback()
        raise AppError(409, "email_exists", "An account with this email already exists") from None
    return user


async def login_user(db: AsyncSession, payload: LoginRequest, settings: Settings) -> TokenResponse:
    result = await db.execute(select(User).where(User.email == payload.email))
    user = result.scalar_one_or_none()
    if user is None:
        await run_in_threadpool(verify_password, payload.password, _DUMMY_PASSWORD_HASH)
        raise _invalid_credentials()
    password_ok = await run_in_threadpool(verify_password, payload.password, user.password_hash)
    if not password_ok or not user.is_active:
        raise _invalid_credentials()

    device_id: uuid.UUID | None = None
    if payload.device_id is not None:
        device = await db.get(Device, payload.device_id)
        if device is None or device.user_id != user.id:
            raise AppError(404, "device_not_found", "Device not found")
        device.last_seen_at = utcnow()
        device_id = device.id

    tokens, _ = await _issue_token_pair(
        db,
        user_id=user.id,
        settings=settings,
        device_id=device_id,
    )
    await db.commit()
    return tokens


async def _revoke_family(db: AsyncSession, family_id: uuid.UUID, revoked_at: object) -> None:
    await db.execute(
        update(RefreshToken)
        .where(RefreshToken.family_id == family_id, RefreshToken.revoked_at.is_(None))
        .values(revoked_at=revoked_at)
        .execution_options(synchronize_session=False)
    )


async def rotate_refresh_token(
    db: AsyncSession, raw_refresh_token: str, settings: Settings
) -> TokenResponse:
    result = await db.execute(
        select(RefreshToken)
        .where(RefreshToken.token_hash == hash_refresh_token(raw_refresh_token))
        .with_for_update()
    )
    token = result.scalar_one_or_none()
    if token is None:
        raise _invalid_refresh_token()

    now = utcnow()
    if token.revoked_at is not None:
        await _revoke_family(db, token.family_id, now)
        await db.commit()
        logger.warning(
            "Refresh token reuse detected; token family revoked",
            extra={"event": "refresh_reuse_detected", "user_id": str(token.user_id)},
        )
        raise _invalid_refresh_token()

    if as_utc(token.expires_at) <= now:
        token.revoked_at = now
        await db.commit()
        raise _invalid_refresh_token()

    user = await db.get(User, token.user_id)
    if user is None or not user.is_active:
        await _revoke_family(db, token.family_id, now)
        await db.commit()
        raise _invalid_refresh_token()

    tokens, replacement = await _issue_token_pair(
        db,
        user_id=user.id,
        settings=settings,
        family_id=token.family_id,
        device_id=token.device_id,
    )
    token.revoked_at = now
    token.replaced_by_id = replacement.id
    await db.commit()
    return tokens


async def logout_tokens(
    db: AsyncSession, user_id: uuid.UUID, raw_refresh_token: str | None
) -> None:
    now = utcnow()
    if raw_refresh_token:
        result = await db.execute(
            select(RefreshToken).where(
                RefreshToken.token_hash == hash_refresh_token(raw_refresh_token)
            )
        )
        token = result.scalar_one_or_none()
        if token is not None and token.user_id == user_id:
            await _revoke_family(db, token.family_id, now)
    else:
        await db.execute(
            update(RefreshToken)
            .where(RefreshToken.user_id == user_id, RefreshToken.revoked_at.is_(None))
            .values(revoked_at=now)
            .execution_options(synchronize_session=False)
        )
    await db.commit()
