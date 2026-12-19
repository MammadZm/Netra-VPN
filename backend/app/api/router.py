from fastapi import APIRouter

from app.api.routes import (
    auth,
    config,
    devices,
    diagnostics,
    health,
    protocols,
    servers,
    subscriptions,
    users,
    vpn_profiles,
)
from app.core.config import Settings


def build_api_router(settings: Settings) -> APIRouter:
    router = APIRouter(prefix=settings.api_v1_prefix)
    router.include_router(health.router)
    router.include_router(config.router)
    router.include_router(auth.router)
    router.include_router(users.router)
    router.include_router(devices.router)
    router.include_router(subscriptions.router)
    router.include_router(servers.router)
    router.include_router(protocols.router)
    router.include_router(vpn_profiles.router)
    router.include_router(diagnostics.router)
    return router
