from typing import Generic, TypeVar

from pydantic import BaseModel, ConfigDict

T = TypeVar("T")


class StrictModel(BaseModel):
    model_config = ConfigDict(extra="forbid")


class OrmModel(BaseModel):
    model_config = ConfigDict(from_attributes=True)


class ListResponse(BaseModel, Generic[T]):
    items: list[T]
    total: int
    limit: int
    offset: int


class ErrorInfo(BaseModel):
    code: str
    message: str
    details: list[dict[str, str]] = []
    request_id: str


class ErrorEnvelope(BaseModel):
    error: ErrorInfo
