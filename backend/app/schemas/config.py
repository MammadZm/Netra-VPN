from app.schemas.common import OrmModel


class ConfigResponse(OrmModel):
    app_name: str
    environment: str
    latest_version: str
    latest_version_code: int
    min_supported_version_code: int
    download_url: str | None = None
    release_notes: str | None = None
    update_required: bool
    update_available: bool
    maintenance_mode: bool = False
    feature_flags: dict[str, bool] = {}
