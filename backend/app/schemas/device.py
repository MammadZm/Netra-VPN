from datetime import datetime
from typing import Literal
from uuid import UUID

from pydantic import Field, field_validator

from app.schemas.common import OrmModel, StrictModel


class DeviceCreate(StrictModel):
    device_name: str = Field(min_length=1, max_length=80)
    platform: Literal["android", "ios", "web"] = "android"

    @field_validator("device_name")
    @classmethod
    def clean_device_name(cls, value: str) -> str:
        cleaned = value.strip()
        if not cleaned:
            raise ValueError("Device name cannot be blank")
        return cleaned

    @field_validator("platform", mode="before")
    @classmethod
    def normalize_platform(cls, value: object) -> object:
        return value.strip().lower() if isinstance(value, str) else value


class DeviceResponse(OrmModel):
    id: UUID
    device_name: str
    platform: str
    last_seen_at: datetime | None = None
    created_at: datetime
