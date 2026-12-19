from httpx import AsyncClient

from tests.helpers import api, assert_error, auth_headers, register_device, register_user


async def test_diagnostics_ingestion_redaction_and_isolation(client: AsyncClient) -> None:
    await register_user(client, email="alice@example.com")
    alice_headers = await auth_headers(client, email="alice@example.com")
    device = await register_device(client, alice_headers, name="Alice Pixel")

    unauthenticated = await client.post(
        api("/diagnostics/events"),
        json={"event_type": "diagnostic", "message": "hello"},
    )
    assert_error(unauthenticated, 401, "authentication_required")

    secret_message = "connect failed password=hunter2 token=abc123 Authorization: Bearer topsecret"
    response = await client.post(
        api("/diagnostics/events"),
        headers=alice_headers,
        json={
            "event_type": "error",
            "severity": "error",
            "device_id": device["id"],
            "message": secret_message,
            "error_code": "AUTH_FAILED",
            "details": {
                "password": "nested-secret",
                "note": "refresh_token=refresh-secret",
                "attempt": 2,
                "secure": True,
            },
        },
    )
    assert response.status_code == 201, response.text
    text = response.text
    for leaked in ("hunter2", "abc123", "topsecret", "nested-secret", "refresh-secret"):
        assert leaked not in text
    body = response.json()
    assert body["details"]["password"] == "[REDACTED]"
    assert "[REDACTED]" in body["details"]["note"]
    assert body["details"]["attempt"] == 2
    assert body["details"]["secure"] is True
    assert body["event_type"] == "error"
    assert body["severity"] == "error"

    alice_events = await client.get(api("/diagnostics/events"), headers=alice_headers)
    assert alice_events.status_code == 200
    assert alice_events.json()["total"] == 1
    assert alice_events.json()["items"][0]["message"] == body["message"]

    await register_user(client, email="bob@example.com")
    bob_headers = await auth_headers(client, email="bob@example.com")
    bob_events = await client.get(api("/diagnostics/events"), headers=bob_headers)
    assert bob_events.status_code == 200
    assert bob_events.json()["total"] == 0

    cross_device = await client.post(
        api("/diagnostics/events"),
        headers=bob_headers,
        json={"event_type": "diagnostic", "device_id": device["id"], "message": "hi"},
    )
    assert_error(cross_device, 404, "device_not_found")


async def test_diagnostics_validation(client: AsyncClient) -> None:
    await register_user(client, email="alice@example.com")
    headers = await auth_headers(client, email="alice@example.com")

    unknown_protocol = await client.post(
        api("/diagnostics/events"),
        headers=headers,
        json={"event_type": "diagnostic", "protocol": "openvpn"},
    )
    assert_error(unknown_protocol, 422, "unknown_protocol")

    unknown_server = await client.post(
        api("/diagnostics/events"),
        headers=headers,
        json={
            "event_type": "diagnostic",
            "server_id": "00000000-0000-0000-0000-000000000000",
        },
    )
    assert_error(unknown_server, 422, "unknown_server")

    invalid_event = await client.post(
        api("/diagnostics/events"),
        headers=headers,
        json={"event_type": "totally_invalid"},
    )
    assert_error(invalid_event, 422, "validation_error")

    too_many_details = {f"key_{index}": index for index in range(21)}
    too_many = await client.post(
        api("/diagnostics/events"),
        headers=headers,
        json={"event_type": "diagnostic", "details": too_many_details},
    )
    assert_error(too_many, 422, "validation_error")


async def test_diagnostics_rate_limit_is_per_user(client: AsyncClient, app: object) -> None:
    await register_user(client, email="alice@example.com")
    alice_headers = await auth_headers(client, email="alice@example.com")
    await register_user(client, email="bob@example.com")
    bob_headers = await auth_headers(client, email="bob@example.com")

    settings = app.state.settings  # type: ignore[attr-defined]
    settings.rate_limit_enabled = True
    settings.auth_rate_limit_requests = 2
    app.state.rate_limiter.reset()  # type: ignore[attr-defined]

    for _ in range(2):
        ok = await client.post(
            api("/diagnostics/events"),
            headers=alice_headers,
            json={"event_type": "diagnostic", "message": "ping"},
        )
        assert ok.status_code == 201
    limited = await client.post(
        api("/diagnostics/events"),
        headers=alice_headers,
        json={"event_type": "diagnostic", "message": "ping"},
    )
    assert_error(limited, 429, "rate_limited")
    bob_ok = await client.post(
        api("/diagnostics/events"),
        headers=bob_headers,
        json={"event_type": "diagnostic", "message": "ping"},
    )
    assert bob_ok.status_code == 201
