from __future__ import annotations

import uuid
from typing import TYPE_CHECKING

from sqlalchemy import Boolean, CheckConstraint, Integer, String, Uuid, false
from sqlalchemy.orm import Mapped, mapped_column, relationship

from app.db.base import Base, TimestampMixin
from app.models.protocol import server_protocols

if TYPE_CHECKING:
    from app.models.event import ConnectionEvent
    from app.models.protocol import SupportedProtocol
    from app.models.vpn_profile import VpnProfile


class VpnServer(TimestampMixin, Base):
    __tablename__ = "vpn_servers"
    __table_args__ = (
        CheckConstraint("port >= 1 AND port <= 65535", name="ck_vpn_servers_port_range"),
        CheckConstraint("load >= 0 AND load <= 100", name="ck_vpn_servers_load_range"),
    )

    id: Mapped[uuid.UUID] = mapped_column(
        Uuid(as_uuid=True),
        primary_key=True,
        default=uuid.uuid4,
    )
    name: Mapped[str] = mapped_column(String(100), nullable=False)
    country: Mapped[str] = mapped_column(String(80), nullable=False)
    city: Mapped[str] = mapped_column(String(80), nullable=False)
    host: Mapped[str] = mapped_column(String(255), unique=True, nullable=False)
    port: Mapped[int] = mapped_column(Integer, nullable=False)
    status: Mapped[str] = mapped_column(
        String(16), default="offline", server_default="offline", nullable=False
    )
    load: Mapped[int] = mapped_column(Integer, default=0, server_default="0", nullable=False)
    is_premium: Mapped[bool] = mapped_column(
        Boolean,
        default=False,
        server_default=false(),
        nullable=False,
    )

    protocols: Mapped[list[SupportedProtocol]] = relationship(
        secondary=server_protocols,
        back_populates="servers",
        lazy="selectin",
    )
    vpn_profiles: Mapped[list[VpnProfile]] = relationship(back_populates="server")
    connection_events: Mapped[list[ConnectionEvent]] = relationship(back_populates="server")
