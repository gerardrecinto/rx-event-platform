#!/usr/bin/env bash
# Deploy to a throwaway kind cluster and run the smoke test against it.
set -euo pipefail
trap 'echo "FAILED. Look at: kubectl --context kind-rx -n rx get pods,events"' ERR
cd "$(dirname "$0")/.."
python3 scripts/rx.py init
set -a; . ./.env; set +a
K="kubectl --context kind-rx"
kind get clusters | grep -qx rx || kind create cluster --name rx --wait 120s
docker compose build api processor web
for s in api processor; do kind load docker-image "rx-event-platform-$s:latest" --name rx; done
$K apply -f deploy/k8s/base.yaml
$K -n rx create secret generic rx-secrets --from-env-file=.env --dry-run=client -o yaml | $K apply -f -
$K apply -f deploy/k8s/local-data.yaml
$K -n rx rollout status deploy/postgres deploy/kafka deploy/mongo --timeout=300s 2>/dev/null ||
  for d in postgres kafka mongo; do $K -n rx rollout status "deploy/$d" --timeout=300s; done
# One replica each so this fits a laptop. The manifests keep two.
for f in api processor; do
  sed -e 's/replicas: 2/replicas: 1/' -e 's/minReplicas: 2/minReplicas: 1/' "deploy/k8s/$f.yaml" | $K apply -f -
done
for d in api processor; do $K -n rx rollout status "deploy/$d" --timeout=420s; done
$K -n rx port-forward svc/api 18080:8080 >/dev/null & A=$!
$K -n rx port-forward svc/processor 18081:8081 >/dev/null & P=$!
trap 'kill $A $P' EXIT
sleep 3
python3 - <<'PY'
import sys, uuid
sys.path.insert(0, "scripts")
import rx
jwt = rx.token(rx.env("RX_JWT_SECRET"), ["PHARMACIST", "AUDITOR"])
body = {"memberId": "SYN-100001", "ndc": "00000000001", "quantity": 30, "daysSupply": 30}
_, made = rx.call("http://localhost:18080", "/api/v1/prescriptions", jwt, body, str(uuid.uuid4()))
url = f"/api/v1/prescriptions/{made['id']}"
done = rx.wait_for(lambda: (r := rx.call("http://localhost:18080", url, jwt)[1])["status"] != "PENDING" and r, "a decision")
audit = rx.call("http://localhost:18081", f"/api/v1/audit/{made['id']}", jwt)[1]
assert done["status"] == "APPROVED" and len(audit) == 1
print("PASS on kind: submitted, decided, audited")
PY
echo "Clean up with: kind delete cluster --name rx"
