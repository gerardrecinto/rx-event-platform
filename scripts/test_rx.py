import base64
import hashlib
import hmac
import json

import rx


def test_token_is_a_signed_jwt_with_roles():
    head, body, sig = rx.token("s" * 32, ["VIEWER"], ttl=60, now=1000).split(".")
    claims = json.loads(base64.urlsafe_b64decode(body + "=="))
    assert claims["roles"] == ["VIEWER"] and claims["exp"] == 1060 and claims["iss"] == "rx-local"
    expected = hmac.new(b"s" * 32, f"{head}.{body}".encode(), hashlib.sha256).digest()
    assert base64.urlsafe_b64decode(sig + "=") == expected


def test_init_writes_private_secrets_once(tmp_path):
    path = tmp_path / ".env"
    rx.init(path)
    first = path.read_text()
    rx.init(path)
    assert path.read_text() == first
    assert path.stat().st_mode & 0o777 == 0o600
