"""Response models returned by the machine learning service.

These shapes are part of the contract with the Spring Boot application: the backend
deserialises them directly, so field names must not change without changing the backend.
"""

from __future__ import annotations

from typing import Literal

from pydantic import BaseModel, ConfigDict, Field


class HealthResponse(BaseModel):
    """Answer of the public ``GET /health`` probe."""

    model_config = ConfigDict(protected_namespaces=())

    status: Literal["ok"] = Field(description="Always 'ok' when the service answers.")
    active_model_version: str | None = Field(
        default=None,
        description="Version identifier of the active model, or null when no model is registered.",
    )
    model_loaded: bool = Field(
        default=False,
        description="True when the active version is registered and its artifact file is present.",
    )


class ModelVersionInfo(BaseModel):
    """One entry of the model registry."""

    version: str = Field(description="Version identifier, unique inside the registry.")
    algorithm: str | None = Field(
        default=None, description="Name of the estimator the version was trained with."
    )
    created_at: str | None = Field(
        default=None, description="Moment the version was trained, as an ISO-8601 string."
    )
    artifact: str | None = Field(
        default=None, description="Artifact file name relative to the models directory."
    )
    artifact_present: bool = Field(
        default=False, description="True when the artifact file exists in the models directory."
    )
    metrics: dict[str, float] = Field(
        default_factory=dict, description="Evaluation metrics recorded when the version was trained."
    )
    is_active: bool = Field(default=False, description="True for the version the service serves.")


class ModelListResponse(BaseModel):
    """Answer of the protected ``GET /models`` endpoint."""

    versions: list[ModelVersionInfo] = Field(
        default_factory=list, description="Every registered version, newest registration order kept."
    )
    active: str | None = Field(
        default=None, description="Version identifier currently served, or null when none is active."
    )


class ErrorResponse(BaseModel):
    """Error body produced by FastAPI for a failed request."""

    detail: str = Field(description="What went wrong and how to fix it.")
