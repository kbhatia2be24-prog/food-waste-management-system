"""Tests for the public health endpoint and the model registry it reports on."""

from __future__ import annotations

from collections.abc import Callable
from pathlib import Path

from fastapi.testclient import TestClient

from app.config import API_KEY_HEADER
from tests.conftest import WRONG_API_KEY

ACTIVE_VERSION = "2026-03-17-1000"
ARTIFACT_NAME = "attendance-2026-03-17-1000.joblib"


def _manifest_with_one_version() -> dict[str, object]:
    return {
        "active_version": ACTIVE_VERSION,
        "versions": [
            {
                "version": ACTIVE_VERSION,
                "algorithm": "XGBRegressor",
                "created_at": "2026-03-17T10:00:00Z",
                "artifact": ARTIFACT_NAME,
                "metrics": {"mae": 12.4, "rmse": 18.1},
            }
        ],
    }


def test_health_reports_no_model_when_the_registry_is_empty(client: TestClient) -> None:
    response = client.get("/health")

    assert response.status_code == 200
    assert response.json() == {
        "status": "ok",
        "active_model_version": None,
        "model_loaded": False,
    }


def test_health_needs_no_internal_api_key(client: TestClient) -> None:
    response = client.get("/health", headers={API_KEY_HEADER: WRONG_API_KEY})

    assert response.status_code == 200
    assert response.json()["status"] == "ok"


def test_health_reports_the_active_version_once_a_model_is_registered(
    build_client: Callable[..., TestClient],
    write_manifest: Callable[[object], Path],
    write_artifact: Callable[[str], Path],
) -> None:
    write_artifact(ARTIFACT_NAME)
    write_manifest(_manifest_with_one_version())

    response = build_client().get("/health")

    assert response.status_code == 200
    assert response.json() == {
        "status": "ok",
        "active_model_version": ACTIVE_VERSION,
        "model_loaded": True,
    }


def test_health_reports_the_model_as_not_loaded_when_the_artifact_is_missing(
    build_client: Callable[..., TestClient],
    write_manifest: Callable[[object], Path],
) -> None:
    write_manifest(_manifest_with_one_version())

    response = build_client().get("/health")

    assert response.status_code == 200
    assert response.json() == {
        "status": "ok",
        "active_model_version": ACTIVE_VERSION,
        "model_loaded": False,
    }


def test_health_still_answers_when_the_manifest_is_not_valid_json(
    build_client: Callable[..., TestClient],
    models_dir: Path,
) -> None:
    (models_dir / "active.json").write_text("{ not json", encoding="utf-8")

    response = build_client().get("/health")

    assert response.status_code == 200
    assert response.json() == {
        "status": "ok",
        "active_model_version": None,
        "model_loaded": False,
    }
