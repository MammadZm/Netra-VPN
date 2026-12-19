import json

from cryptography.fernet import Fernet, InvalidToken


class SecretCipher:
    """Encrypts sensitive VPN connection credentials before database storage."""

    def __init__(self, key: str) -> None:
        if not key:
            self._fernet: Fernet | None = None
            return
        try:
            self._fernet = Fernet(key.encode("utf-8"))
        except Exception as exc:  # noqa: BLE001
            raise ValueError("VPN_ENCRYPTION_KEY is not a valid Fernet key") from exc

    def encrypt_credentials(self, credentials: dict[str, str | None]) -> str:
        if self._fernet is None:
            raise RuntimeError("VPN profile encryption is not configured")
        clean = {key: value for key, value in credentials.items() if value}
        payload = json.dumps(clean, separators=(",", ":"), sort_keys=True).encode("utf-8")
        return self._fernet.encrypt(payload).decode("utf-8")

    def decrypt_credentials(self, token: str) -> dict[str, str]:
        if self._fernet is None:
            raise RuntimeError("VPN profile encryption is not configured")
        try:
            data = self._fernet.decrypt(token.encode("utf-8"))
        except InvalidToken as exc:
            raise ValueError("Unable to decrypt stored credentials") from exc
        return json.loads(data.decode("utf-8"))
