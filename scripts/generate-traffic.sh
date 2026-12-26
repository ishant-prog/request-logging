#!/usr/bin/env bash
# Sends a mix of successful and failing requests so you can watch the logs (and rotation, with the rotation-demo profile).
# Usage: ./scripts/generate-traffic.sh [count] [base-url]
COUNT="${1:-200}"
BASE="${2:-http://localhost:8080}"
for i in $(seq 1 "$COUNT"); do
  curl -s -o /dev/null -X POST "$BASE/api/products" -H "Content-Type: application/json" -d "{\"name\":\"Item $i\",\"price\":$((i + 10))}"
  curl -s -o /dev/null "$BASE/api/products"
  curl -s -o /dev/null "$BASE/api/products/999999"                       # 404 -> WARN
  curl -s -o /dev/null -X POST "$BASE/api/products" -H "Content-Type: application/json" -d '{"name":""}'   # 400 -> WARN
  curl -s -o /dev/null "$BASE/api/demo/crash"                            # 500 -> ERROR (not available in prod)
done
echo "Sent $COUNT rounds of requests to $BASE"
