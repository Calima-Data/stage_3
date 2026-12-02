#!/usr/bin/env python3
"""Runs a whole cluster on ONE machine, for development and for the pilot runs.

    python scripts/local_cluster.py up --design A --workers 3 --base C:/tmp/s3
    python scripts/local_cluster.py down --base C:/tmp/s3

It starts the Gutenberg stand-in, the coordinator, the gateway and N supervised workers on
different ports (worker i: HTTP 7100+10*i, Hazelcast 5701+i), each with its own data folder and
log in <base>/logs. Several processes on one computer are PROCESS scaling, not a cluster: the
lab deployment runs one worker per machine (see docs/LAB_GUIDE.md).
Keep <base> out of OneDrive or any synced folder: SQLite needs a local file system.
"""
import argparse
import json
import os
import subprocess
import sys
import time
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
JAR = {name: ROOT / name / "target" / f"{name}.jar" for name in ("coordinator", "gateway", "worker", "tools")}


def start(name, command, base, env=None):
    logs = base / "logs"
    logs.mkdir(parents=True, exist_ok=True)
    log = open(logs / f"{name}.log", "ab")
    flags = subprocess.CREATE_NEW_PROCESS_GROUP if os.name == "nt" else 0
    process = subprocess.Popen(command, cwd=ROOT, stdout=log, stderr=subprocess.STDOUT,
                               env={**os.environ, **(env or {})}, creationflags=flags)
    return {"name": name, "pid": process.pid}


def wait_http(url, timeout=90):
    deadline = time.time() + timeout
    while time.time() < deadline:
        try:
            with urllib.request.urlopen(url, timeout=2) as response:
                if response.status < 500:
                    return
        except Exception:
            time.sleep(0.3)
    raise RuntimeError(f"{url} not answering after {timeout}s")


def up(args):
    base = Path(args.base).resolve()
    if "onedrive" in str(base).lower():
        sys.exit("Choose a --base outside OneDrive: SQLite needs a local file system")
    state = base / "cluster.json"
    if state.exists():
        sys.exit(f"Already running according to {state}; run 'down' first")
    base.mkdir(parents=True, exist_ok=True)
    d = args.design
    procs = []
    procs.append(start("mock", ["java", "-jar", str(JAR["tools"]), "mock", "PORT=7900",
                                f"CORPUS_DIR={args.corpus}", f"MAX_BOOK_ID={args.max_book_id}"], base))
    wait_http("http://localhost:7900/1")
    procs.append(start("coordinator", ["java", f"-DCONFIG=deploy/design{d}/coordinator.properties", "-jar",
                                       str(JAR["coordinator"]), f"DATA_DIR={base / 'coordinator'}"], base))
    wait_http("http://localhost:7000/status")
    procs.append(start("gateway", ["java", f"-DCONFIG=deploy/design{d}/gateway.properties", "-jar", str(JAR["gateway"]),
                                   f"DATA_DIR={base / 'gateway'}", f"PORT={args.gateway_port}"], base))
    wait_http("http://localhost:8081/status")
    for i in range(args.workers):
        port = 7100 + 10 * i
        command = ["java", f"-DCONFIG=deploy/design{d}/worker.properties", "-jar", str(JAR["worker"]), "supervise",
                   f"PORT={port}", f"HZ_PORT={5701 + i}", f"WORKER_ID=local-w{i + 1}", "ADVERTISE_HOST=127.0.0.1",
                   "INFRA_HOST=127.0.0.1", f"DATA_DIR={base / f'worker-{i + 1}'}", f"HZ_BACKUPS={args.hz_backups}",
                   f"SEARCH_CACHE_SIZE={args.cache}"]
        procs.append(start(f"worker-{i + 1}", command, base, {"WORKER_HEAP": args.heap}))
        wait_http(f"http://localhost:{port}/health")
    state.write_text(json.dumps({"design": d, "processes": procs}, indent=2))
    print(f"Design {d}: {args.workers} workers, coordinator :7000, gateway :{args.gateway_port} (admin :8081), mock :7900. "
          f"Logs in {base / 'logs'}")


def down(args):
    base = Path(args.base).resolve()
    state = base / "cluster.json"
    if not state.exists():
        sys.exit("Not running")
    for proc in json.loads(state.read_text())["processes"]:
        if os.name == "nt":
            subprocess.run(["taskkill", "/F", "/T", "/PID", str(proc["pid"])], capture_output=True)
        else:
            subprocess.run(["pkill", "-KILL", "-P", str(proc["pid"])], capture_output=True)
            subprocess.run(["kill", "-9", str(proc["pid"])], capture_output=True)
        print(f"stopped {proc['name']}")
    state.unlink()


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawTextHelpFormatter)
    parser.add_argument("command", choices=["up", "down"])
    parser.add_argument("--base", required=True, help="data and logs folder, outside OneDrive")
    parser.add_argument("--design", choices=["A", "B"], default="A")
    parser.add_argument("--workers", type=int, default=3)
    parser.add_argument("--hz-backups", type=int, default=1)
    parser.add_argument("--cache", type=int, default=0)
    parser.add_argument("--heap", default="768m")
    parser.add_argument("--corpus", default=str(ROOT / "workload" / "corpus"))
    parser.add_argument("--max-book-id", type=int, default=100000)
    parser.add_argument("--gateway-port", type=int, default=8090, help="8080 is taken on some laptops")
    args = parser.parse_args()
    (up if args.command == "up" else down)(args)


if __name__ == "__main__":
    main()
