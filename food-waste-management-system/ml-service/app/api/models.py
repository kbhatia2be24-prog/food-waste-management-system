"""Model registry endpoint.

Lists the trained model versions the service knows about. Protected by the internal API key.
"""

from __future__ import annotations

import logging

from fastapi import APIRouter, Depends

from app.registry import ModelRegistry, get_registry
from app.schemas.common import ErrorResponse, ModelListResponse
from app.security import require_internal_api_key

logger = logging.getLogger(__name__)

router = APIRouter(
    tags=["models"],
    dependencies=[Depends(require_internal_api_key)],
    responses={401: {"model": ErrorResponse, "description": "The internal API key is missing or wrong."}},
)


@router.get(
    "/models",
    response_model=ModelListResponse,
    summary="List the registered model versions",
)
def list_models(registry: ModelRegistry = Depends(get_registry)) -> ModelListResponse:
    """Return every registered model version and the one currently served."""
    return ModelListResponse(versions=registry.versions, active=registry.active_version)
