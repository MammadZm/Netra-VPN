from httpx import AsyncClient

from tests.helpers import add_server, api


async def test_health_endpoints(client: AsyncClient) -> None:
    live = await client.get(api("/health"))
    assert live.status_code == 200
    assert live.json() == {"status": "ok", "database": "unchecked", "version": "0.1.0"}

    ready = await client.get(api("/health/ready"))
    assert ready.status_code == 200
    assert ready.json() == {"status": "ok", "database": "ok", "version": "0.1.0"}


async def test_protocol_registry_is_public_and_honest(client: AsyncClient) -> None:
    response = await client.get(api("/protocols"))
    assert response.status_code == 200
    items = response.json()["items"]
    by_id = {item["id"]: item for item in items}

    assert [item["id"] for item in items[:2]] == ["l2tp_ipsec", "ikev2_ipsec"]
    assert by_id["l2tp_ipsec"]["status"] == "unsupported_by_platform"
    assert by_id["l2tp_ipsec"]["client_supported"] is False
    assert by_id["ikev2_ipsec"]["status"] == "system_managed"
    assert by_id["ikev2_ipsec"]["client_supported"] is True
    assert by_id["ikev2_ipsec"]["is_system_managed"] is True
    assert by_id["ikev2_ipsec"]["requires_android_api"] == 30
    assert by_id["wireguard"]["client_supported"] is False


async def test_server_catalog_filters_pagination_and_public_access(
    client: AsyncClient,
    app: object,
) -> None:
    empty = await client.get(api("/servers"))
    assert empty.status_code == 200
    assert empty.json()["items"] == []
    assert empty.json()["total"] == 0

    async with app.state.database.session_factory() as session:  # type: ignore[attr-defined]
        await add_server(
            session,
            name="Berlin One",
            country="Germany",
            city="Berlin",
            host="berlin.example.test",
            status="online",
            load=15,
            protocols=("ikev2_ipsec",),
        )
        await add_server(
            session,
            name="Paris One",
            country="France",
            city="Paris",
            host="paris.example.test",
            status="offline",
            load=0,
            is_premium=True,
            protocols=("ikev2_ipsec", "l2tp_ipsec"),
        )

    all_servers = await client.get(api("/servers"))
    assert all_servers.status_code == 200
    assert all_servers.json()["total"] == 2
    first = all_servers.json()["items"][0]
    assert first["name"] == "Paris One"
    assert first["protocols"] == ["ikev2_ipsec", "l2tp_ipsec"]

    filtered = await client.get(
        api("/servers"),
        params={"country": "Germany", "protocol": "ikev2_ipsec", "status": "online"},
    )
    assert filtered.status_code == 200
    assert filtered.json()["total"] == 1
    assert filtered.json()["items"][0]["host"] == "berlin.example.test"

    premium = await client.get(api("/servers"), params={"premium": "true"})
    assert premium.json()["total"] == 1
    assert premium.json()["items"][0]["name"] == "Paris One"

    paged = await client.get(api("/servers"), params={"limit": 1, "offset": 1})
    assert paged.status_code == 200
    assert paged.json()["total"] == 2
    assert paged.json()["limit"] == 1
    assert paged.json()["offset"] == 1
    assert len(paged.json()["items"]) == 1

    invalid = await client.get(api("/servers"), params={"limit": 500})
    assert invalid.status_code == 422
    invalid_status = await client.get(api("/servers"), params={"status": "maybe"})
    assert invalid_status.status_code == 422


async def test_app_config_version_checks(client: AsyncClient) -> None:
    response = await client.get(api("/config"))
    assert response.status_code == 200
    body = response.json()
    assert body["app_name"] == "NETRA VPN API"
    assert body["latest_version"] == "0.1.0"
    assert body["latest_version_code"] == 1
    assert body["min_supported_version_code"] == 1
    assert body["update_required"] is False
    assert body["update_available"] is False

    old = await client.get(api("/config"), params={"version_code": 0})
    assert old.status_code == 200
    assert old.json()["update_required"] is True
    assert old.json()["update_available"] is True

    current = await client.get(api("/config"), params={"version_code": 1})
    assert current.json()["update_required"] is False
    assert current.json()["update_available"] is False
