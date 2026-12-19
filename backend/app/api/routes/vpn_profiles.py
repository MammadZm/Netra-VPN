from typing import Annotated
from uuid import UUID

from fastapi import APIRouter, Depends, Request, Response
from sqlalchemy import select
from sqlalchemy.ext.asyncio import AsyncSession

from app.api.deps import get_current_user
from app.core.errors import AppError
from app.db.session import get_db
from app.models.user import User
from app.models.vpn_profile import VpnProfile
from app.schemas.common import ListResponse
from app.schemas.vpn_profile import VpnProfileCreate, VpnProfileResponse
from app.services.vpn_profiles import create_vpn_profile, profile_to_response

router = APIRouter(prefix="/vpn-profiles", tags=["vpn-profiles"])


async def _get_owned_profile(db: AsyncSession, user_id: UUID, profile_id: UUID) -> VpnProfile:
    result = await db.execute(
        select(VpnProfile).where(VpnProfile.id == profile_id, VpnProfile.user_id == user_id)
    )
    profile = result.scalar_one_or_none()
    if profile is None:
        raise AppError(404, "vpn_profile_not_found", "VPN profile not found")
    return profile


@router.get("", response_model=ListResponse[VpnProfileResponse])
async def list_vpn_profiles(
    user: Annotated[User, Depends(get_current_user)],
    db: Annotated[AsyncSession, Depends(get_db)],
    device_id: UUID | None = None,
) -> ListResponse[VpnProfileResponse]:
    query = select(VpnProfile).where(VpnProfile.user_id == user.id)
    if device_id is not None:
        query = query.where(VpnProfile.device_id == device_id)
    result = await db.execute(query.order_by(VpnProfile.created_at.desc()))
    items = [profile_to_response(profile) for profile in result.scalars().all()]
    return ListResponse(items=items, total=len(items), limit=len(items), offset=0)


@router.post("", response_model=VpnProfileResponse, status_code=201)
async def create_profile(
    payload: VpnProfileCreate,
    request: Request,
    user: Annotated[User, Depends(get_current_user)],
    db: Annotated[AsyncSession, Depends(get_db)],
) -> VpnProfileResponse:
    profile = await create_vpn_profile(
        db,
        user_id=user.id,
        payload=payload,
        cipher=request.app.state.cipher,
    )
    return profile_to_response(profile)


@router.get("/{profile_id}", response_model=VpnProfileResponse)
async def get_vpn_profile(
    profile_id: UUID,
    user: Annotated[User, Depends(get_current_user)],
    db: Annotated[AsyncSession, Depends(get_db)],
) -> VpnProfileResponse:
    profile = await _get_owned_profile(db, user.id, profile_id)
    return profile_to_response(profile)


@router.delete("/{profile_id}", status_code=204)
async def delete_vpn_profile(
    profile_id: UUID,
    user: Annotated[User, Depends(get_current_user)],
    db: Annotated[AsyncSession, Depends(get_db)],
) -> Response:
    profile = await _get_owned_profile(db, user.id, profile_id)
    await db.delete(profile)
    await db.commit()
    return Response(status_code=204)
