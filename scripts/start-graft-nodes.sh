#!/usr/bin/env bash
# Host currency-exchange (19480 / http 19481) as a Graftcode node.
# Bootstraps original CurrencyExchangeServiceApplication / CurrencyExchangeRepository in THAT process.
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

assemble_graft_jar() {
  local dir="$EXCHANGE"
  local out="$dir/target/currency-exchange-service-graft.jar"
  mvn -f "$dir/pom.xml" -q compile -DskipTests 1>&2
  rm -rf "$dir/target/graft-lib"
  mvn -f "$dir/pom.xml" -q dependency:copy-dependencies \
    -DoutputDirectory="$dir/target/graft-lib" -DincludeScope=runtime 1>&2
  python3 - "$dir/target/classes" "$dir/target/graft-lib" "$out" <<'PY'
import os, sys, zipfile
from pathlib import Path
classes, lib, out = sys.argv[1], sys.argv[2], sys.argv[3]
seen = set()
merged = {}
os.makedirs(os.path.dirname(out), exist_ok=True)
MERGE = {
    "META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports",
    "META-INF/spring.factories",
}
with zipfile.ZipFile(out, "w") as dest:
    def add_bytes(arc, data):
        if arc.startswith("META-INF/") and arc.upper().endswith((".SF", ".DSA", ".RSA")):
            return
        if arc in MERGE:
            prev = merged.get(arc, b"")
            piece = data if data.endswith(b"\n") else data + b"\n"
            merged[arc] = prev + piece
            return
        if arc in seen:
            return
        seen.add(arc)
        dest.writestr(arc, data)
    for p in Path(classes).rglob("*"):
        if p.is_file():
            add_bytes(str(p.relative_to(classes)).replace("\\", "/"), p.read_bytes())
    for jar in sorted(Path(lib).glob("*.jar")):
        with zipfile.ZipFile(jar) as src:
            for info in src.infolist():
                if info.is_dir():
                    continue
                add_bytes(info.filename, src.read(info))
    for arc, data in merged.items():
        dest.writestr(arc, data)
print("assembled", out, file=sys.stderr)
PY
  echo "$out"
}

echo "building currency-exchange graft jar..."
EXCHANGE_JAR="$(assemble_graft_jar)"
echo "exchange jar: $EXCHANGE_JAR"
test -f "$EXCHANGE_JAR"

: > "$LOGDIR/exchange.gg.log"

nohup gg --runtime java \
  --modules "$EXCHANGE_JAR" \
  --types com.in28minutes.microservices.currencyexchangeservice.CurrencyExchangeFacade \
  --port 19480 --httpPort 19481 \
  --GV=0 --GMA=0 --GSMU=0 \
  > "$LOGDIR/exchange.gg.log" 2>&1 &
echo "exchange gg pid=$!"

wait_ws() {
  local log="$1"
  local label="$2"
  local i
  for i in $(seq 1 90); do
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
