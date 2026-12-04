"""Internal API key check for every endpoint except the public health probe.

The Spring Boot application is the only caller. It sends the shared key in the
``X-Internal-Api-Key`` header; the key itself comes from ``ML_INTERNAL_API_KEY`` on both
sides. A request without a matching key is rejected with HTTP 401.
"""

from __future__ import annotations

import logging
from secrets import compare_digest

from fastapi import Depends, HTTPException, status
from fastapi.security import APIKeyHeader

from app.config import API_KEY_HEADER, get_settings

logger = logging.getLogger(__name__)

MISSING_KEY_MESSAGE = (
    f"This endpoint is internal. Send the shared key in the {API_KEY_HEADER} header."
)
WRONG_KEY_MESSAGE = (
    f"The {API_KEY_HEADER} header does not match the key this service was started with. "
    "Check that the backend and the machine learning service read the same ML_INTERNAL_API_KEY."
)

# auto_error is off so that a missing header produces the same wording as a wrong one.
_api_key_header = APIKeyHeader(name=API_KEY_HEADER, auto_error=False)


def require_internal_api_key(provided_key: str | None = Depends(_api_key_header)) -> str:
    """Validate the internal key header and return it, or raise HTTP 401.

    The comparison is constant time so that a caller cannot learn the key byte by byte.
    """
    expected_key = get_settings().internal_api_key

    if not provided_key:
        logger.warning("Rejected an internal request that carried no %s header", API_KEY_HEADER)
        raise HTTPException(status_code=status.HTTP_401_UNAUTHORIZED, detail=MISSING_KEY_MESSAGE)

    if not compare_digest(provided_key, expected_key):
        logger.warning("Rejected an internal request that carried a wrong %s header", API_KEY_HEADER)
        raise HTTPException(status_code=status.HTTP_401_UNAUTHORIZED, detail=WRONG_KEY_MESSAGE)

    return provided_key
