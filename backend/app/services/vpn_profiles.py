import uuid

from sqlalchemy import select
from sqlalchemy.ext.asyncio import AsyncSession
from sqlalchemy.orm import selectinload

from app.core.crypto import SecretCipher
from app.core.errors import AppError
from app.models.device import Device
from app.models.protocol import SupportedProtocol
from app.models.server import VpnServer
from app.models.vpn_profile import VpnProfile
from app.schemas.vpn_profile import VpnProfileCreate, VpnProfileResponse


def profile_to_response(profile: VpnProfile) -> VpnProfileResponse:
    return VpnProfileResponse(
        id=profile.id,
        device_id=profile.device_id,
        server_id=profile.server_id,
        protocol=profile.protocol_id,
        label=profile.label,
        username=profile.username,
        has_credentials=bool(profile.encrypted_credentials),
        is_active=profile.is_active,
        created_at=profile.created_at,
        updated_at=profile.updated_at,
    )


async def create_vpn_profile(
    db: AsyncSession,
    *,
    user_id: uuid.UUID,
    payload: VpnProfileCreate,
    cipher: SecretCipher,
) -> VpnProfile:
    device = await db.get(Device, payload.device_id)
    if device is None or device.user_id != user_id:
        raise AppError(404, "device_not_found", "Device not found")

    protocol = await db.get(SupportedProtocol, payload.protocol)
    if protocol is None:
        raise AppError(422, "unknown_protocol", "Selected protocol is not registered")
    if not protocol.client_supported or not protocol.server_supported:
        raise AppError(
            422,
            "protocol_unsupported",
            "Selected protocol cannot be provisioned by the client",
        )

    result = await db.execute(
        select(VpnServer)
        .where(VpnServer.id == payload.server_id)
        .options(selectinload(VpnServer.protocols))
    )
    server = result.scalar_one_or_none()
    if server is None:
        raise AppError(404, "server_not_found", "Server not found")
    if server.status != "online":
        raise AppError(409, "server_unavailable", "Server is not available for new profiles")
    if all(item.id != protocol.id for item in server.protocols):
        raise AppError(422, "protocol_not_available", "Protocol is not available on this server")

    encrypted_credentials = cipher.encrypt_credentials(payload.credentials.as_secrets())
    profile = VpnProfile(
        user_id=user_id,
        device_id=device.id,
        server_id=server.id,
        protocol_id=protocol.id,
        label=payload.label,
        username=payload.username,
        encrypted_credentials=encrypted_credentials,
    )
    db.add(profile)
    await db.commit()
    return profile
