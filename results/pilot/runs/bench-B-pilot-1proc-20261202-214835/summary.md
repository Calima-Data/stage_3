# Benchmark bench-B-pilot-1proc-20261202-214835

Design **B**, configuration `pilot-1proc`: 1 physical host(s) with workers, 1 worker process(es).

## Pipeline

| Measure | Value |
|---|---|
| books | 200 |
| ingested | 200 |
| indexed | 200 |
| failed | 0 |
| ingestion_docs_per_s | 35.73 |
| ingestion_completion_s | 5.6 |
| indexing_docs_per_s | 24.65 |
| indexing_postings_per_s | 185628 |
| indexing_completion_s | 8.11 |
| end_to_end_s | 8.4 |

Replica catch-up after the last update: 42 ms. Equivalence with the reference: {all_equal=true, matching_per_backend={local-w1=99/99}}.

## Search on an idle cluster (mean of repetitions, ± sd)

| Clients | qps | mean ms | p95 ms | max ms | errors | timeouts |
|---|---|---|---|---|---|---|
| 4 | 2550.22 ± 359.72 | 1.58 ± 0.24 | 2.41 ± 0.84 | 25.97 | 0 | 0 |
| 16 | 7067.76 ± 64.57 | 2.26 ± 0.02 | 3.31 ± 0.07 | 36.34 | 0 | 0 |

## Search while indexing

{clients=16, search_while_indexing={requests=63129, successful=63129, errors=0, timeouts=0, window_s=14.842, qps=4253.4, mean_ms=3.64, p50_ms=2.8, p95_ms=8.0, p99_ms=17.78, max_ms=122.39, served_by={local-w1=63129}}, indexing_under_search_load={books=150, ingested=150, indexed=150, failed=0, ingestion_completion_s=4.79, ingestion_docs_per_s=31.3, indexing_completion_s=14.48, indexing_docs_per_s=10.36, indexing_postings_per_s=78777, end_to_end_s=14.73, ingested_by={local-w1=150}, indexed_by={local-w1=150}}, duration_s=16.246, search_qps_change_vs_idle_pct=-39.82, search_p95_idle_ms=3.31}

## Index freshness

{markers=5, max_ms=7.0, mean_submit_to_ack_ms=309.0, mean_ms=5.0}

## Resources per phase and node

| Phase | Node | mean process CPU | mean host CPU | max heap MB | net rx MB/s | net tx MB/s | docs MB | index MB |
|---|---|---|---|---|---|---|---|---|
| setup | local-w1 | 0.01 | 0.12 | 14 | 0.0 | 0.0 | 0.0 | 0.0 |
| setup | coordinator | 0.01 | 0.16 | 17 | 0.0 | 0.0 | 0.0 | 0.0 |
| setup | gateway | 0.01 | 0.25 | 28 | 0.0 | 0.0 | 0.0 | 0.0 |
| pipeline | local-w1 | 0.33 | 0.69 | 157 | 0.02 | 0.08 | 134.9 | 27.09 |
| pipeline | coordinator | 0.05 | 0.77 | 53 | 0.01 | 0.05 | 0.0 | 0.0 |
| pipeline | gateway | 0.01 | 0.73 | 28 | 0.01 | 0.06 | 0.0 | 0.0 |
| search-c4-r1 | local-w1 | 0.17 | 0.73 | 260 | 0.02 | 0.08 | 134.9 | 32.06 |
| search-c4-r1 | coordinator | 0.01 | 0.72 | 71 | 0.02 | 0.07 | 0.0 | 0.0 |
| search-c4-r1 | gateway | 0.18 | 0.73 | 141 | 0.03 | 0.08 | 0.0 | 0.0 |
| search-c4-r2 | local-w1 | 0.12 | 0.58 | 261 | 0.02 | 0.08 | 134.9 | 32.06 |
| search-c4-r2 | coordinator | 0.01 | 0.57 | 85 | 0.02 | 0.06 | 0.0 | 0.0 |
| search-c4-r2 | gateway | 0.12 | 0.58 | 141 | 0.02 | 0.07 | 0.0 | 0.0 |
| search-c4-r3 | local-w1 | 0.13 | 0.54 | 228 | 0.03 | 0.54 | 134.9 | 32.06 |
| search-c4-r3 | coordinator | 0.01 | 0.55 | 99 | 0.03 | 0.54 | 0.0 | 0.0 |
| search-c4-r3 | gateway | 0.11 | 0.55 | 145 | 0.03 | 0.53 | 0.0 | 0.0 |
| search-c16-r1 | local-w1 | 0.28 | 0.9 | 253 | 0.0 | 0.05 | 134.9 | 32.06 |
| search-c16-r1 | coordinator | 0.01 | 0.93 | 113 | 0.0 | 0.05 | 0.0 | 0.0 |
| search-c16-r1 | gateway | 0.28 | 0.94 | 141 | 0.0 | 0.05 | 0.0 | 0.0 |
| search-c16-r2 | local-w1 | 0.29 | 0.99 | 264 | 0.01 | 0.04 | 134.9 | 32.06 |
| search-c16-r2 | coordinator | 0.01 | 0.98 | 127 | 0.01 | 0.04 | 0.0 | 0.0 |
| search-c16-r2 | gateway | 0.27 | 0.98 | 153 | 0.01 | 0.04 | 0.0 | 0.0 |
| search-c16-r3 | local-w1 | 0.28 | 0.98 | 271 | 0.0 | 0.04 | 134.9 | 32.06 |
| search-c16-r3 | coordinator | 0.01 | 0.98 | 139 | 0.0 | 0.03 | 0.0 | 0.0 |
| search-c16-r3 | gateway | 0.27 | 0.99 | 151 | 0.0 | 0.03 | 0.0 | 0.0 |
| mixed | local-w1 | 0.36 | 0.99 | 334 | 0.02 | 0.57 | 234.79 | 41.26 |
| mixed | coordinator | 0.02 | 0.99 | 147 | 0.02 | 0.57 | 0.0 | 0.0 |
| mixed | gateway | 0.2 | 0.99 | 146 | 0.02 | 0.57 | 0.0 | 0.0 |
| freshness | local-w1 | 0.12 | 0.42 | 244 | 0.03 | 0.09 | 234.79 | 41.27 |
| freshness | coordinator | 0.01 | 0.2 | 39 | 0.03 | 0.09 | 0.0 | 0.0 |
| freshness | gateway | 0.05 | 0.31 | 33 | 0.03 | 0.09 | 0.0 | 0.0 |
| end | local-w1 | 0.01 | 0.11 | 247 | 0.0 | 0.0 | 234.79 | 41.27 |
| end | coordinator | 0.01 | 0.15 | 39 | 0.0 | 0.0 | 0.0 | 0.0 |
| end | gateway | 0.01 | 0.22 | 33 | 0.0 | 0.0 | 0.0 | 0.0 |
