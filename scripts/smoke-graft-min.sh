#!/usr/bin/env bash
# From a SEPARATE JVM, call CurrencyExchangeProxy over WS to localhost exchange gg.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
CONV="$ROOT/03.microservices/currency-conversion-service"
LOG="${1:-/workspace/conversions/spring-microservices-v3-test.log}"
export CURRENCY_EXCHANGE_GRAFT_HOST="${CURRENCY_EXCHANGE_GRAFT_HOST:-ws://localhost:19480/ws}"

if [ ! -d "$CONV/target/classes" ]; then
  mvn -f "$CONV/pom.xml" -q package -DskipTests
fi

CP_FILE="$(mktemp)"
mvn -f "$CONV/pom.xml" -q -DincludeScope=compile dependency:build-classpath -Dmdep.outputFile="$CP_FILE"
CP="$CONV/target/classes:$(cat "$CP_FILE")"
rm -f "$CP_FILE"

mkdir -p /tmp/smoke-spring-ms-v3-classes
javac -cp "$CP" -d /tmp/smoke-spring-ms-v3-classes "$ROOT/scripts/SmokeRemote.java"

{
  echo "==== graftcode-min smoke $(TZ=Europe/Warsaw date -Is) PT ($(date -u -Is)Z) ===="
  echo "gg 1.3.8 native"
  echo "exchange host = $CURRENCY_EXCHANGE_GRAFT_HOST  types=com.in28minutes.microservices.currencyexchangeservice.CurrencyExchangeFacade"
  echo "caller will be a separate JVM; exchange gg must already be up"
  ss -tlnp 2>/dev/null | awk '/19480/' || true
  echo "--- gg processes ---"
  ps -eo pid,cmd | awk '/gg --runtime/ && /19480/ && !/awk/'
  echo "--- invoke ---"
  java -cp "/tmp/smoke-spring-ms-v3-classes:$CP" SmokeRemote
  echo "--- exchange node log (pid lines) ---"
  grep -a "exchange pid=\|JPA CurrencyExchange store ready\|retrieveExchangeValue\|Type enabled\|Websocket server" /tmp/gg-logs/exchange.gg.log | tail -30 || true
} 2>&1 | tee "$LOG"
