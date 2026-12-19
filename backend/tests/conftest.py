from collections.abc import AsyncIterator
from pathlib import Path

import pytest_asyncio
from app.core.config import Settings
from app.main import create_app
from app.seed import seed_database
from cryptography.fernet import Fernet
from httpx import ASGITransport, AsyncClient


@pytest_asyncio.fixture
async def settings(tmp_path: Path) -> Settings:
    return Settings(
        environment="test",
        database_url=f"sqlite+aiosqlite:///{tmp_path / 'netra-test.db'}",
        auto_create_tables=True,
        seed_demo_catalog=False,
        jwt_secret_key="test-only-jwt-secret-key-0123456789abcdef",
        vpn_encryption_key=Fernet.generate_key().decode(),
        rate_limit_enabled=False,
        log_level="WARNING",
    )


@pytest_asyncio.fixture
async def app(settings: Settings) -> AsyncIterator[object]:
    application = create_app(settings)
    async with application.router.lifespan_context(application):
        await seed_database(settings, database=application.state.database)
        yield application


@pytest_asyncio.fixture
async def client(app: object) -> AsyncIterator[AsyncClient]:
    transport = ASGITransport(app=app)
    async with AsyncClient(transport=transport, base_url="http://testserver") as http_client:
        yield http_client
