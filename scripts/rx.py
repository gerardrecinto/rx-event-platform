#!/usr/bin/env python3
"""Local helper: create secrets, mint test tokens, run an end-to-end smoke test. Stdlib only."""
import argparse
import base64
import hashlib
import hmac
import json
import os
import secrets
import sys
import time
import urllib.error
import urllib.request
import uuid
from pathlib import Path

ENV = Path(__file__).resolve().parent.parent / ".env"


def env(name, default=None):
    if os.environ.get(name):
        return os.environ[name]
    if ENV.exists():
        for line in ENV.read_text().splitlines():
            key, _, value = line.partition("=")
            if key == name:
                return value
    if default is not None:
        return default
    sys.exit(f"{name} is not set. Run: python3 scripts/rx.py init")


def init(path=ENV):
    if path.exists():
        print(f"{path.name} already exists, left unchanged")
        return
    path.touch(mode=0o600)
    path.write_text(f"DB_PASSWORD={secrets.token_hex(16)}\nRX_JWT_SECRET={secrets.token_hex(32)}\n")
    print(f"wrote {path.name} with random local secrets")


def b64(raw):
    return base64.urlsafe_b64encode(raw).rstrip(b"=").decode()


def token(secret, roles, ttl=3600, now=None):
    now = int(now or time.time())
    head = b64(json.dumps({"alg": "HS256", "typ": "JWT"}).encode())
    body = b64(json.dumps({"iss": "rx-local", "sub": "local-user", "roles": roles,
                           "iat": now, "exp": now + ttl}).encode())
    sig = hmac.new(secret.encode(), f"{head}.{body}".encode(), hashlib.sha256).digest()
    return f"{head}.{body}.{b64(sig)}"


def call(base, path, jwt, body=None, key=None):
    headers = {"Authorization": f"Bearer {jwt}"}
    if body is not None:
        headers["Content-Type"] = "application/json"
        headers["Idempotency-Key"] = key
    data = None if body is None else json.dumps(body).encode()
    with urllib.request.urlopen(urllib.request.Request(base + path, data, headers), timeout=10) as res:
        return res.status, json.load(res)


def wait_for(fn, what, seconds=60):
    end = time.time() + seconds
    while True:
        result = fn()
        if result:
            return result
        if time.time() > end:
            sys.exit(f"FAIL: timed out waiting for {what}. Check: docker compose logs api processor")
        time.sleep(0.5)


def smoke(base):
    jwt = token(env("RX_JWT_SECRET"), ["PHARMACIST", "AUDITOR"])
    cases = [("SYN-100001", 30, "APPROVED", "ELIGIBLE"), ("SYN-100010", 30, "REJECTED", "MEMBER_INACTIVE"),
             ("SYN-100001", 500, "REJECTED", "QUANTITY_LIMIT")]
    for member, quantity, status, reason in cases:
        claim = {"memberId": member, "ndc": "00000000001", "quantity": quantity, "daysSupply": 30}
        key = str(uuid.uuid4())
        code, created = call(base, "/api/v1/prescriptions", jwt, claim, key)
        assert code == 201, f"expected 201, got {code}"
        code, again = call(base, "/api/v1/prescriptions", jwt, claim, key)
        assert code == 200 and again["id"] == created["id"], "replay must return the same prescription"
        url = f"/api/v1/prescriptions/{created['id']}"
        done = wait_for(lambda: (r := call(base, url, jwt)[1])["status"] != "PENDING" and r, "a decision")
        assert (done["status"], done["reason"]) == (status, reason), done
        audit = call(base, f"/api/v1/audit/{created['id']}", jwt)[1]
        assert len(audit) == 1 and audit[0]["member"].startswith("****"), audit
        print(f"ok  {status:8} {reason:16} replay safe, one redacted audit entry")
    print(f"PASS. Open {base} and paste a token from: python3 scripts/rx.py token")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("command", choices=["init", "token", "smoke"])
    parser.add_argument("--role", action="append", choices=["VIEWER", "PHARMACIST", "AUDITOR"])
    parser.add_argument("--url", default=f"http://localhost:{env('WEB_PORT', '8095')}")
    args = parser.parse_args()
    if args.command == "init":
        init()
    elif args.command == "token":
        print(token(env("RX_JWT_SECRET"), args.role or ["PHARMACIST", "AUDITOR"]))
    else:
        try:
            smoke(args.url)
        except urllib.error.URLError as e:
            sys.exit(f"FAIL: {args.url}: {e}\n"
                     "  Stack not up?  docker compose up -d --build --wait\n"
                     "  Port taken?    add WEB_PORT=8096 to .env, then run that command again")


if __name__ == "__main__":
    main()
