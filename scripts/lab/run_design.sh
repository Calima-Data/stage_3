#!/usr/bin/env bash
# Runs every experiment of one design on the lab cluster. Usage: run_design.sh A|B
D=$1
cd /c/stage3lab/stage3
L() { java -jar tools/target/tools.jar "$@"; }
ctl() { printf '%s' "$2" > /c/stage3lab/serve/control/$1.txt; }
ts() { date +%H:%M:%S; }
ready_count() { L status 2>/dev/null | awk '$1 ~ /^pc[0-9]$/ && $4=="true" && $5=="true" && $7=="ready"' | wc -l; }
wait_ready() { local n=$1 t=0; while [ "$(ready_count)" -lt "$n" ]; do sleep 5; t=$((t+5)); if [ $t -ge 600 ]; then echo "[$(ts)] WARN: only $(ready_count)/$n ready after 10 min"; L status; return 1; fi; done; echo "[$(ts)] $n workers ready"; }
wait_dead() { local t=0; while L status 2>/dev/null | awk -v id=$1 '$1==id && $4=="true"' | grep -q .; do sleep 3; t=$((t+3)); [ $t -ge 120 ] && { echo "WARN: $1 still alive"; return 1; }; done; echo "[$(ts)] $1 is down"; }
step() { echo; echo "=================== [$(ts)] DESIGN $D: $* ==================="; }
start_staggered() { for w in "$@"; do ctl $w $D; [ "$D" = "B" ] && sleep 12; done; }

wait_ready 4
step "trace";            L trace LABEL=4nodes DOWN_S=20;            wait_ready 4
step "bench 4 nodes";    L bench LABEL=4nodes
step "bench 3 nodes";    ctl pc4 off; wait_dead pc4; sleep 5; L bench LABEL=3nodes
step "bench 2 nodes";    ctl pc3 off; wait_dead pc3; sleep 5; L bench LABEL=2nodes
step "bench 1 node";     ctl pc2 off; wait_dead pc2; sleep 5; L bench LABEL=1node
step "restart pc2-pc4";  start_staggered pc2 pc3 pc4; wait_ready 4; sleep 10
step "chaos one-node";   L chaos LABEL=4nodes SCENARIO=one-node;    wait_ready 4; sleep 10
step "chaos one-node (repeat)"; L chaos LABEL=4nodes SCENARIO=one-node; wait_ready 4; sleep 10
step "chaos two-nodes";  L chaos LABEL=4nodes SCENARIO=two-nodes
if [ "$D" = "B" ]; then wait_ready 4; step "recover-index"; L recover-index LABEL=4nodes; fi
wait_ready 4; sleep 10
step "chaos three-nodes"; L chaos LABEL=4nodes SCENARIO=three-nodes; wait_ready 4
step "DONE"; L status
