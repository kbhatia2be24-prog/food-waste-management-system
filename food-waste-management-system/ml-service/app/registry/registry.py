"""Reads the model registry manifest from the models directory.

The manifest is a single JSON file, ``models/active.json``, written by the training run.
It lists every trained version and names the one the service should serve::

    {
      "active_version": "2026-03-17-1000",
      "versions": [
        {
          "version": "2026-03-17-1000",
          "algorithm": "XGBRegressor",
          "created_at": "2026-03-17T10:00:00Z",
          "artifact": "attendance-2026-03-17-1000.joblib",
          "metrics": {"mae": 12.4, "rmse": 18.1}
        }
      ]
    }

Until a model is trained the manifest is absent, so the registry is empty and the service
reports that no model is loaded. A manifest that cannot be read is logged and treated as
empty, because a broken file must not stop the service from answering its health probe.
"""

from __future__ import annotations

import json
import logging
from pathlib import Path

from fastapi import Request

from app.schemas.common import ModelVersionInfo

logger = logging.getLogger(__name__)

ACTIVE_MANIFEST_FILE = "active.json"

_VERSIONS_KEY = "versions"
_ACTIVE_KEY = "active_version"


class ModelRegistry:
    """In-memory view of the model manifest, loaded once at application startup."""

    def __init__(self, models_dir: Path) -> None:
        self._models_dir = Path(models_dir)
        self._versions: list[ModelVersionInfo] = []
        self._active_version: str | None = None

    @property
    def models_dir(self) -> Path:
        """Directory the manifest and the artifact files live in."""
        return self._models_dir

    @property
    def manifest_path(self) -> Path:
        """Full path of the manifest file, whether or not it exists."""
        return self._models_dir / ACTIVE_MANIFEST_FILE

    @property
    def versions(self) -> list[ModelVersionInfo]:
        """Every registered version, in manifest order."""
        return list(self._versions)

    @property
    def active_version(self) -> str | None:
        """Version identifier the service serves, or None when the registry is empty."""
        return self._active_version

    @property
    def model_loaded(self) -> bool:
        """True when a version is active and its artifact file is present on disk."""
        return any(version.is_active and version.artifact_present for version in self._versions)

    def load(self) -> None:
        """Read the manifest, replacing whatever the registry held before.

        Never raises: a missing, unreadable or malformed manifest leaves the registry empty.
        """
        self._versions = []
        self._active_version = None

        manifest = self._read_manifest()
        if manifest is None:
            return

        entries = manifest.get(_VERSIONS_KEY)
        if not isinstance(entries, list):
            logger.error(
                "Model manifest %s has no '%s' list, treating the registry as empty",
                self.manifest_path,
                _VERSIONS_KEY,
            )
            return

        declared_active = manifest.get(_ACTIVE_KEY)
        active_version = declared_active if isinstance(declared_active, str) and declared_active else None

        versions: list[ModelVersionInfo] = []
        for entry in entries:
            info = self._parse_entry(entry, active_version)
            if info is not None:
                versions.append(info)

        if active_version is not None and not any(v.version == active_version for v in versions):
            logger.error(
                "Model manifest %s names active version %s, which is not in the versions list",
                self.manifest_path,
                active_version,
            )
            active_version = None

        self._versions = versions
        self._active_version = active_version

        if active_version is None:
            logger.info(
                "Model registry loaded %d version(s) from %s with no active version",
                len(versions),
                self.manifest_path,
            )
        else:
            logger.info(
                "Model registry loaded %d version(s) from %s, serving version %s",
                len(versions),
                self.manifest_path,
                active_version,
            )

    def _read_manifest(self) -> dict[str, object] | None:
        path = self.manifest_path
        if not path.is_file():
            logger.info("No model manifest at %s, the registry starts empty", path)
            return None
        try:
            raw = path.read_text(encoding="utf-8")
        except OSError:
            logger.exception("Could not read the model manifest %s, treating the registry as empty", path)
            return None
        try:
            manifest = json.loads(raw)
        except json.JSONDecodeError:
            logger.exception("Model manifest %s is not valid JSON, treating the registry as empty", path)
            return None
        if not isinstance(manifest, dict):
            logger.error("Model manifest %s must contain a JSON object, treating the registry as empty", path)
            return None
        return manifest

    def _parse_entry(self, entry: object, active_version: str | None) -> ModelVersionInfo | None:
        if not isinstance(entry, dict):
            logger.error("Skipping a model manifest entry that is not a JSON object in %s", self.manifest_path)
            return None

        version = entry.get("version")
        if not isinstance(version, str) or not version:
            logger.error("Skipping a model manifest entry without a version in %s", self.manifest_path)
            return None

        artifact = entry.get("artifact")
        artifact_name = artifact if isinstance(artifact, str) and artifact else None
        artifact_present = bool(artifact_name) and (self._models_dir / artifact_name).is_file()
        if artifact_name and not artifact_present:
            logger.error(
                "Model version %s names artifact %s, which is missing from %s",
                version,
                artifact_name,
                self._models_dir,
            )

        return ModelVersionInfo(
            version=version,
            algorithm=_optional_str(entry.get("algorithm")),
            created_at=_optional_str(entry.get("created_at")),
            artifact=artifact_name,
            artifact_present=artifact_present,
            metrics=_numeric_metrics(entry.get("metrics")),
            is_active=version == active_version,
        )


def _optional_str(value: object) -> str | None:
    return value if isinstance(value, str) and value else None


def _numeric_metrics(value: object) -> dict[str, float]:
    if not isinstance(value, dict):
        return {}
    return {
        str(key): float(item)
        for key, item in value.items()
        if isinstance(item, (int, float)) and not isinstance(item, bool)
    }


def get_registry(request: Request) -> ModelRegistry:
    """FastAPI dependency returning the registry loaded during application startup."""
    return request.app.state.registry
