from typing import Annotated

from fastapi import APIRouter, Depends, Request
from fastapi.responses import JSONResponse
from sqlalchemy import text
from sqlalchemy.exc import SQLAlchemyError
from sqlalchemy.ext.asyncio import AsyncSession

from app.api.deps import get_app_settings
from app.db.session import get_db
from app.schemas.health import HealthResponse

router = APIRouter(tags=["health"])


@router.get("/health", response_model=HealthResponse)
async def liveness(request: Request) -> HealthResponse:
    settings = get_app_settings(request)
    return HealthResponse(status="ok", database="unchecked", version=settings.app_version)


@router.get(
    "/health/ready",
    response_model=HealthResponse,
    responses={503: {"model": HealthResponse}},
)
async def readiness(
    request: Request,
    db: Annotated[AsyncSession, Depends(get_db)],
) -> HealthResponse | JSONResponse:
    settings = get_app_settings(request)
    try:
        await db.execute(text("SELECT 1"))
    except (SQLAlchemyError, OSError):
        return JSONResponse(
            status_code=503,
            content=HealthResponse(
                status="unavailable",
                database="unavailable",
                version=settings.app_version,
            ).model_dump(),
        )
    return HealthResponse(status="ok", database="ok", version=settings.app_version)
