#!/usr/bin/env python3
"""Draws every figure and comparison table of the report from the raw results.

    python scripts/plot_results.py                      # lab results in results/runs
    python scripts/plot_results.py --results results/pilot

For each design and configuration label the latest bench run is used. Output in <results>/figures/:
PNG charts, tables.md (side-by-side tables with run IDs and units) and runs_used.csv (the map from
each figure or table to the run IDs it was drawn from).
"""
import argparse
import csv
import json
from collections import defaultdict
from pathlib import Path

import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt  # noqa: E402
from matplotlib.ticker import MaxNLocator  # noqa: E402

COLORS = {"A": "#2b6cb0", "B": "#c05621"}
NAMES = {"A": "A: local index copies", "B": "B: Hazelcast distributed index"}


def load(results):
    benches, chaos = {}, []
    for summary in sorted((results / "runs").glob("*/summary.json")):
        data = json.loads(summary.read_text(encoding="utf-8"))
        run = summary.parent.name
        data["_run"] = run
        data["_dir"] = summary.parent
        if run.startswith("bench-"):
            benches[(data["design"], data["label"])] = data  # sorted by name, so the latest wins
        elif run.startswith("chaos-"):
            chaos.append(data)
    return benches, chaos


def scale(b):
    hosts = b.get("physical_hosts_with_workers") or 1
    return hosts if hosts > 1 else b.get("worker_processes", 1)


def scale_label(benches):
    return "worker machines" if any((b.get("physical_hosts_with_workers") or 1) > 1 for b in benches.values()) \
        else "worker processes on one machine (process scaling)"


def series(benches, design, value):
    points = sorted((scale(b), value(b), b["_run"]) for (d, _), b in benches.items() if d == design)
    return [p[0] for p in points], [p[1] for p in points], [p[2] for p in points]


def line_chart(benches, out, name, title, ylabel, value, err=None, used=None):
    fig, ax = plt.subplots(figsize=(6.4, 4))
    for design in ("A", "B"):
        xs, ys, runs = series(benches, design, value)
        if not xs:
            continue
        errs = [err(benches[next(k for k in benches if benches[k]["_run"] == r)]) for r in runs] if err else None
        ax.errorbar(xs, ys, yerr=errs, marker="o", capsize=4, color=COLORS[design], label=NAMES[design])
        used.extend((name, r) for r in runs)
    ax.set_title(title)
    ax.xaxis.set_major_locator(MaxNLocator(integer=True))
    ax.set_xlabel(scale_label(benches))
    ax.set_ylabel(ylabel)
    ax.grid(alpha=0.3)
    ax.legend()
    fig.tight_layout()
    fig.savefig(out / name, dpi=150)
    plt.close(fig)


def search_value(clients, key):
    def get(b):
        stats = b["search_mean_over_reps"].get(str(clients))
        return stats[key] if stats else float("nan")
    return get


def resources_chart(benches, out, used):
    """Index and document storage per node, and mean CPU during search, for the largest configuration."""
    fig, axes = plt.subplots(1, 2, figsize=(11, 4))
    for i, design in enumerate(("A", "B")):
        runs = [b for (d, _), b in benches.items() if d == design]
        if not runs:
            continue
        b = max(runs, key=scale)
        rows = [r for r in b["resources"] if r["phase"] == "end" and r["role"] == "worker"]
        nodes = [r["node"] for r in rows]
        ax = axes[i]
        ax.bar([n + "\nindex" for n in nodes], [r["index_mb"] for r in rows], color=COLORS[design])
        ax.bar([n + "\ndocs" for n in nodes], [r["docs_mb"] for r in rows], color="#a0aec0")
        ax.set_title(f"{NAMES[design]}\n{b['_run']}", fontsize=9)
        ax.set_ylabel("MB on the node (B: owned + backup entries in RAM)")
        ax.tick_params(axis="x", labelsize=7)
        used.append(("storage_per_node.png", b["_run"]))
    fig.tight_layout()
    fig.savefig(out / "storage_per_node.png", dpi=150)
    plt.close(fig)


def chaos_charts(chaos, out, used):
    for c in chaos:
        requests = c["_dir"] / "requests.csv"
        if not requests.exists():
            continue
        rows = list(csv.DictReader(requests.open(encoding="utf-8")))
        if not rows:
            continue
        t0 = int(rows[0]["sent_at_ms"])
        ok, bad = defaultdict(int), defaultdict(int)
        for r in rows:
            second = (int(r["sent_at_ms"]) - t0) // 1000
            (ok if r["status"] == "200" else bad)[second] += 1
        seconds = range(0, max(list(ok) + list(bad)) + 1)
        fig, ax = plt.subplots(figsize=(8, 3.2))
        ax.bar(seconds, [ok[s] for s in seconds], color="#38a169", label="successful")
        ax.bar(seconds, [bad[s] for s in seconds], bottom=[ok[s] for s in seconds], color="#e53e3e", label="failed / timeout")
        timeline = c.get("timeline_ms", {})
        load_start = timeline.get("load_start", 0)
        for key, style in (("fault", "--"), ("victims_ready_again", ":")):
            if key in timeline:
                ax.axvline((timeline[key] - load_start) / 1000, color="black", linestyle=style, label=key.replace("_", " "))
        ax.set_title(f"{c['design']} · {c['scenario']} · {c['_run']}", fontsize=9)
        ax.set_xlabel("seconds from the start of the load")
        ax.set_ylabel("requests per second")
        ax.legend(fontsize=7)
        fig.tight_layout()
        name = f"chaos_{c['_run']}.png"
        fig.savefig(out / name, dpi=150)
        plt.close(fig)
        used.append((name, c["_run"]))


