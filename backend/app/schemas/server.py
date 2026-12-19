from uuid import UUID

from app.schemas.common import OrmModel


class ServerResponse(OrmModel):
    id: UUID
    name: str
    country: str
    city: str
    host: str
    port: int
    protocols: list[str]
    status: str
    load: int
    is_premium: bool
