from typing import Annotated
from uuid import UUID

from fastapi import APIRouter, Depends, Response
from sqlalchemy import delete, select, update
from sqlalchemy.ext.asyncio import AsyncSession

from app.api.deps import get_current_user
from app.core.errors import AppError
from app.core.security import utcnow
from app.db.session import get_db
from app.models.device import Device
from app.models.token import RefreshToken
from app.models.user import User
from app.schemas.common import ListResponse
from app.schemas.device import DeviceCreate, DeviceResponse

router = APIRouter(prefix="/devices", tags=["devices"])


@router.get("", response_model=ListResponse[DeviceResponse])
async def list_devices(
    user: Annotated[User, Depends(get_current_user)],
    db: Annotated[AsyncSession, Depends(get_db)],
) -> ListResponse[DeviceResponse]:
    result = await db.execute(
        select(Device).where(Device.user_id == user.id).order_by(Device.created_at.desc())
    )
    devices = list(result.scalars().all())
    items = [DeviceResponse.model_validate(item) for item in devices]
    return ListResponse(items=items, total=len(items), limit=len(items), offset=0)


@router.post("", response_model=DeviceResponse, status_code=201)
async def register_device(
    payload: DeviceCreate,
    user: Annotated[User, Depends(get_current_user)],
    db: Annotated[AsyncSession, Depends(get_db)],
) -> Device:
    result = await db.execute(
        select(Device).where(
            Device.user_id == user.id,
            Device.device_name == payload.device_name,
            Device.platform == payload.platform,
        )
    )
    device = result.scalar_one_or_none()
    now = utcnow()
    if device is None:
        device = Device(
            user_id=user.id,
            device_name=payload.device_name,
            platform=payload.platform,
            last_seen_at=now,
        )
        db.add(device)
    else:
        device.last_seen_at = now
    await db.commit()
    return device


@router.delete("/{device_id}", status_code=204)
async def revoke_device(
    device_id: UUID,
    user: Annotated[User, Depends(get_current_user)],
    db: Annotated[AsyncSession, Depends(get_db)],
) -> Response:
    result = await db.execute(
        select(Device).where(Device.id == device_id, Device.user_id == user.id)
    )
    device = result.scalar_one_or_none()
    if device is None:
        raise AppError(404, "device_not_found", "Device not found")
    now = utcnow()
    await db.execute(
        update(RefreshToken)
        .where(
            RefreshToken.user_id == user.id,
            RefreshToken.device_id == device.id,
            RefreshToken.revoked_at.is_(None),
        )
        .values(revoked_at=now)
        .execution_options(synchronize_session=False)
    )
    await db.execute(
        delete(Device)
        .where(Device.id == device.id, Device.user_id == user.id)
        .execution_options(synchronize_session=False)
    )
    await db.commit()
    return Response(status_code=204)
