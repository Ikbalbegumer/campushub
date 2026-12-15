import time

import jwt
import pytest

from app.config import Settings, get_settings
from app.database import normalize_url
from app.main import app

SECRET = "test-anahtari-" * 6


def token(secret=SECRET, exp=3600):
    claims = {"userId": 1, "role": "STUDENT", "exp": int(time.time()) + exp}
    return {"Authorization": "Bearer " + jwt.encode(claims, secret, algorithm="HS512")}


@pytest.fixture
def secured(client):
    app.dependency_overrides[get_settings] = lambda: Settings(jwt_secret=SECRET)
    return client


@pytest.mark.parametrize("headers", [{}, {"Authorization": "Bearer bozuk"}, token(secret="x" * 64), token(exp=-10)])
def test_writes_require_valid_token(secured, headers):
    for path in ("/clubs", "/events"):
        resp = secured.post(path, json={"name": "Robotik"}, headers=headers)
        assert resp.status_code == 401
        assert resp.json()["error"] == "UNAUTHORIZED"


def test_valid_token_can_write_and_reads_are_public(secured):
    assert secured.post("/clubs", json={"name": "Robotik"}, headers=token()).status_code == 201
    assert len(secured.get("/clubs").json()) == 1


def test_postgres_url_is_normalized():
    assert normalize_url("postgres://u:p@h/db") == "postgresql://u:p@h/db"
    assert normalize_url("postgresql://u:p@h/db") == "postgresql://u:p@h/db"
