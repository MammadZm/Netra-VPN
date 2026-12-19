from functools import lru_cache

from pydantic import Field, model_validator
from pydantic_settings import BaseSettings, SettingsConfigDict

# Development-only defaults. Production startup rejects these values.
DEV_JWT_SECRET = "dev-only-insecure-jwt-secret-change-me-0123456789"  # noqa: S105
DEV_VPN_ENCRYPTION_KEY = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="  # noqa: S105


class Settings(BaseSettings):
    model_config = SettingsConfigDict(
        env_file=".env",
        env_file_encoding="utf-8",
        extra="ignore",
    )

    app_name: str = "NETRA VPN API"
    app_version: str = "0.1.0"
    environment: str = "development"
    debug: bool = False
    log_level: str = "INFO"
    api_v1_prefix: str = "/api/v1"

    database_url: str = "postgresql+asyncpg://netra:netra@localhost:5432/netra_vpn"
    auto_create_tables: bool = False
    seed_demo_catalog: bool = True

    jwt_secret_key: str = DEV_JWT_SECRET
    jwt_algorithm: str = "HS256"
    jwt_issuer: str = "netra-vpn"
    access_token_expire_minutes: int = 15
    refresh_token_expire_days: int = 30

    vpn_encryption_key: str = DEV_VPN_ENCRYPTION_KEY

    rate_limit_enabled: bool = True
    auth_rate_limit_requests: int = 20
    auth_rate_limit_window_seconds: int = 60

    cors_origins: list[str] = Field(default_factory=list)

    @model_validator(mode="after")
    def validate_production_settings(self) -> "Settings":
        if self.environment != "production":
            return self
        problems: list[str] = []
        if self.jwt_secret_key == DEV_JWT_SECRET or len(self.jwt_secret_key) < 32:
            problems.append("JWT_SECRET_KEY must be a unique secret of at least 32 characters")
        if not self.vpn_encryption_key or self.vpn_encryption_key == DEV_VPN_ENCRYPTION_KEY:
            problems.append("VPN_ENCRYPTION_KEY must be a production Fernet key")
        if self.debug:
            problems.append("DEBUG must be disabled in production")
        if self.auto_create_tables:
            problems.append("AUTO_CREATE_TABLES must be disabled in production; use Alembic")
        if self.seed_demo_catalog:
            problems.append("SEED_DEMO_CATALOG must be disabled in production")
        if problems:
            raise ValueError("; ".join(problems))
        return self


@lru_cache(maxsize=1)
def get_settings() -> Settings:
    return Settings()
