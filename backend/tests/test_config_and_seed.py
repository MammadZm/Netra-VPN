from pathlib import Path

import pytest
from app.core.config import Settings
from app.main import create_app
from app.models.app_version import AppVersion
from app.models.protocol import SupportedProtocol
from app.models.server import VpnServer
from app.seed import seed_database
from cryptography.fernet import Fernet
from pydantic import ValidationError
from sqlalchemy import func, select


def test_production_settings_reject_insecure_defaults() -> None:
    with pytest.raises(ValidationError) as exc_info:
        Settings(
            environment="production", seed_demo_catalog=True, auto_create_tables=True, debug=True
        )
    message = str(exc_info.value)
    assert "JWT_SECRET_KEY" in message
    assert "VPN_ENCRYPTION_KEY" in message
    assert "DEBUG must be disabled" in message
    assert "AUTO_CREATE_TABLES" in message
    assert "SEED_DEMO_CATALOG" in message


def test_production_app_disables_docs() -> None:
    settings = Settings(
        environment="production",
        seed_demo_catalog=False,
        auto_create_tables=False,
        debug=False,
        jwt_secret_key="p" * 48,
        vpn_encryption_key=Fernet.generate_key().decode(),
        database_url="sqlite+aiosqlite:///:memory:",
    )
    app = create_app(settings)
    assert app.docs_url is None
    assert app.redoc_url is None
    assert app.openapi_url is None


async def test_seed_is_idempotent_and_demo_catalog_is_honest(
    app: object, settings: Settings
) -> None:
    async with app.state.database.session_factory() as session:  # type: ignore[attr-defined]
        assert await session.scalar(select(func.count()).select_from(SupportedProtocol)) == 3
        assert await session.scalar(select(func.count()).select_from(AppVersion)) == 1
        assert await session.scalar(select(func.count()).select_from(VpnServer)) == 0

    await seed_database(settings, database=app.state.database)  # type: ignore[attr-defined]
    demo_settings = settings.model_copy(update={"seed_demo_catalog": True})
    await seed_database(demo_settings, database=app.state.database)  # type: ignore[attr-defined]
    await seed_database(demo_settings, database=app.state.database)  # type: ignore[attr-defined]

    async with app.state.database.session_factory() as session:  # type: ignore[attr-defined]
        assert await session.scalar(select(func.count()).select_from(SupportedProtocol)) == 3
        assert await session.scalar(select(func.count()).select_from(AppVersion)) == 1
        servers = (await session.execute(select(VpnServer))).scalars().all()
    assert len(servers) == 3
    for server in servers:
        assert server.host.endswith(".invalid")
        assert server.status == "offline"
        assert server.load == 0
        assert server.is_premium is False


def test_alembic_ini_and_env_example_exist() -> None:
    backend_root = Path(__file__).resolve().parents[1]
    assert (backend_root / "alembic.ini").is_file()
    assert (backend_root / ".env.example").is_file()
