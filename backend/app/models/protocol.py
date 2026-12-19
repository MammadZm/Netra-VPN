from __future__ import annotations

from typing import TYPE_CHECKING

from sqlalchemy import Boolean, Column, ForeignKey, Integer, String, Table
from sqlalchemy.orm import Mapped, mapped_column, relationship

from app.db.base import Base, TimestampMixin

if TYPE_CHECKING:
    from app.models.server import VpnServer

server_protocols = Table(
    "server_protocols",
    Base.metadata,
    Column(
        "server_id",
        ForeignKey("vpn_servers.id", ondelete="CASCADE"),
        primary_key=True,
    ),
    Column(
        "protocol_id",
        String(32),
        ForeignKey("supported_protocols.id", ondelete="CASCADE"),
        primary_key=True,
    ),
)


class SupportedProtocol(TimestampMixin, Base):
    __tablename__ = "supported_protocols"

    id: Mapped[str] = mapped_column(String(32), primary_key=True)
    display_name: Mapped[str] = mapped_column(String(80), nullable=False)
    description: Mapped[str] = mapped_column(String(500), default="", nullable=False)
    status: Mapped[str] = mapped_column(String(32), nullable=False)
    client_supported: Mapped[bool] = mapped_column(Boolean, default=False, nullable=False)
    server_supported: Mapped[bool] = mapped_column(Boolean, default=True, nullable=False)
    requires_android_api: Mapped[int | None] = mapped_column(Integer, nullable=True)
    is_system_managed: Mapped[bool] = mapped_column(Boolean, default=False, nullable=False)
    priority: Mapped[int] = mapped_column(Integer, default=100, nullable=False)

    servers: Mapped[list[VpnServer]] = relationship(
        secondary=server_protocols,
        back_populates="protocols",
    )
