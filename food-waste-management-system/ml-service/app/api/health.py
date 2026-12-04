"""Public health endpoint.

This is the only endpoint that does not require the internal API key, so that the backend
and container orchestration can probe the service before they hold a key.
"""

from __future__ import annotations

import logging

from fastapi import APIRouter, Depends

from app.registry import ModelRegistry, get_registry
from app.schemas.common import HealthResponse

logger = logging.getLogger(__name__)

router = APIRouter(tags=["health"])


@router.get(
    "/health",
    response_model=HealthResponse,
    summary="Report service health and the active model version",
)
def read_health(registry: ModelRegistry = Depends(get_registry)) -> HealthResponse:
    """Report that the service is answering, and which model version it serves."""
    return HealthResponse(
        status="ok",
        active_model_version=registry.active_version,
        model_loaded=registry.model_loaded,
    )
