from app.schemas.common import OrmModel


class HealthResponse(OrmModel):
    status: str
    database: str
    version: str
