"""Shared fixtures for the machine learning service tests.

Every test runs against a temporary models directory and a temporary environment, so the
results do not depend on the developer's own ``.env`` file or on trained artifacts.
"""

from __future__ import annotations

import json
from collections.abc import Callable, Iterator
from contextlib import ExitStack
from pathlib import Path

import pytest
from fastapi.testclient import TestClient

from app import config
from app.config import API_KEY_ENV_VAR, MODELS_DIR_ENV_VAR, PORT_ENV_VAR, get_settings
from app.main import create_app
from app.registry import ACTIVE_MANIFEST_FILE

TEST_API_KEY = "test-internal-key-a41f7c"
WRONG_API_KEY = "test-internal-key-wrong"


@pytest.fixture(autouse=True)
def isolated_environment(monkeypatch: pytest.MonkeyPatch, tmp_path: Path) -> Iterator[None]:
    """Point the service at an absent .env file and clear the cached settings."""
    monkeypatch.setattr(config, "ENV_FILE", tmp_path / "absent.env")
    for variable in (API_KEY_ENV_VAR, MODELS_DIR_ENV_VAR, PORT_ENV_VAR):
        monkeypatch.delenv(variable, raising=False)
    get_settings.cache_clear()
    yield
    get_settings.cache_clear()


@pytest.fixture
def models_dir(tmp_path: Path) -> Path:
    """An empty models directory standing in for ``ml-service/models``."""
    directory = tmp_path / "models"
    directory.mkdir()
    return directory


@pytest.fixture
def write_manifest(models_dir: Path) -> Callable[[object], Path]:
    """Write a model manifest into the temporary models directory."""

    def _write_manifest(manifest: object) -> Path:
        path = models_dir / ACTIVE_MANIFEST_FILE
        path.write_text(json.dumps(manifest), encoding="utf-8")
        return path

    return _write_manifest


@pytest.fixture
def write_artifact(models_dir: Path) -> Callable[[str], Path]:
    """Create a stand-in artifact file so the registry sees the version as available."""

    def _write_artifact(file_name: str) -> Path:
        path = models_dir / file_name
        path.write_bytes(b"joblib artifact placeholder")
        return path

    return _write_artifact


@pytest.fixture
def build_client(
    monkeypatch: pytest.MonkeyPatch, models_dir: Path
) -> Iterator[Callable[..., TestClient]]:
    """Build a client that runs the real startup, after the test has arranged the files."""
    with ExitStack() as stack:

        def _build_client(api_key: str | None = TEST_API_KEY) -> TestClient:
            if api_key is None:
                monkeypatch.delenv(API_KEY_ENV_VAR, raising=False)
            else:
                monkeypatch.setenv(API_KEY_ENV_VAR, api_key)
            monkeypatch.setenv(MODELS_DIR_ENV_VAR, str(models_dir))
            get_settings.cache_clear()
            return stack.enter_context(TestClient(create_app()))

        yield _build_client


@pytest.fixture
def client(build_client: Callable[..., TestClient]) -> TestClient:
    """A started client with an empty model registry."""
    return build_client()
