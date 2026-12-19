import json
from datetime import datetime
from typing import Any, Literal
from uuid import UUID

from pydantic import Field, field_validator

from app.schemas.common import OrmModel, StrictModel

ScalarDetail = str | int | float | bool | None


class DiagnosticsEventCreate(StrictModel):
    event_type: Literal["connection_state", "error", "diagnostic", "app"]
    severity: Literal["info", "warning", "error"] = "info"
    protocol: str | None = Field(default=None, min_length=1, max_length=32)
    server_id: UUID | None = None
    device_id: UUID | None = None
    message: str | None = Field(default=None, max_length=1000)
    error_code: str | None = Field(default=None, max_length=64)
    details: dict[str, ScalarDetail] = Field(default_factory=dict)
    occurred_at: datetime | None = None

    @field_validator("details")
    @classmethod
    def validate_details(cls, value: dict[str, ScalarDetail]) -> dict[str, ScalarDetail]:
        if len(value) > 20:
            raise ValueError("details may contain at most 20 entries")
        for key, item in value.items():
            if len(key) > 64:
                raise ValueError("detail keys must be at most 64 characters")
            if isinstance(item, str) and len(item) > 500:
                raise ValueError("detail string values must be at most 500 characters")
        if len(json.dumps(value, default=str)) > 4000:
            raise ValueError("details payload is too large")
        return value


class DiagnosticsEventResponse(OrmModel):
    id: UUID
    event_type: str
    severity: str
    protocol: str | None = None
    server_id: UUID | None = None
    device_id: UUID | None = None
    message: str | None = None
    error_code: str | None = None
    details: dict[str, Any] = Field(default_factory=dict)
    occurred_at: datetime
    created_at: datetime
