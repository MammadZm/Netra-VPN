from typing import Annotated, Literal

from fastapi import APIRouter, Depends, Query, Request
from sqlalchemy import select
from sqlalchemy.ext.asyncio import AsyncSession

from app.api.deps import get_app_settings
from app.db.session import get_db
from app.models.app_version import AppVersion
from app.schemas.config import ConfigResponse

router = APIRouter(prefix="/config", tags=["config"])


@router.get("", response_model=ConfigResponse)
async def get_app_config(
    request: Request,
    db: Annotated[AsyncSession, Depends(get_db)],
    platform: Annotated[Literal["android"], Query()] = "android",
    version_code: Annotated[int | None, Query(ge=0)] = None,
) -> ConfigResponse:
    settings = get_app_settings(request)
    result = await db.execute(
        select(AppVersion)
        .where(AppVersion.platform == platform, AppVersion.is_active.is_(True))
        .order_by(AppVersion.version_code.desc())
        .limit(1)
    )
    latest = result.scalar_one_or_none()
    latest_version = latest.version if latest is not None else settings.app_version
    latest_code = latest.version_code if latest is not None else 0
    min_code = latest.min_supported_version_code if latest is not None else 0
    return ConfigResponse(
        app_name=settings.app_name,
        environment=settings.environment,
        latest_version=latest_version,
        latest_version_code=latest_code,
        min_supported_version_code=min_code,
        download_url=latest.download_url if latest is not None else None,
        release_notes=latest.release_notes if latest is not None else None,
        update_required=version_code is not None and version_code < min_code,
        update_available=version_code is not None and version_code < latest_code,
        maintenance_mode=False,
        feature_flags={},
    )
