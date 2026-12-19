from typing import Annotated

from fastapi import APIRouter, Depends, Query, Request
from sqlalchemy import func, select
from sqlalchemy.ext.asyncio import AsyncSession

from app.api.deps import enforce_rate_limit, get_app_settings, get_current_user
from app.db.session import get_db
from app.models.event import ConnectionEvent
from app.models.user import User
from app.schemas.common import ListResponse
from app.schemas.diagnostics import DiagnosticsEventCreate, DiagnosticsEventResponse
from app.services.diagnostics import create_diagnostics_event, event_to_response

router = APIRouter(prefix="/diagnostics", tags=["diagnostics"])


@router.post("/events", response_model=DiagnosticsEventResponse, status_code=201)
async def ingest_event(
    payload: DiagnosticsEventCreate,
    request: Request,
    user: Annotated[User, Depends(get_current_user)],
    db: Annotated[AsyncSession, Depends(get_db)],
) -> DiagnosticsEventResponse:
    settings = get_app_settings(request)
    enforce_rate_limit(
        request,
        f"diagnostics:{user.id}",
        limit=settings.auth_rate_limit_requests,
        window_seconds=settings.auth_rate_limit_window_seconds,
    )
    event = await create_diagnostics_event(db, user_id=user.id, payload=payload)
    return event_to_response(event)


@router.get("/events", response_model=ListResponse[DiagnosticsEventResponse])
async def list_events(
    user: Annotated[User, Depends(get_current_user)],
    db: Annotated[AsyncSession, Depends(get_db)],
    limit: Annotated[int, Query(ge=1, le=100)] = 50,
    offset: Annotated[int, Query(ge=0)] = 0,
) -> ListResponse[DiagnosticsEventResponse]:
    total = (
        await db.scalar(
            select(func.count())
            .select_from(ConnectionEvent)
            .where(ConnectionEvent.user_id == user.id)
        )
        or 0
    )
    result = await db.execute(
        select(ConnectionEvent)
        .where(ConnectionEvent.user_id == user.id)
        .order_by(ConnectionEvent.created_at.desc(), ConnectionEvent.id)
        .limit(limit)
        .offset(offset)
    )
    items = [event_to_response(event) for event in result.scalars().all()]
    return ListResponse(items=items, total=total, limit=limit, offset=offset)
