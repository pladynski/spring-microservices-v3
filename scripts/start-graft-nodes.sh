#!/usr/bin/env bash
# Host currency-exchange as a Graftcode node on 19480.
# Facade wraps original JPA CurrencyExchange / data.sql seed in THAT process.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
EXCHANGE="$ROOT/03.microservices/currency-exchange-service"
LOGDIR="${LOGDIR:-/tmp/gg-logs}"
mkdir -p "$LOGDIR"

kill_port() {
  local port="$1"
  local pids
  pids="$(ss -tlnp 2>/dev/null | awk -v p=":$port" '$4 ~ p {print}' | grep -oE 'pid=[0-9]+' | cut -d= -f2 | sort -u || true)"
  if [ -n "$pids" ]; then
    echo "killing leftover gg on port $port: $pids"
    kill -9 $pids 2>/dev/null || true
  fi
}

kill_port 19480
kill_port 19481
sleep 1

mvn -f "$EXCHANGE/pom.xml" -q compile -DskipTests
mvn -f "$EXCHANGE/pom.xml" -q dependency:copy-dependencies -DoutputDirectory="$EXCHANGE/target/graft-lib" -DincludeScope=runtime
OUT="$EXCHANGE/target/currency-exchange-service-graft.jar"
rm -f "$OUT"
jar cf "$OUT" -C "$EXCHANGE/target/classes" .
JPA="$(ls "$EXCHANGE/target/graft-lib"/jakarta.persistence-api-*.jar 2>/dev/null | head -1 || true)"
if [ -z "${JPA:-}" ]; then
  JPA="$(ls "$HOME/.m2/repository/jakarta/persistence/jakarta.persistence-api/"*/jakarta.persistence-api-*.jar 2>/dev/null | tail -1 || true)"
fi
MODULES="$OUT"
if [ -n "${JPA:-}" ]; then
  MODULES="$OUT,$JPA"
fi
echo "exchange modules: $MODULES"
test -f "$OUT"

: > "$LOGDIR/exchange.gg.log"
nohup gg --runtime java \
  --modules "$MODULES" \
  --types com.in28minutes.microservices.currencyexchangeservice.CurrencyExchangeFacade \
  --port 19480 --httpPort 19481 \
  --GV=0 --GMA=0 --GSMU=0 \
  > "$LOGDIR/exchange.gg.log" 2>&1 &
echo "exchange gg pid=$!"

wait_ws() {
  local log="$1"
  local label="$2"
  local i
  for i in $(seq 1 60); do
    if grep -a -q "Websocket server is available" "$log" 2>/dev/null; then
      echo "$label ready"
      grep -a "Websocket server is available\|Type enabled" "$log" | tail -8
      return 0
    fi
    if grep -a -q "Error initializing" "$log" 2>/dev/null; then
      echo "$label failed to initialize" >&2
      tail -80 "$log" >&2 || true
      return 1
    fi
    sleep 1
  done
  echo "$label did not become ready" >&2
  tail -80 "$log" >&2 || true
  return 1
}

wait_ws "$LOGDIR/exchange.gg.log" exchange
