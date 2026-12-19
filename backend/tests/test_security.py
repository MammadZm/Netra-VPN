import logging

from app.core.crypto import SecretCipher
from app.core.logging import JsonFormatter, redact_mapping, redact_text
from cryptography.fernet import Fernet
from httpx import AsyncClient


async def test_error_envelopes_request_id_and_security_headers(client: AsyncClient) -> None:
    response = await client.get(
        "/api/v1/does-not-exist",
        headers={"X-Request-ID": "client-req-1234"},
    )
    assert response.status_code == 404
    body = response.json()
    assert body["error"]["code"] == "not_found"
    assert body["error"]["message"] == "Resource not found"
    assert body["error"]["request_id"] == "client-req-1234"
    assert body["error"]["details"] == []
    assert response.headers["x-request-id"] == "client-req-1234"
    assert response.headers["x-content-type-options"] == "nosniff"
    assert response.headers["x-frame-options"] == "DENY"
    assert response.headers["referrer-policy"] == "no-referrer"

    invalid_request_id = await client.get(
        "/api/v1/does-not-exist", headers={"X-Request-ID": "bad id!"}
    )
    generated = invalid_request_id.json()["error"]["request_id"]
    assert generated != "bad id!"
    assert len(generated) == 32

    wrong_method = await client.post("/api/v1/health")
    assert wrong_method.status_code == 405
    assert wrong_method.json()["error"]["code"] == "method_not_allowed"


def test_redaction_masks_nested_and_encoded_secrets() -> None:
    text = "Bearer abc.def.ghi password=hunter2 refresh_token: refresh-secret"
    redacted = redact_text(text)
    assert "abc.def.ghi" not in redacted
    assert "hunter2" not in redacted
    assert "refresh-secret" not in redacted
    assert "Bearer [REDACTED]" in redacted

    mapping = redact_mapping(
        {
            "Password": "p1",
            "nested": {"token": "t1", "safe": "ok"},
            "items": [{"secret": "s1"}, "Authorization: Bearer zzz"],
            "note": "psk=leak",
            "attempt": 3,
        }
    )
    assert mapping["Password"] == "[REDACTED]"
    assert mapping["nested"]["token"] == "[REDACTED]"
    assert mapping["nested"]["safe"] == "ok"
    assert mapping["items"][0]["secret"] == "[REDACTED]"
    assert "zzz" not in mapping["items"][1]
    assert "leak" not in mapping["note"]
    assert mapping["attempt"] == 3


def test_json_formatter_redacts_messages_and_ignores_unapproved_extras() -> None:
    formatter = JsonFormatter()
    record = logging.LogRecord(
        name="netra.test",
        level=logging.INFO,
        pathname=__file__,
        lineno=1,
        msg="Authorization: Bearer verysecret token=topsecret",
        args=None,
        exc_info=None,
    )
    record.event = "test_event"
    record.request_id = "req-123456"
    record.password = "should-not-appear"
    record.access_token = "should-not-appear-either"
    payload = formatter.format(record)
    assert "verysecret" not in payload
    assert "topsecret" not in payload
    assert "should-not-appear" not in payload
    assert '"event": "test_event"' in payload
    assert '"request_id": "req-123456"' in payload


def test_secret_cipher_roundtrip_and_key_validation() -> None:
    cipher = SecretCipher(Fernet.generate_key().decode())
    encrypted = cipher.encrypt_credentials({"password": "plain-secret", "psk": None})
    assert "plain-secret" not in encrypted
    assert cipher.decrypt_credentials(encrypted) == {"password": "plain-secret"}
    try:
        cipher.decrypt_credentials(encrypted[:-2])
    except ValueError:
        pass
    else:
        raise AssertionError("tampered ciphertext must not decrypt")

    try:
        SecretCipher("not-a-fernet-key")
    except ValueError:
        pass
    else:
        raise AssertionError("invalid Fernet key must be rejected")

    unconfigured = SecretCipher("")
    try:
        unconfigured.encrypt_credentials({"password": "x"})
    except RuntimeError:
        pass
    else:
        raise AssertionError("missing key must fail closed")
