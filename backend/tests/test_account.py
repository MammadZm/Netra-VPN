from httpx import AsyncClient

from tests.helpers import (
    api,
    assert_error,
    auth_headers,
    register_device,
    register_user,
)


async def test_devices_subscriptions_and_cross_user_isolation(client: AsyncClient) -> None:
    await register_user(client, email="alice@example.com", display_name="Alice")
    alice_headers = await auth_headers(client, email="alice@example.com")
    await register_user(client, email="bob@example.com", display_name="Bob")
    bob_headers = await auth_headers(client, email="bob@example.com")

    alice_subs = await client.get(api("/subscriptions"), headers=alice_headers)
    bob_subs = await client.get(api("/subscriptions"), headers=bob_headers)
    assert alice_subs.status_code == 200
    assert bob_subs.status_code == 200
    alice_items = alice_subs.json()["items"]
    bob_items = bob_subs.json()["items"]
    assert len(alice_items) == 1
    assert alice_items[0]["plan"] == "free"
    assert alice_items[0]["status"] == "active"
    assert alice_items[0]["id"] != bob_items[0]["id"]

    device = await register_device(client, alice_headers, name="Pixel 8")
    assert device["device_name"] == "Pixel 8"
    assert device["platform"] == "android"
    assert device["last_seen_at"]

    duplicate = await register_device(client, alice_headers, name="Pixel 8")
    assert duplicate["id"] == device["id"]

    alice_devices = await client.get(api("/devices"), headers=alice_headers)
    assert alice_devices.status_code == 200
    assert alice_devices.json()["total"] == 1

    bob_devices = await client.get(api("/devices"), headers=bob_headers)
    assert bob_devices.status_code == 200
    assert bob_devices.json()["total"] == 0

    cross_delete = await client.delete(
        api(f"/devices/{device['id']}"),
        headers=bob_headers,
    )
    assert_error(cross_delete, 404, "device_not_found")

    device_login = await auth_headers(
        client,
        email="alice@example.com",
        device_id=device["id"],
    )
    assert device_login["Authorization"].startswith("Bearer ")

    revoke = await client.delete(api(f"/devices/{device['id']}"), headers=alice_headers)
    assert revoke.status_code == 204
    missing = await client.get(api("/devices"), headers=alice_headers)
    assert missing.json()["total"] == 0

    unauthorized = await client.get(api("/devices"))
    assert_error(unauthorized, 401, "authentication_required")


async def test_device_login_with_unknown_device_is_rejected(client: AsyncClient) -> None:
    await register_user(client, email="alice@example.com")
    response = await client.post(
        api("/auth/login"),
        json={
            "email": "alice@example.com",
            "password": "StrongPass123!",
            "device_id": "00000000-0000-0000-0000-000000000000",
        },
    )
    assert_error(response, 404, "device_not_found")


async def test_device_validation(client: AsyncClient) -> None:
    await register_user(client, email="alice@example.com")
    headers = await auth_headers(client, email="alice@example.com")
    blank = await client.post(
        api("/devices"),
        headers=headers,
        json={"device_name": "   ", "platform": "android"},
    )
    assert_error(blank, 422, "validation_error")
    bad_platform = await client.post(
        api("/devices"),
        headers=headers,
        json={"device_name": "Phone", "platform": "toaster"},
    )
    assert_error(bad_platform, 422, "validation_error")
