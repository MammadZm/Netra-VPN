from app.models.user import User
from httpx import AsyncClient
from sqlalchemy import select

from tests.helpers import (
    DEFAULT_PASSWORD,
    api,
    assert_error,
    login_user,
    register_user,
)


async def test_register_login_and_profile(client: AsyncClient, app: object) -> None:
    registered = await register_user(
        client,
        email="  User@Example.COM ",
        display_name="  Ada Lovelace  ",
    )
    assert registered["email"] == "user@example.com"
    assert registered["display_name"] == "Ada Lovelace"
    assert "password" not in registered
    assert "password_hash" not in registered

    duplicate = await client.post(
        api("/auth/register"),
        json={"email": "user@example.com", "password": DEFAULT_PASSWORD},
    )
    assert_error(duplicate, 409, "email_exists")

    bad_password = await client.post(
        api("/auth/login"),
        json={"email": "user@example.com", "password": "WrongPassword123!"},
    )
    bad_user = await client.post(
        api("/auth/login"),
        json={"email": "missing@example.com", "password": "WrongPassword123!"},
    )
    wrong_body = assert_error(bad_password, 401, "invalid_credentials")
    missing_body = assert_error(bad_user, 401, "invalid_credentials")
    assert wrong_body["error"]["message"] == missing_body["error"]["message"]

    tokens = await login_user(client, email="user@example.com")
    assert tokens["token_type"] == "bearer"
    assert tokens["expires_in"] > 0
    headers = {"Authorization": f"Bearer {tokens['access_token']}"}

    me = await client.get(api("/users/me"), headers=headers)
    assert me.status_code == 200
    assert me.json()["email"] == "user@example.com"

    updated = await client.patch(
        api("/users/me"),
        headers=headers,
        json={"display_name": "  Grace Hopper  "},
    )
    assert updated.status_code == 200
    assert updated.json()["display_name"] == "Grace Hopper"

    async with app.state.database.session_factory() as session:  # type: ignore[attr-defined]
        user = (await session.execute(select(User))).scalar_one()
    assert user.password_hash != DEFAULT_PASSWORD
    assert user.password_hash.startswith("$argon2id$")
    assert DEFAULT_PASSWORD not in user.password_hash

    missing = await client.get(api("/users/me"))
    assert_error(missing, 401, "authentication_required")
    assert missing.headers.get("www-authenticate") == "Bearer"


async def test_refresh_rotation_reuse_detection_and_logout(
    client: AsyncClient,
    app: object,
) -> None:
    await register_user(client)
    first = await login_user(client)

    refresh_one = await client.post(
        api("/auth/refresh"),
        json={"refresh_token": first["refresh_token"]},
    )
    assert refresh_one.status_code == 200
    second = refresh_one.json()
    assert second["refresh_token"] != first["refresh_token"]

    reused = await client.post(
        api("/auth/refresh"),
        json={"refresh_token": first["refresh_token"]},
    )
    assert_error(reused, 401, "invalid_refresh_token")

    # Reuse detection revokes the whole token family, including the rotated token.
    after_reuse = await client.post(
        api("/auth/refresh"),
        json={"refresh_token": second["refresh_token"]},
    )
    assert_error(after_reuse, 401, "invalid_refresh_token")

    third = await login_user(client)
    headers = {"Authorization": f"Bearer {third['access_token']}"}
    logout = await client.post(
        api("/auth/logout"),
        headers=headers,
        json={"refresh_token": third["refresh_token"]},
    )
    assert logout.status_code == 204
    after_logout = await client.post(
        api("/auth/refresh"),
        json={"refresh_token": third["refresh_token"]},
    )
    assert_error(after_logout, 401, "invalid_refresh_token")

    fourth = await login_user(client)
    headers = {"Authorization": f"Bearer {fourth['access_token']}"}
    bodyless_logout = await client.post(api("/auth/logout"), headers=headers)
    assert bodyless_logout.status_code == 204
    revoked = await client.post(
        api("/auth/refresh"),
        json={"refresh_token": fourth["refresh_token"]},
    )
    assert_error(revoked, 401, "invalid_refresh_token")

    async with app.state.database.session_factory() as session:  # type: ignore[attr-defined]
        from app.models.token import RefreshToken

        rows = (await session.execute(select(RefreshToken))).scalars().all()
    assert rows
    raw_tokens = {first["refresh_token"], second["refresh_token"], third["refresh_token"]}
    for row in rows:
        assert row.token_hash not in raw_tokens
        assert len(row.token_hash) == 64


async def test_invalid_and_expired_access_tokens(client: AsyncClient, settings: object) -> None:
    expired = await client.get(
        api("/users/me"),
        headers={"Authorization": "Bearer not-a-real-token"},
    )
    assert_error(expired, 401, "invalid_token")

    import jwt
    from app.core.security import utcnow

    payload = {
        "sub": "00000000-0000-0000-0000-000000000000",
        "iat": int(utcnow().timestamp()) - 3600,
        "exp": int(utcnow().timestamp()) - 60,
        "iss": settings.jwt_issuer,  # type: ignore[attr-defined]
        "type": "access",
    }
    token = jwt.encode(
        payload,
        settings.jwt_secret_key,  # type: ignore[attr-defined]
        algorithm=settings.jwt_algorithm,  # type: ignore[attr-defined]
    )
    response = await client.get(
        api("/users/me"),
        headers={"Authorization": f"Bearer {token}"},
    )
    assert_error(response, 401, "invalid_token")

    nonexistent_refresh = await client.post(
        api("/auth/refresh"),
        json={"refresh_token": "a" * 64},
    )
    assert_error(nonexistent_refresh, 401, "invalid_refresh_token")


async def test_validation_errors_do_not_echo_secrets(client: AsyncClient) -> None:
    weak_secret = "onlyletters-secret"
    response = await client.post(
        api("/auth/register"),
        json={"email": "valid@example.com", "password": weak_secret},
    )
    body = assert_error(response, 422, "validation_error")
    assert weak_secret not in response.text
    issues = " ".join(detail["issue"] for detail in body["error"]["details"])
    assert "letter and one digit" in issues

    extra = await client.post(
        api("/auth/register"),
        json={
            "email": "valid@example.com",
            "password": DEFAULT_PASSWORD,
            "is_admin": True,
        },
    )
    assert_error(extra, 422, "validation_error")
    assert "is_admin" in extra.text
    assert DEFAULT_PASSWORD not in extra.text


async def test_auth_rate_limit(client: AsyncClient, app: object) -> None:
    settings = app.state.settings  # type: ignore[attr-defined]
    settings.rate_limit_enabled = True
    settings.auth_rate_limit_requests = 2
    app.state.rate_limiter.reset()  # type: ignore[attr-defined]

    payload = {"email": "nobody@example.com", "password": DEFAULT_PASSWORD}
    first = await client.post(api("/auth/login"), json=payload)
    second = await client.post(api("/auth/login"), json=payload)
    third = await client.post(api("/auth/login"), json=payload)
    assert first.status_code == 401
    assert second.status_code == 401
    limited = assert_error(third, 429, "rate_limited")
    assert limited["error"]["message"]
    assert third.headers.get("retry-after") == "60"

    # The limiter is checked before credential verification, so even a valid login is blocked.
    blocked_valid = await client.post(
        api("/auth/login"),
        json={"email": "nobody@example.com", "password": DEFAULT_PASSWORD},
    )
    assert_error(blocked_valid, 429, "rate_limited")
