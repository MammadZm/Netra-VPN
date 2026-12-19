from typing import Annotated

from fastapi import APIRouter, Depends
from sqlalchemy import select
from sqlalchemy.ext.asyncio import AsyncSession

from app.db.session import get_db
from app.models.protocol import SupportedProtocol
from app.schemas.common import ListResponse
from app.schemas.protocol import ProtocolResponse

router = APIRouter(prefix="/protocols", tags=["protocols"])


@router.get("", response_model=ListResponse[ProtocolResponse])
async def list_protocols(
    db: Annotated[AsyncSession, Depends(get_db)],
) -> ListResponse[ProtocolResponse]:
    result = await db.execute(
        select(SupportedProtocol).order_by(SupportedProtocol.priority, SupportedProtocol.id)
    )
    items = [ProtocolResponse.model_validate(item) for item in result.scalars().all()]
    return ListResponse(items=items, total=len(items), limit=len(items), offset=0)
