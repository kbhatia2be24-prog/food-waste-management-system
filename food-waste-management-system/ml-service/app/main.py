"""Application entry point for the FWMS machine learning service.

Startup validates the configuration and loads the model registry once, so that every
request answers from memory. A missing internal API key stops startup on purpose.
"""

from __future__ import annotations

import logging
from collections.abc import AsyncIterator
from contextlib import asynccontextmanager

from fastapi import FastAPI

from app import __version__
from app.api import health, models
from app.config import SERVICE_NAME, configure_logging, get_settings
from app.registry import ModelRegistry

logger = logging.getLogger(__name__)

API_DESCRIPTION = (
    "Internal prediction service for the food waste management system. "
    "It is called by the Spring Boot backend only, never by the browser, and it does not "
    "write to the database. Every endpoint except the health probe requires the "
    "X-Internal-Api-Key header."
)


@asynccontextmanager
async def lifespan(app: FastAPI) -> AsyncIterator[None]:
    """Load configuration and the model registry once per process."""
    settings = get_settings()
    registry = ModelRegistry(settings.models_dir)
    registry.load()

    app.state.settings = settings
    app.state.registry = registry

    logger.info("%s version %s is ready", SERVICE_NAME, __version__)
    try:
        yield
    finally:
        logger.info("%s is shutting down", SERVICE_NAME)


def create_app() -> FastAPI:
    """Build the FastAPI application with its routes wired up."""
    configure_logging()
    app = FastAPI(
        title=SERVICE_NAME,
        version=__version__,
        description=API_DESCRIPTION,
        lifespan=lifespan,
    )
    app.include_router(health.router)
    app.include_router(models.router)
    return app


app = create_app()
