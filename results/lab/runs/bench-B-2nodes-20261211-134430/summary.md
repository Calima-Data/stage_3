# Benchmark bench-B-2nodes-20261211-134430

Design **B**, configuration `2nodes`: 2 physical host(s) with workers, 2 worker process(es).

## Pipeline

| Measure | Value |
|---|---|
| books | 300 |
| ingested | 300 |
| indexed | 300 |
| failed | 0 |
| ingestion_docs_per_s | 46.18 |
| ingestion_completion_s | 6.5 |
| indexing_docs_per_s | 45.66 |
| indexing_postings_per_s | 345958 |
| indexing_completion_s | 6.57 |
| end_to_end_s | 6.73 |

Replica catch-up after the last update: 34 ms. Equivalence with the reference: {all_equal=true, matching_per_backend={pc1=99/99, pc2=99/99}}.

## Search on an idle cluster (mean of repetitions, ± sd)

| Clients | qps | mean ms | p95 ms | max ms | errors | timeouts |
|---|---|---|---|---|---|---|
| 4 | 2853.9 ± 69.98 | 1.4 ± 0.04 | 1.83 ± 0.04 | 22.78 | 0 | 0 |
| 16 | 8781.45 ± 160.0 | 1.82 ± 0.03 | 2.29 ± 0.07 | 50.54 | 0 | 0 |

## Search while indexing

{clients=16, search_while_indexing={requests=17259, successful=17259, errors=0, timeouts=0, window_s=6.555, qps=2632.95, mean_ms=5.81, p50_ms=2.28, p95_ms=23.36, p99_ms=53.31, max_ms=287.84, served_by={pc1=8629, pc2=8630}}, indexing_under_search_load={books=200, ingested=200, indexed=200, failed=0, ingestion_completion_s=6.23, ingestion_docs_per_s=32.09, indexing_completion_s=6.35, indexing_docs_per_s=31.49, indexing_postings_per_s=243200, end_to_end_s=6.48, ingested_by={pc1=79, pc2=121}, indexed_by={pc1=84, pc2=116}}, duration_s=8.298, search_qps_change_vs_idle_pct=-70.02, search_p95_idle_ms=2.29}

## Index freshness

{max_ms=19.0, mean_submit_to_ack_ms=146.0, mean_ms=13.6, markers=5}

## Resources per phase and node

