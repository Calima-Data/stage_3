#!/usr/bin/env bash
# Pilot runs on ONE machine (process scaling), to validate every experiment before the lab.
# Results go to results/pilot/runs/. They are not cluster results: all processes share one host.
#   bash scripts/pilot.sh C:/tmp/s3pilot
set -u
cd "$(dirname "$0")/.."
BASE=${1:-C:/tmp/s3pilot}
L="java -jar tools/target/tools.jar"
COMMON="GATEWAY_URL=http://localhost:8090 RESULTS_DIR=results/pilot/runs"
BENCH="BOOKS=200 EXTRA_BOOKS=150 CONCURRENCY=4,16 REPS=3 WARMUP_S=5 WINDOW_S=15 MARKERS=5"
CHAOS="DOWN_S=20 BEFORE_S=15 AFTER_S=20 RATE=30 BASE_BOOKS=100 INGEST_BOOKS=300"

up() {   # design workers
  python scripts/local_cluster.py down --base "$BASE" >/dev/null 2>&1
  rm -rf "$BASE"
  python scripts/local_cluster.py up --design "$1" --workers "$2" --base "$BASE" || exit 1
  sleep 8
}

for d in ${DESIGNS:-A B}; do
  for w in 1 2 3; do
    echo "=== design $d, $w worker process(es): bench"
    up "$d" "$w"
    $L bench $COMMON $BENCH LABEL=pilot-${w}proc
  done
  echo "=== design $d: matrix, trace, chaos"
  $L matrix $COMMON LABEL=pilot-3proc
  $L trace $COMMON LABEL=pilot-3proc DOWN_S=15
  $L chaos $COMMON $CHAOS LABEL=pilot-3proc SCENARIO=one-node
  $L chaos $COMMON $CHAOS LABEL=pilot-3proc SCENARIO=two-nodes
  if [ "$d" = "B" ]; then
    $L recover-index $COMMON LABEL=pilot-3proc
  fi
done
python scripts/local_cluster.py down --base "$BASE"
echo "=== pilot done"
