"""Model registry package.

Holds the manifest of trained model versions and tells the rest of the service which
version is active. Loading the estimators themselves arrives with the Sprint 3 models.
"""

from app.registry.registry import ACTIVE_MANIFEST_FILE, ModelRegistry, get_registry

__all__ = ["ACTIVE_MANIFEST_FILE", "ModelRegistry", "get_registry"]
