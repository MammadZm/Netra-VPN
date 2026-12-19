from datetime import datetime
from uuid import UUID

from pydantic import Field, field_validator

from app.schemas.common import OrmModel, StrictModel


class UserUpdate(StrictModel):
    display_name: str | None = Field(default=None, max_length=80)

    @field_validator("display_name")
    @classmethod
    def clean_display_name(cls, value: str | None) -> str | None:
        if value is None:
            return None
        return value.strip() or None


class UserResponse(OrmModel):
    id: UUID
    email: str
    display_name: str | None = None
    is_active: bool = True
    created_at: datetime
    updated_at: datetime
