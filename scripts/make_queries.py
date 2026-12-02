#!/usr/bin/env python3
"""Builds workload/queries.txt, the fixed query set of every benchmark.

Like the course's load-testing client, most queries are one or two words drawn from
workload/words.txt (the client's list of common English words). Twenty content queries are
added so that results are selective as well as broad. The seed is fixed: the file is
regenerated identically, and it is committed with the results that used it.
"""
import random
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
CONTENT = ["whale", "monster", "rabbit", "detective", "marriage", "vampire", "treasure island", "white whale",
           "mad hatter", "elizabeth darcy", "sherlock holmes", "war peace", "love letter", "king queen",
           "ship captain", "garden", "revolution", "philosophy", "quijote", "misérables"]

words = [w.strip() for w in (ROOT / "workload/words.txt").read_text(encoding="utf-8").splitlines() if w.strip()]
rng = random.Random(42)
queries = []
for _ in range(80):
    count = rng.randint(1, 2)
    queries.append(" ".join(rng.choice(words) for _ in range(count)))
queries += CONTENT
header = "# Fixed query set (scripts/make_queries.py, seed 42): 80 from the course client's word list, 20 content queries.\n"
(ROOT / "workload/queries.txt").write_text(header + "\n".join(queries) + "\n", encoding="utf-8")
print(f"{len(queries)} queries written")
