from __future__ import annotations

import uuid
from typing import TYPE_CHECKING

from sqlalchemy import Boolean, ForeignKey, String, Text, Uuid, true
from sqlalchemy.orm import Mapped, mapped_column, relationship

from app.db.base import Base, TimestampMixin

if TYPE_CHECKING:
    from app.models.device import Device
    from app.models.protocol import SupportedProtocol
    from app.models.server import VpnServer
    from app.models.user import User


class VpnProfile(TimestampMixin, Base):
    __tablename__ = "vpn_profiles"

    id: Mapped[uuid.UUID] = mapped_column(
        Uuid(as_uuid=True),
        primary_key=True,
        default=uuid.uuid4,
    )
    user_id: Mapped[uuid.UUID] = mapped_column(
        Uuid(as_uuid=True),
        ForeignKey("users.id", ondelete="CASCADE"),
        index=True,
        nullable=False,
    )
    device_id: Mapped[uuid.UUID] = mapped_column(
        Uuid(as_uuid=True),
        ForeignKey("devices.id", ondelete="CASCADE"),
        index=True,
        nullable=False,
    )
    server_id: Mapped[uuid.UUID] = mapped_column(
        Uuid(as_uuid=True),
        ForeignKey("vpn_servers.id", ondelete="RESTRICT"),
        index=True,
        nullable=False,
    )
    protocol_id: Mapped[str] = mapped_column(
        String(32),
        ForeignKey("supported_protocols.id", ondelete="RESTRICT"),
        index=True,
        nullable=False,
    )
    label: Mapped[str] = mapped_column(String(100), nullable=False)
    username: Mapped[str | None] = mapped_column(String(255), nullable=True)
    encrypted_credentials: Mapped[str] = mapped_column(Text, nullable=False)
    is_active: Mapped[bool] = mapped_column(
        Boolean, default=True, server_default=true(), nullable=False
    )

    user: Mapped[User] = relationship(back_populates="vpn_profiles")
    device: Mapped[Device] = relationship(back_populates="vpn_profiles")
    server: Mapped[VpnServer] = relationship(back_populates="vpn_profiles")
    protocol: Mapped[SupportedProtocol] = relationship()
