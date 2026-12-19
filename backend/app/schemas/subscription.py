from datetime import datetime
from uuid import UUID

from app.schemas.common import OrmModel


class SubscriptionResponse(OrmModel):
    id: UUID
    plan: str
    status: str
    starts_at: datetime
    expires_at: datetime
    traffic_used_bytes: int
    traffic_limit_bytes: int
    device_limit: int
    created_at: datetime