| Phase | Node | mean process CPU | mean host CPU | max heap MB | net rx MB/s | net tx MB/s | docs MB | index MB |
|---|---|---|---|---|---|---|---|---|
| setup | pc1 | 0.0 | 0.01 | 325 | 0.0 | 0.0 | 197.87 | 33.97 |
| setup | pc2 | 0.0 | 0.03 | 551 | 0.0 | 0.0 | 237.88 | 33.77 |
| setup | coordinator | 0.01 | 0.06 | 104 | 0.0 | 0.0 | 0.0 | 0.0 |
| setup | gateway | 0.01 | 0.06 | 112 | 0.0 | 0.0 | 0.0 | 0.0 |
| pipeline | pc1 | 0.43 | 0.61 | 625 | 256.71 | 163.96 | 30.62 | 33.97 |
| pipeline | pc2 | 0.22 | 0.32 | 585 | 253.55 | 173.03 | 142.18 | 33.77 |
| pipeline | coordinator | 0.01 | 0.09 | 142 | 1.88 | 173.71 | 0.0 | 0.0 |
| pipeline | gateway | 0.0 | 0.08 | 112 | 1.88 | 173.72 | 0.0 | 0.0 |
| search-c4-r1 | pc1 | 0.11 | 0.29 | 859 | 32.25 | 39.75 | 200.12 | 33.97 |
| search-c4-r1 | pc2 | 0.06 | 0.17 | 839 | -142.18 | -124.16 | 200.12 | 33.77 |
| search-c4-r1 | coordinator | 0.0 | 0.17 | 58 | 32.0 | 3.35 | 0.0 | 0.0 |
| search-c4-r1 | gateway | 0.06 | 0.17 | 178 | 32.0 | 3.35 | 0.0 | 0.0 |
| search-c4-r2 | pc1 | 0.1 | 0.23 | 869 | 19.23 | 33.73 | 200.12 | 33.97 |
| search-c4-r2 | pc2 | 0.05 | 0.1 | 853 | 14.7 | 39.33 | 200.12 | 33.77 |
| search-c4-r2 | coordinator | 0.0 | 0.17 | 96 | -141.09 | 3.49 | 0.0 | 0.0 |
| search-c4-r2 | gateway | 0.06 | 0.16 | 191 | -141.11 | 3.49 | 0.0 | 0.0 |
| search-c4-r3 | pc1 | 0.1 | 0.15 | 848 | -158.59 | 35.82 | 200.12 | 33.97 |
| search-c4-r3 | pc2 | 0.06 | 0.08 | 866 | 15.53 | 41.42 | 200.12 | 33.77 |
| search-c4-r3 | coordinator | 0.0 | 0.15 | 134 | 38.97 | 3.62 | 0.0 | 0.0 |
| search-c4-r3 | gateway | 0.07 | 0.15 | 183 | 38.97 | 3.62 | 0.0 | 0.0 |
| search-c16-r1 | pc1 | 0.22 | 0.29 | 856 | 60.29 | -71.81 | 200.12 | 33.97 |
| search-c16-r1 | pc2 | 0.14 | 0.19 | 840 | 45.55 | -54.58 | 200.12 | 33.77 |
| search-c16-r1 | coordinator | 0.01 | 0.52 | 150 | 118.08 | -167.99 | 0.0 | 0.0 |
| search-c16-r1 | gateway | 0.25 | 0.52 | 191 | 118.09 | -167.99 | 0.0 | 0.0 |
| search-c16-r2 | pc1 | 0.2 | 0.28 | 884 | 59.57 | -73.34 | 200.12 | 38.25 |
| search-c16-r2 | pc2 | 0.14 | 0.18 | 842 | 42.27 | -63.86 | 200.12 | 38.25 |
| search-c16-r2 | coordinator | 0.01 | 0.57 | 66 | -60.76 | 10.79 | 0.0 | 0.0 |
| search-c16-r2 | gateway | 0.26 | 0.56 | 193 | -60.91 | 10.78 | 0.0 | 0.0 |
| search-c16-r3 | pc1 | 0.2 | 0.28 | 877 | -110.57 | 110.8 | 200.12 | 38.25 |
| search-c16-r3 | pc2 | 0.14 | 0.19 | 834 | -128.6 | 116.52 | 200.12 | 38.25 |
| search-c16-r3 | coordinator | 0.01 | 0.59 | 106 | -58.46 | 10.35 | 0.0 | 0.0 |
| search-c16-r3 | gateway | 0.27 | 0.59 | 184 | -58.69 | 10.33 | 0.0 | 0.0 |
| mixed | pc1 | 0.54 | 0.75 | 949 | 225.74 | -435.72 | 337.51 | 50.71 |
| mixed | pc2 | 0.26 | 0.35 | 842 | 217.29 | -416.98 | 260.52 | 50.71 |
| mixed | coordinator | 0.01 | 0.31 | 144 | 54.08 | 113.31 | 0.0 | 0.0 |
| mixed | gateway | 0.12 | 0.32 | 179 | 54.45 | 113.34 | 0.0 | 0.0 |
| freshness | pc1 | 0.1 | 0.18 | 699 | 53.56 | 76.4 | 337.51 | 50.71 |
| freshness | pc2 | 0.05 | 0.08 | 767 | 50.94 | 120.36 | 338.73 | 50.71 |
| freshness | coordinator | 0.0 | 0.2 | 12 | 21.39 | 2.07 | 0.0 | 0.0 |
| freshness | gateway | 0.06 | 0.16 | 170 | 23.47 | 2.26 | 0.0 | 0.0 |
| end | pc1 | 0.01 | 0.05 | 711 | 0.0 | 0.0 | 338.73 | 50.71 |
| end | pc2 | 0.0 | 0.03 | 205 | 0.0 | 0.0 | 338.73 | 50.71 |
| end | coordinator | 0.01 | 0.03 | 16 | 0.24 | 0.12 | 0.0 | 0.0 |
| end | gateway | 0.0 | 0.02 | 170 | 0.24 | 0.12 | 0.0 | 0.0 |
