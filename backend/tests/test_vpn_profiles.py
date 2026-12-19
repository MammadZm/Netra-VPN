from app.models.vpn_profile import VpnProfile
from httpx import AsyncClient
from sqlalchemy import select

from tests.helpers import (
    add_server,
    api,
    assert_error,
    auth_headers,
    register_device,
    register_user,
)


async def _setup(
    client: AsyncClient, app: object, *, server_status: str = "online"
) -> tuple[dict, dict]:
    await register_user(client, email="owner@example.com")
    headers = await auth_headers(client, email="owner@example.com")
    device = await register_device(client, headers, name="Owner Pixel")
    async with app.state.database.session_factory() as session:  # type: ignore[attr-defined]
        server_id = await add_server(
            session,
            host="vpn.example.test",
            status=server_status,
            protocols=("ikev2_ipsec", "l2tp_ipsec"),
        )
    return headers, {"device": device, "server_id": str(server_id)}


def _payload(
    device_id: str, server_id: str, *, protocol: str = "ikev2_ipsec", secret: str = "vpn-secret-pw"
) -> dict:
    return {
        "device_id": device_id,
        "server_id": server_id,
        "protocol": protocol,
        "label": "Office IKEv2",
        "username": "vpn-user",
        "credentials": {"password": secret},
    }


async def test_vpn_profile_secrets_are_encrypted_and_never_returned(
    client: AsyncClient,
    app: object,
) -> None:
    headers, resources = await _setup(client, app)
    payload = _payload(resources["device"]["id"], resources["server_id"])
    response = await client.post(api("/vpn-profiles"), headers=headers, json=payload)
    assert response.status_code == 201, response.text
    text = response.text
    assert "vpn-secret-pw" not in text
    assert "encrypted_credentials" not in text
    assert '"credentials"' not in text
    assert '"password"' not in text
    body = response.json()
    assert body["protocol"] == "ikev2_ipsec"
    assert body["has_credentials"] is True
    assert body["label"] == "Office IKEv2"

    async with app.state.database.session_factory() as session:  # type: ignore[attr-defined]
        row = (await session.execute(select(VpnProfile))).scalar_one()
    assert row.encrypted_credentials != "vpn-secret-pw"
    assert "vpn-secret-pw" not in row.encrypted_credentials
    assert not row.encrypted_credentials.startswith("{")
    decrypted = app.state.cipher.decrypt_credentials(row.encrypted_credentials)  # type: ignore[attr-defined]
    assert decrypted == {"password": "vpn-secret-pw"}

    listing = await client.get(api("/vpn-profiles"), headers=headers)
    assert listing.status_code == 200
    assert listing.json()["total"] == 1
    assert "vpn-secret-pw" not in listing.text

    by_device = await client.get(
        api("/vpn-profiles"),
        headers=headers,
        params={"device_id": resources["device"]["id"]},
    )
    assert by_device.json()["total"] == 1

    fetched = await client.get(api(f"/vpn-profiles/{body['id']}"), headers=headers)
    assert fetched.status_code == 200

    deleted = await client.delete(api(f"/vpn-profiles/{body['id']}"), headers=headers)
    assert deleted.status_code == 204
    gone = await client.get(api(f"/vpn-profiles/{body['id']}"), headers=headers)
    assert_error(gone, 404, "vpn_profile_not_found")


async def test_vpn_profile_protocol_and_server_rules(
    client: AsyncClient,
    app: object,
) -> None:
    headers, resources = await _setup(client, app)

    l2tp = await client.post(
        api("/vpn-profiles"),
        headers=headers,
        json=_payload(resources["device"]["id"], resources["server_id"], protocol="l2tp_ipsec"),
    )
    body = assert_error(l2tp, 422, "protocol_unsupported")
    assert body["error"]["message"]
    assert "vpn-secret-pw" not in l2tp.text

    unknown_protocol = await client.post(
        api("/vpn-profiles"),
        headers=headers,
        json=_payload(resources["device"]["id"], resources["server_id"], protocol="openvpn"),
    )
    assert_error(unknown_protocol, 422, "unknown_protocol")

    unknown_server = await client.post(
        api("/vpn-profiles"),
        headers=headers,
        json=_payload(resources["device"]["id"], "00000000-0000-0000-0000-000000000000"),
    )
    assert_error(unknown_server, 404, "server_not_found")

    unknown_device = await client.post(
        api("/vpn-profiles"),
        headers=headers,
        json=_payload("00000000-0000-0000-0000-000000000000", resources["server_id"]),
    )
    assert_error(unknown_device, 404, "device_not_found")

    async with app.state.database.session_factory() as session:  # type: ignore[attr-defined]
        offline_server_id = await add_server(
            session,
            name="Offline Node",
            host="offline.example.test",
            status="offline",
            protocols=("ikev2_ipsec",),
        )
    offline = await client.post(
        api("/vpn-profiles"),
        headers=headers,
        json=_payload(resources["device"]["id"], str(offline_server_id)),
    )
    assert_error(offline, 409, "server_unavailable")


async def test_vpn_profile_ownership_and_validation(
    client: AsyncClient,
    app: object,
) -> None:
    headers, resources = await _setup(client, app)
    created = await client.post(
        api("/vpn-profiles"),
        headers=headers,
        json=_payload(resources["device"]["id"], resources["server_id"]),
    )
    assert created.status_code == 201
    profile_id = created.json()["id"]

    await register_user(client, email="other@example.com")
    other_headers = await auth_headers(client, email="other@example.com")
    assert (await client.get(api("/vpn-profiles"), headers=other_headers)).json()["total"] == 0
    assert_error(
        await client.get(api(f"/vpn-profiles/{profile_id}"), headers=other_headers),
        404,
        "vpn_profile_not_found",
    )
    assert_error(
        await client.delete(api(f"/vpn-profiles/{profile_id}"), headers=other_headers),
        404,
        "vpn_profile_not_found",
    )

    empty_credentials = _payload(resources["device"]["id"], resources["server_id"])
    empty_credentials["credentials"] = {}
    invalid = await client.post(api("/vpn-profiles"), headers=headers, json=empty_credentials)
    assert_error(invalid, 422, "validation_error")

    extra_credential = _payload(resources["device"]["id"], resources["server_id"])
    extra_credential["credentials"] = {"password": "x", "totally_unknown": "y"}
    invalid_extra = await client.post(api("/vpn-profiles"), headers=headers, json=extra_credential)
    assert_error(invalid_extra, 422, "validation_error")
