from app.schemas.common import OrmModel


class ProtocolResponse(OrmModel):
    id: str
    display_name: str
    description: str
    status: str
    client_supported: bool
    server_supported: bool
    requires_android_api: int | None = None
    is_system_managed: bool
    priority: int
