#!/usr/bin/env python3
"""Recovery drill: submit while a dependency is down, bring it back, check nothing was lost."""
import subprocess
import sys
import time
import uuid

import rx

BASE = f"http://localhost:{rx.env('WEB_PORT', '8095')}"


def compose(*args):
    subprocess.run(["docker", "compose", *args], check=True, capture_output=True)


def main():
    jwt = rx.token(rx.env("RX_JWT_SECRET"), ["PHARMACIST"])
    claim = {"memberId": "SYN-200001", "ndc": "00000000002", "quantity": 30, "daysSupply": 30}
    for service in sys.argv[1:] or ["processor", "kafka"]:
        compose("stop", service)
        try:
            code, made = rx.call(BASE, "/api/v1/prescriptions", jwt, claim, str(uuid.uuid4()))
            url = f"/api/v1/prescriptions/{made['id']}"
            time.sleep(3)
            state = rx.call(BASE, url, jwt)[1]["status"]
            assert code == 201 and state == "PENDING", (code, state)
        finally:
            compose("start", service)
        started = time.time()
        done = rx.wait_for(lambda: (r := rx.call(BASE, url, jwt)[1])["status"] != "PENDING" and r,
                           f"recovery after {service} outage", 180)
        print(f"ok  {service} down: accepted and held PENDING, {done['status']} "
              f"{time.time() - started:.1f}s after restart")


if __name__ == "__main__":
    main()
