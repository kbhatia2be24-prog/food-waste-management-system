"""Tests for the internal API key guard on every non-public endpoint."""

from __future__ import annotations

from collections.abc import Callable
from pathlib import Path

import pytest
from fastapi.testclient import TestClient

from app.config import API_KEY_HEADER, ConfigurationError
from tests.conftest import TEST_API_KEY, WRONG_API_KEY

ACTIVE_VERSION = "2026-03-17-1000"
ARTIFACT_NAME = "attendance-2026-03-17-1000.joblib"


def test_models_is_rejected_without_the_internal_api_key(client: TestClient) -> None:
    response = client.get("/models")

    assert response.status_code == 401
    assert API_KEY_HEADER in response.json()["detail"]


def test_models_is_rejected_with_a_wrong_internal_api_key(client: TestClient) -> None:
    response = client.get("/models", headers={API_KEY_HEADER: WRONG_API_KEY})

    assert response.status_code == 401
    assert API_KEY_HEADER in response.json()["detail"]


def test_models_is_rejected_with_an_empty_internal_api_key(client: TestClient) -> None:
    response = client.get("/models", headers={API_KEY_HEADER: ""})

    assert response.status_code == 401
    assert API_KEY_HEADER in response.json()["detail"]


def test_models_returns_an_empty_registry_with_the_right_key(client: TestClient) -> None:
    response = client.get("/models", headers={API_KEY_HEADER: TEST_API_KEY})

    assert response.status_code == 200
    assert response.json() == {"versions": [], "active": None}


def test_models_lists_the_registered_versions(
    build_client: Callable[..., TestClient],
    write_manifest: Callable[[object], Path],
    write_artifact: Callable[[str], Path],
) -> None:
    write_artifact(ARTIFACT_NAME)
    write_manifest(
        {
            "active_version": ACTIVE_VERSION,
            "versions": [
                {
                    "version": ACTIVE_VERSION,
                    "algorithm": "XGBRegressor",
                    "created_at": "2026-03-17T10:00:00Z",
                    "artifact": ARTIFACT_NAME,
                    "metrics": {"mae": 12.4},
                }
            ],
        }
    )

    response = build_client().get("/models", headers={API_KEY_HEADER: TEST_API_KEY})

    assert response.status_code == 200
    assert response.json() == {
        "versions": [
            {
                "version": ACTIVE_VERSION,
                "algorithm": "XGBRegressor",
                "created_at": "2026-03-17T10:00:00Z",
                "artifact": ARTIFACT_NAME,
                "artifact_present": True,
                "metrics": {"mae": 12.4},
                "is_active": True,
            }
        ],
        "active": ACTIVE_VERSION,
    }


def test_the_service_refuses_to_start_without_the_internal_api_key(
    build_client: Callable[..., TestClient],
) -> None:
    with pytest.raises(ConfigurationError) as failure:
        build_client(api_key=None)

    assert "ML_INTERNAL_API_KEY" in str(failure.value)
