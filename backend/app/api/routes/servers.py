from typing import Annotated, Literal

from fastapi import APIRouter, Depends, Query
from sqlalchemy import func, select
from sqlalchemy.ext.asyncio import AsyncSession
from sqlalchemy.orm import selectinload

from app.db.session import get_db
from app.models.protocol import SupportedProtocol
from app.models.server import VpnServer
from app.schemas.common import ListResponse
from app.schemas.server import ServerResponse

router = APIRouter(prefix="/servers", tags=["servers"])


def _server_to_response(server: VpnServer) -> ServerResponse:
    return ServerResponse(
        id=server.id,
        name=server.name,
        country=server.country,
        city=server.city,
        host=server.host,
        port=server.port,
        protocols=[item.id for item in server.protocols],
        status=server.status,
        load=server.load,
        is_premium=server.is_premium,
    )


@router.get("", response_model=ListResponse[ServerResponse])
async def list_servers(
    db: Annotated[AsyncSession, Depends(get_db)],
    country: Annotated[str | None, Query(max_length=80)] = None,
    protocol: Annotated[str | None, Query(max_length=32)] = None,
    status: Annotated[Literal["online", "offline", "maintenance"] | None, Query()] = None,
    premium: Annotated[bool | None, Query()] = None,
    limit: Annotated[int, Query(ge=1, le=100)] = 50,
    offset: Annotated[int, Query(ge=0)] = 0,
) -> ListResponse[ServerResponse]:
    filters = []
    if country is not None and country.strip():
        filters.append(VpnServer.country == country.strip())
    if protocol is not None and protocol.strip():
        filters.append(VpnServer.protocols.any(SupportedProtocol.id == protocol.strip()))
    if status is not None:
        filters.append(VpnServer.status == status)
    if premium is not None:
        filters.append(VpnServer.is_premium.is_(premium))

    total = await db.scalar(select(func.count()).select_from(VpnServer).where(*filters)) or 0
    result = await db.execute(
        select(VpnServer)
        .where(*filters)
        .options(selectinload(VpnServer.protocols))
        .order_by(VpnServer.country, VpnServer.name)
        .limit(limit)
        .offset(offset)
    )
    servers = list(result.scalars().all())
    return ListResponse(
        items=[_server_to_response(server) for server in servers],
        total=total,
        limit=limit,
        offset=offset,
    )
