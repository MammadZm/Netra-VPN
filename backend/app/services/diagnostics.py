import uuid

from sqlalchemy.ext.asyncio import AsyncSession

from app.core.errors import AppError
from app.core.logging import redact_mapping, redact_text
from app.core.security import as_utc, utcnow
from app.models.device import Device
from app.models.event import ConnectionEvent
from app.models.protocol import SupportedProtocol
from app.models.server import VpnServer
from app.schemas.diagnostics import DiagnosticsEventCreate, DiagnosticsEventResponse


def event_to_response(event: ConnectionEvent) -> DiagnosticsEventResponse:
    return DiagnosticsEventResponse(
        id=event.id,
        event_type=event.event_type,
        severity=event.severity,
        protocol=event.protocol_id,
        server_id=event.server_id,
        device_id=event.device_id,
        message=event.message,
        error_code=event.error_code,
        details=event.details,
        occurred_at=event.occurred_at,
        created_at=event.created_at,
    )


async def create_diagnostics_event(
    db: AsyncSession,
    *,
    user_id: uuid.UUID,
    payload: DiagnosticsEventCreate,
) -> ConnectionEvent:
    if payload.device_id is not None:
        device = await db.get(Device, payload.device_id)
        if device is None or device.user_id != user_id:
            raise AppError(404, "device_not_found", "Device not found")
    if payload.server_id is not None and await db.get(VpnServer, payload.server_id) is None:
        raise AppError(422, "unknown_server", "Server is not registered")
    if payload.protocol is not None and await db.get(SupportedProtocol, payload.protocol) is None:
        raise AppError(422, "unknown_protocol", "Protocol is not registered")

    occurred_at = as_utc(payload.occurred_at) if payload.occurred_at is not None else utcnow()
    event = ConnectionEvent(
        user_id=user_id,
        device_id=payload.device_id,
        server_id=payload.server_id,
        protocol_id=payload.protocol,
        event_type=payload.event_type,
        severity=payload.severity,
        message=redact_text(payload.message) if payload.message is not None else None,
        error_code=payload.error_code,
        details=redact_mapping(payload.details),
        occurred_at=occurred_at,
    )
    db.add(event)
    await db.commit()
    return event
