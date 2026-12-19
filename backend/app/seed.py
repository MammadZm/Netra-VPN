import asyncio
import logging
from typing import Any

from sqlalchemy import select
from sqlalchemy.ext.asyncio import AsyncSession

from app.core.config import Settings, get_settings
from app.core.logging import configure_logging
from app.db.session import Database
from app.models.app_version import AppVersion
from app.models.protocol import SupportedProtocol
from app.models.server import VpnServer

logger = logging.getLogger("netra.seed")

PROTOCOLS: list[dict[str, Any]] = [
    {
        "id": "l2tp_ipsec",
        "display_name": "L2TP/IPsec",
        "description": (
            "Android public APIs do not expose an L2TP/IPsec client. It is listed honestly "
            "as unsupported by the platform and cannot be provisioned by the app."
        ),
        "status": "unsupported_by_platform",
        "client_supported": False,
        "server_supported": True,
        "requires_android_api": None,
        "is_system_managed": False,
        "priority": 1,
    },
    {
        "id": "ikev2_ipsec",
        "display_name": "IKEv2/IPsec",
        "description": (
            "Provisioned by Android VpnManager as a system-managed profile on Android 11+ "
            "(API 30) with explicit user consent."
        ),
        "status": "system_managed",
        "client_supported": True,
        "server_supported": True,
        "requires_android_api": 30,
        "is_system_managed": True,
        "priority": 2,
    },
    {
        "id": "wireguard",
        "display_name": "WireGuard",
        "description": (
            "Reserved protocol identifier for future adapter work; no adapter is bundled yet."
        ),
        "status": "planned",
        "client_supported": False,
        "server_supported": True,
        "requires_android_api": None,
        "is_system_managed": False,
        "priority": 3,
    },
]

# Clearly-labelled demo rows for local UI work only. Hosts use the reserved .invalid TLD
# and every server is offline, so nothing suggests a reachable VPN endpoint exists.
DEMO_SERVERS: list[dict[str, Any]] = [
    {
        "name": "Frankfurt Demo Node",
        "country": "Germany",
        "city": "Frankfurt",
        "host": "fra-demo.vpn.invalid",
        "port": 500,
        "protocols": ["l2tp_ipsec", "ikev2_ipsec"],
    },
    {
        "name": "Amsterdam Demo Node",
        "country": "Netherlands",
        "city": "Amsterdam",
        "host": "ams-demo.vpn.invalid",
        "port": 500,
        "protocols": ["l2tp_ipsec", "ikev2_ipsec"],
    },
    {
        "name": "Tehran Demo Node",
        "country": "Iran",
        "city": "Tehran",
        "host": "thr-demo.vpn.invalid",
        "port": 500,
        "protocols": ["l2tp_ipsec", "ikev2_ipsec"],
    },
]


async def _seed_protocols(session: AsyncSession) -> None:
    for data in PROTOCOLS:
        protocol = await session.get(SupportedProtocol, data["id"])
        if protocol is None:
            session.add(SupportedProtocol(**data))
        else:
            for field, value in data.items():
                setattr(protocol, field, value)


async def _seed_app_version(session: AsyncSession, settings: Settings) -> None:
    version_code = 1
    row = await session.scalar(
        select(AppVersion).where(
            AppVersion.platform == "android",
            AppVersion.version_code == version_code,
        )
    )
    if row is None:
        session.add(
            AppVersion(
                platform="android",
                version=settings.app_version,
                version_code=version_code,
                min_supported_version_code=version_code,
                download_url=None,
                release_notes=(
                    "Development build. Distributed as a CI artifact until signing is configured."
                ),
            )
        )
    else:
        row.version = settings.app_version
        row.min_supported_version_code = version_code


async def _seed_demo_servers(session: AsyncSession) -> None:
    for data in DEMO_SERVERS:
        server = await session.scalar(select(VpnServer).where(VpnServer.host == data["host"]))
        if server is not None:
            continue
        protocols: list[SupportedProtocol] = []
        for protocol_id in data["protocols"]:
            protocol = await session.get(SupportedProtocol, protocol_id)
            if protocol is not None:
                protocols.append(protocol)
        session.add(
            VpnServer(
                name=data["name"],
                country=data["country"],
                city=data["city"],
                host=data["host"],
                port=data["port"],
                status="offline",
                load=0,
                is_premium=False,
                protocols=protocols,
            )
        )


async def seed_database(
    settings: Settings | None = None,
    *,
    database: Database | None = None,
) -> None:
    resolved = settings or get_settings()
    owned_database = database is None
    active_database = database or Database(resolved.database_url)
    try:
        async with active_database.session_factory() as session:
            await _seed_protocols(session)
            await _seed_app_version(session, resolved)
            if resolved.seed_demo_catalog and resolved.environment != "production":
                await _seed_demo_servers(session)
            await session.commit()
    finally:
        if owned_database:
            await active_database.dispose()


async def _main() -> None:
    settings = get_settings()
    configure_logging(settings.log_level)
    await seed_database(settings)
    logger.info("Reference data seeding complete", extra={"event": "seed_complete"})


if __name__ == "__main__":
    asyncio.run(_main())
