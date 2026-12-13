# Benchmark bench-B-1node-20261211-134734

Design **B**, configuration `1node`: 1 physical host(s) with workers, 1 worker process(es).

## Pipeline

| Measure | Value |
|---|---|
| books | 300 |
| ingested | 300 |
| indexed | 300 |
| failed | 0 |
| ingestion_docs_per_s | 35.24 |
| ingestion_completion_s | 8.51 |
| indexing_docs_per_s | 31.05 |
| indexing_postings_per_s | 235257 |
| indexing_completion_s | 9.66 |
| end_to_end_s | 9.82 |

Replica catch-up after the last update: 41 ms. Equivalence with the reference: {matching_per_backend={pc1=99/99}, all_equal=true}.

## Search on an idle cluster (mean of repetitions, ± sd)

| Clients | qps | mean ms | p95 ms | max ms | errors | timeouts |
|---|---|---|---|---|---|---|
| 4 | 3280.43 ± 114.9 | 1.21 ± 0.04 | 1.49 ± 0.04 | 27.33 | 0 | 0 |
| 16 | 10758.05 ± 76.57 | 1.49 ± 0.01 | 1.76 ± 0.02 | 61.27 | 0 | 0 |

## Search while indexing

{clients=16, search_while_indexing={requests=63200, successful=63200, errors=0, timeouts=0, window_s=9.852, qps=6414.94, mean_ms=2.46, p50_ms=1.58, p95_ms=7.89, p99_ms=17.59, max_ms=51.4, served_by={pc1=63200}}, indexing_under_search_load={books=200, ingested=200, indexed=200, failed=0, ingestion_completion_s=5.36, ingestion_docs_per_s=37.33, indexing_completion_s=9.5, indexing_docs_per_s=21.06, indexing_postings_per_s=162637, end_to_end_s=9.63, ingested_by={pc1=200}, indexed_by={pc1=200}}, duration_s=10.176, search_qps_change_vs_idle_pct=-40.37, search_p95_idle_ms=1.76}

## Index freshness

{mean_submit_to_ack_ms=330.2, max_ms=7.0, markers=5, mean_ms=5.2}

## Resources per phase and node

| Phase | Node | mean process CPU | mean host CPU | max heap MB | net rx MB/s | net tx MB/s | docs MB | index MB |
|---|---|---|---|---|---|---|---|---|
| setup | pc1 | 0.0 | 0.03 | 736 | 0.0 | 0.0 | 338.73 | 50.71 |
| setup | coordinator | 0.01 | 0.03 | 28 | 0.0 | 0.0 | 0.0 | 0.0 |
| setup | gateway | 0.0 | 0.06 | 172 | 0.0 | 0.0 | 0.0 | 0.0 |
| pipeline | pc1 | 0.33 | 0.53 | 848 | 135.33 | 1.38 | 153.24 | 50.71 |
| pipeline | coordinator | 0.01 | 0.08 | 80 | 1.34 | 117.81 | 0.0 | 0.0 |
| pipeline | gateway | 0.0 | 0.08 | 172 | 1.34 | 117.81 | 0.0 | 0.0 |
| search-c4-r1 | pc1 | 0.14 | 0.3 | 813 | 3.99 | 42.0 | 200.12 | 50.71 |
| search-c4-r1 | coordinator | 0.0 | 0.24 | 104 | 38.25 | 3.53 | 0.0 | 0.0 |
| search-c4-r1 | gateway | 0.09 | 0.24 | 194 | 38.22 | 3.53 | 0.0 | 0.0 |
| search-c4-r2 | pc1 | 0.14 | 0.32 | 847 | 4.46 | 46.63 | 200.12 | 50.71 |
| search-c4-r2 | coordinator | 0.0 | 0.24 | 128 | 43.51 | 4.01 | 0.0 | 0.0 |
| search-c4-r2 | gateway | 0.1 | 0.24 | 196 | 43.54 | 4.02 | 0.0 | 0.0 |
| search-c4-r3 | pc1 | 0.15 | 0.2 | 851 | 5.02 | 52.85 | 200.12 | 50.71 |
| search-c4-r3 | coordinator | 0.0 | 0.23 | 148 | -133.1 | 4.2 | 0.0 | 0.0 |
| search-c4-r3 | gateway | 0.1 | 0.23 | 192 | -133.1 | 4.2 | 0.0 | 0.0 |
| search-c16-r1 | pc1 | 0.41 | 0.53 | 855 | 15.46 | -14.85 | 200.12 | 50.71 |
| search-c16-r1 | coordinator | 0.01 | 0.63 | 32 | 140.54 | 12.83 | 0.0 | 0.0 |
| search-c16-r1 | gateway | 0.3 | 0.65 | 195 | 140.54 | 12.83 | 0.0 | 0.0 |
| search-c16-r2 | pc1 | 0.43 | 0.51 | 836 | -162.94 | -10.8 | 200.12 | 38.25 |
| search-c16-r2 | coordinator | 0.01 | 0.64 | 54 | -33.53 | 13.27 | 0.0 | 0.0 |
| search-c16-r2 | gateway | 0.3 | 0.64 | 199 | -33.62 | 13.26 | 0.0 | 0.0 |
| search-c16-r3 | pc1 | 0.42 | 0.51 | 856 | 16.36 | 2.18 | 200.12 | 38.25 |
| search-c16-r3 | coordinator | 0.01 | 0.63 | 78 | -33.09 | 12.64 | 0.0 | 0.0 |
| search-c16-r3 | gateway | 0.3 | 0.64 | 201 | -33.2 | 12.63 | 0.0 | 0.0 |
| mixed | pc1 | 0.68 | 0.87 | 910 | 109.61 | -358.29 | 338.73 | 48.01 |
| mixed | coordinator | 0.01 | 0.44 | 114 | 75.94 | -388.31 | 0.0 | 0.0 |
| mixed | gateway | 0.18 | 0.44 | 178 | 75.9 | -387.83 | 0.0 | 0.0 |
| freshness | pc1 | 0.15 | 0.22 | 425 | 2.54 | 26.53 | 338.73 | 50.71 |
| freshness | coordinator | 0.01 | 0.14 | 124 | 0.07 | 0.08 | 0.0 | 0.0 |
| freshness | gateway | 0.05 | 0.14 | 80 | 0.07 | 0.09 | 0.0 | 0.0 |
| end | pc1 | 0.01 | 0.04 | 435 | 0.94 | 0.14 | 338.73 | 50.71 |
| end | coordinator | 0.01 | 0.03 | 126 | 0.0 | 0.0 | 0.0 | 0.0 |
| end | gateway | 0.0 | 0.03 | 80 | 0.0 | 0.0 | 0.0 | 0.0 |
