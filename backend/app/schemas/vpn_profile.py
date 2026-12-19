from datetime import datetime
from uuid import UUID

from pydantic import Field, SecretStr, field_validator, model_validator

from app.schemas.common import OrmModel, StrictModel


class VpnProfileCredentials(StrictModel):
    password: SecretStr | None = None
    psk: SecretStr | None = None
    private_key: SecretStr | None = None

    @field_validator("password", "psk", "private_key")
    @classmethod
    def validate_secret(cls, value: SecretStr | None) -> SecretStr | None:
        if value is None:
            return None
        secret = value.get_secret_value()
        if not secret.strip():
            raise ValueError("Credential values cannot be blank")
        if len(secret) > 8192:
            raise ValueError("Credential value is too long")
        return value

    @model_validator(mode="after")
    def require_a_secret(self) -> "VpnProfileCredentials":
        if not any(
            value is not None and value.get_secret_value().strip()
            for value in (self.password, self.psk, self.private_key)
        ):
            raise ValueError("At least one credential value is required")
        return self

    def as_secrets(self) -> dict[str, str]:
        secrets: dict[str, str] = {}
        for key in ("password", "psk", "private_key"):
            value = getattr(self, key)
            if value is not None:
                secret = value.get_secret_value()
                if secret.strip():
                    secrets[key] = secret
        return secrets


class VpnProfileCreate(StrictModel):
    device_id: UUID
    server_id: UUID
    protocol: str = Field(min_length=1, max_length=32, pattern=r"^[a-z0-9_]+$")
    label: str = Field(min_length=1, max_length=100)
    username: str | None = Field(default=None, max_length=255)
    credentials: VpnProfileCredentials

    @field_validator("label", "username")
    @classmethod
    def clean_text(cls, value: str | None) -> str | None:
        if value is None:
            return None
        return value.strip() or None


class VpnProfileResponse(OrmModel):
    id: UUID
    device_id: UUID
    server_id: UUID
    protocol: str
    label: str
    username: str | None = None
    has_credentials: bool = True
    is_active: bool = True
    created_at: datetime
    updated_at: datetime
