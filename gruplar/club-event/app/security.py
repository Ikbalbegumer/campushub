"""Kulup ve etkinlik ekleyen istekler icin JWT kontrolu.

Gateway token'i zaten kontrol ediyor; burada da kontrol edilmesi, Gateway'i atlayip servise
dogrudan gelen isteklerin veri eklemesini engeller.
"""
import jwt
from fastapi import Depends
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer

from app.config import Settings, get_settings
from app.errors import ApiError

_bearer = HTTPBearer(auto_error=False)


def require_user(
    credentials: HTTPAuthorizationCredentials | None = Depends(_bearer),
    settings: Settings = Depends(get_settings),
) -> None:
    if not settings.jwt_secret:
        return
    try:
        if credentials is None:
            raise jwt.InvalidTokenError("missing token")
        jwt.decode(
            credentials.credentials,
            settings.jwt_secret,
            algorithms=["HS256", "HS384", "HS512"],
            options={"require": ["exp"]},
        )
    except jwt.InvalidTokenError:
        raise ApiError(401, "UNAUTHORIZED", "A valid Bearer token is required.")
