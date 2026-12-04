"""Runtime configuration for the FWMS machine learning service.

Every setting comes from the environment. The shared repository ``.env`` file is loaded
with python-dotenv so that a local run picks up the same values as the Spring Boot
application and the frontend. Real environment variables always win over the file.
"""

from __future__ import annotations

import logging
import os
from dataclasses import dataclass
from functools import lru_cache
from pathlib import Path

from dotenv import load_dotenv

logger = logging.getLogger(__name__)

SERVICE_NAME = "FWMS machine learning service"

#: ``ml-service/`` on disk. Relative paths in the environment resolve against it.
SERVICE_ROOT: Path = Path(__file__).resolve().parent.parent

#: The single ``.env`` shared by all three services, one level above ``ml-service/``.
ENV_FILE: Path = SERVICE_ROOT.parent / ".env"

#: Header carrying the shared key that Spring Boot sends on every protected call.
API_KEY_HEADER = "X-Internal-Api-Key"

API_KEY_ENV_VAR = "ML_INTERNAL_API_KEY"
MODELS_DIR_ENV_VAR = "ML_MODELS_DIR"
PORT_ENV_VAR = "ML_PORT"

DEFAULT_MODELS_DIR = "models"
DEFAULT_PORT = 8000

LOG_FORMAT = "%(asctime)s %(levelname)-5s %(name)s - %(message)s"


class ConfigurationError(RuntimeError):
    """Raised when a required environment variable is missing or cannot be parsed."""


@dataclass(frozen=True)
class Settings:
    """Validated settings for one process."""

    internal_api_key: str
    models_dir: Path
    port: int


def configure_logging(level: int = logging.INFO) -> None:
    """Install a console log handler once, unless the host already configured one."""
    logging.basicConfig(level=level, format=LOG_FORMAT)


def load_env_file(path: Path) -> bool:
    """Load the shared ``.env`` into the process environment without overriding it.

    Returns True when the file existed and was read.
    """
    if not path.is_file():
        logger.info("No .env file at %s, reading configuration from the environment only", path)
        return False
    load_dotenv(dotenv_path=path, override=False)
    logger.info("Loaded configuration defaults from %s", path)
    return True


def _read_api_key() -> str:
    raw = os.environ.get(API_KEY_ENV_VAR, "").strip()
    if not raw:
        raise ConfigurationError(
            f"{API_KEY_ENV_VAR} is not set. The machine learning service refuses to start without it, "
            f"because every protected endpoint is guarded by that shared key. Set {API_KEY_ENV_VAR} in the "
            "repository .env file (copy .env.example) to the same value the backend uses."
        )
    return raw


def _read_models_dir() -> Path:
    raw = os.environ.get(MODELS_DIR_ENV_VAR, "").strip() or DEFAULT_MODELS_DIR
    candidate = Path(raw).expanduser()
    if not candidate.is_absolute():
        candidate = SERVICE_ROOT / candidate
    return candidate.resolve()


def _read_port() -> int:
    raw = os.environ.get(PORT_ENV_VAR, "").strip()
    if not raw:
        return DEFAULT_PORT
    try:
        port = int(raw)
    except ValueError as exc:
        raise ConfigurationError(
            f"{PORT_ENV_VAR} must be a whole number between 1 and 65535, but it is {raw!r}. "
            "Fix the value in the repository .env file."
        ) from exc
    if not 1 <= port <= 65535:
        raise ConfigurationError(
            f"{PORT_ENV_VAR} must be between 1 and 65535, but it is {port}. "
            "Fix the value in the repository .env file."
        )
    return port


@lru_cache(maxsize=1)
def get_settings() -> Settings:
    """Build the settings for this process, reading the shared ``.env`` on first use.

    Raises ConfigurationError when a required variable is missing or invalid.
    """
    load_env_file(ENV_FILE)
    settings = Settings(
        internal_api_key=_read_api_key(),
        models_dir=_read_models_dir(),
        port=_read_port(),
    )
    logger.info("Model registry directory resolved to %s", settings.models_dir)
    return settings