def tables(benches, chaos, out, used):
    lines = ["# Comparison tables", "", f"Scale axis: {scale_label(benches)}. Every cell names its run ID.", ""]
    lines += ["## Ingestion and indexing", "", "| Design | Scale | Ingestion docs/s | Indexing docs/s | Indexing postings/s | End to end s | Run |",
              "|---|---|---|---|---|---|---|"]
    for (d, label), b in sorted(benches.items(), key=lambda kv: (kv[0][0], scale(kv[1]))):
        p = b["pipeline"]
        lines.append(f"| {d} | {scale(b)} | {p['ingestion_docs_per_s']} | {p['indexing_docs_per_s']} | {p['indexing_postings_per_s']} | "
                     f"{p['end_to_end_s']} | `{b['_run']}` |")
        used.append(("tables.md#pipeline", b["_run"]))
    lines += ["", "## Search on an idle cluster (mean ± sd over repetitions)", "",
              "| Design | Scale | Clients | qps | mean ms | p95 ms | max ms | errors | timeouts | Run |", "|---|---|---|---|---|---|---|---|---|---|"]
    for (d, label), b in sorted(benches.items(), key=lambda kv: (kv[0][0], scale(kv[1]))):
        for clients, m in b["search_mean_over_reps"].items():
            lines.append(f"| {d} | {scale(b)} | {clients} | {m['qps']} ± {m['qps_sd']} | {m['mean_ms']} ± {m['mean_ms_sd']} | "
                         f"{m['p95_ms']} ± {m['p95_ms_sd']} | {m['max_ms']} | {m['errors']} | {m['timeouts']} | `{b['_run']}` |")
    lines += ["", "## Search while indexing, freshness and equivalence", "",
              "| Design | Scale | qps while indexing | change vs idle | p95 ms while indexing | Freshness mean / max ms | Equal to reference | Run |",
              "|---|---|---|---|---|---|---|---|"]
    for (d, label), b in sorted(benches.items(), key=lambda kv: (kv[0][0], scale(kv[1]))):
        m = b["mixed"]
        f = b["freshness_summary"]
        lines.append(f"| {d} | {scale(b)} | {m['search_while_indexing']['qps']} | {m.get('search_qps_change_vs_idle_pct', '—')} % | "
                     f"{m['search_while_indexing']['p95_ms']} | {f['mean_ms']} / {f['max_ms']} | {b['equivalence']['all_equal']} | `{b['_run']}` |")
    lines += ["", "## Fault tests", "",
              "| Design | Scenario | Losses | Limit test | Failed requests | Longest outage s | p95 ms during | Lost docs | Index books missing | Equal to reference | Run |",
              "|---|---|---|---|---|---|---|---|---|---|---|"]
    for c in sorted(chaos, key=lambda c: (c["design"], c["scenario"], c["_run"])):
        a = c["availability"]
        integrity = c["integrity"]
        lines.append(f"| {c['design']} | {c['scenario']} | {c['concurrent_node_losses']} | {c['limit_test']} | {a['failed_requests_total']} | "
                     f"{a['longest_outage_s']} | {a['during']['p95_ms']} | {integrity['documents']['lost']} | "
                     f"{integrity['index']['books_missing_somewhere']} | {integrity['query_results_equal_reference']} | `{c['_run']}` |")
        used.append(("tables.md#faults", c["_run"]))
    (out / "tables.md").write_text("\n".join(lines) + "\n", encoding="utf-8")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawTextHelpFormatter)
    parser.add_argument("--results", default="results")
    args = parser.parse_args()
    results = Path(args.results)
    out = results / "figures"
    out.mkdir(parents=True, exist_ok=True)
    benches, chaos = load(results)
    used = []
    if benches:
        for clients in sorted({c for b in benches.values() for c in b["search_mean_over_reps"]}, key=int):
            line_chart(benches, out, f"search_qps_c{clients}.png", f"Search throughput, {clients} clients",
                       "successful queries / s", search_value(clients, "qps"), search_value(clients, "qps_sd"), used)
            line_chart(benches, out, f"search_p95_c{clients}.png", f"Search p95 latency, {clients} clients",
                       "ms", search_value(clients, "p95_ms"), search_value(clients, "p95_ms_sd"), used)
        line_chart(benches, out, "ingestion.png", "Ingestion throughput", "stored documents / s",
                   lambda b: b["pipeline"]["ingestion_docs_per_s"], used=used)
        line_chart(benches, out, "indexing.png", "Indexing throughput", "indexed documents / s",
                   lambda b: b["pipeline"]["indexing_docs_per_s"], used=used)
        line_chart(benches, out, "freshness.png", "Index freshness (worst backend, mean of probes)", "ms",
                   lambda b: b["freshness_summary"]["mean_ms"], used=used)
        line_chart(benches, out, "mixed_effect.png", "Search throughput change while indexing", "% vs idle",
                   lambda b: b["mixed"].get("search_qps_change_vs_idle_pct", float("nan")), used=used)
        resources_chart(benches, out, used)
    chaos_charts(chaos, out, used)
    tables(benches, chaos, out, used)
    with (out / "runs_used.csv").open("w", newline="", encoding="utf-8") as f:
        writer = csv.writer(f)
        writer.writerow(["figure_or_table", "run_id"])
        writer.writerows(sorted(set(used)))
    print(f"{len(benches)} bench runs, {len(chaos)} fault runs -> {out}")


if __name__ == "__main__":
    main()
