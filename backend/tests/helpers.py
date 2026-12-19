from typing import Any
from uuid import UUID

from app.models.protocol import SupportedProtocol
from app.models.server import VpnServer
from httpx import AsyncClient, Response
from sqlalchemy.ext.asyncio import AsyncSession

DEFAULT_PASSWORD = "StrongPass123!"
API = "/api/v1"


def api(path: str) -> str:
    return f"{API}{path}"


async def register_user(
    client: AsyncClient,
    *,
    email: str = "user@example.com",
    password: str = DEFAULT_PASSWORD,
    display_name: str | None = "Test User",
) -> dict[str, Any]:
    payload: dict[str, Any] = {"email": email, "password": password}
    if display_name is not None:
        payload["display_name"] = display_name
    response = await client.post(api("/auth/register"), json=payload)
    assert response.status_code == 201, response.text
    body: dict[str, Any] = response.json()
    return body


async def login_user(
    client: AsyncClient,
    *,
    email: str = "user@example.com",
    password: str = DEFAULT_PASSWORD,
    device_id: str | None = None,
) -> dict[str, Any]:
    payload: dict[str, Any] = {"email": email, "password": password}
    if device_id is not None:
        payload["device_id"] = device_id
    response = await client.post(api("/auth/login"), json=payload)
    assert response.status_code == 200, response.text
    body: dict[str, Any] = response.json()
    return body


async def auth_headers(
    client: AsyncClient,
    *,
    email: str = "user@example.com",
    password: str = DEFAULT_PASSWORD,
    device_id: str | None = None,
) -> dict[str, str]:
    tokens = await login_user(client, email=email, password=password, device_id=device_id)
    return {"Authorization": f"Bearer {tokens['access_token']}"}


async def register_device(
    client: AsyncClient,
    headers: dict[str, str],
    *,
    name: str = "Pixel 8",
    platform: str = "android",
) -> dict[str, Any]:
    response = await client.post(
        api("/devices"),
        headers=headers,
        json={"device_name": name, "platform": platform},
    )
    assert response.status_code == 201, response.text
    body: dict[str, Any] = response.json()
    return body


async def add_server(
    session: AsyncSession,
    *,
    name: str = "Test Node",
    country: str = "Germany",
    city: str = "Berlin",
    host: str = "node.example.test",
    port: int = 500,
    status: str = "online",
    load: int = 10,
    is_premium: bool = False,
    protocols: tuple[str, ...] = ("ikev2_ipsec",),
) -> UUID:
    protocol_rows: list[SupportedProtocol] = []
    for protocol_id in protocols:
        row = await session.get(SupportedProtocol, protocol_id)
        if row is not None:
            protocol_rows.append(row)
    server = VpnServer(
        name=name,
        country=country,
        city=city,
        host=host,
        port=port,
        status=status,
        load=load,
        is_premium=is_premium,
        protocols=protocol_rows,
    )
    session.add(server)
    await session.commit()
    return server.id


def assert_error(response: Response, status_code: int, code: str) -> dict[str, Any]:
    assert response.status_code == status_code, response.text
    body = response.json()
    assert body["error"]["code"] == code
    assert body["error"]["message"]
    assert body["error"]["request_id"]
    assert "detail" not in body
    return body
