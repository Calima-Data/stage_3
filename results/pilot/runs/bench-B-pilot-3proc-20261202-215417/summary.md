# Benchmark bench-B-pilot-3proc-20261202-215417

Design **B**, configuration `pilot-3proc`: 1 physical host(s) with workers, 3 worker process(es).

## Pipeline

| Measure | Value |
|---|---|
| books | 200 |
| ingested | 200 |
| indexed | 200 |
| failed | 0 |
| ingestion_docs_per_s | 17.03 |
| ingestion_completion_s | 11.75 |
| indexing_docs_per_s | 13.13 |
| indexing_postings_per_s | 98864 |
| indexing_completion_s | 15.23 |
| end_to_end_s | 15.52 |

Replica catch-up after the last update: 41 ms. Equivalence with the reference: {matching_per_backend={local-w1=99/99, local-w2=99/99, local-w3=99/99}, all_equal=true}.

## Search on an idle cluster (mean of repetitions, ± sd)

| Clients | qps | mean ms | p95 ms | max ms | errors | timeouts |
|---|---|---|---|---|---|---|
| 4 | 1638.02 ± 376.37 | 2.54 ± 0.67 | 3.93 ± 1.66 | 23.77 | 0 | 0 |
| 16 | 4180.42 ± 61.02 | 3.82 ± 0.06 | 5.77 ± 0.13 | 37.37 | 0 | 0 |

## Search while indexing

{clients=16, search_while_indexing={requests=3350, successful=3350, errors=0, timeouts=0, window_s=9.18, qps=364.92, mean_ms=37.5, p50_ms=10.46, p95_ms=172.38, p99_ms=378.38, max_ms=959.88, served_by={local-w1=1117, local-w2=1117, local-w3=1116}}, indexing_under_search_load={books=150, ingested=150, indexed=150, failed=0, ingestion_completion_s=5.3, ingestion_docs_per_s=28.31, indexing_completion_s=8.98, indexing_docs_per_s=16.71, indexing_postings_per_s=127076, end_to_end_s=9.16, ingested_by={local-w1=58, local-w3=47, local-w2=45}, indexed_by={local-w2=44, local-w3=55, local-w1=51}}, duration_s=10.428, search_qps_change_vs_idle_pct=-91.27, search_p95_idle_ms=5.77}

## Index freshness

{mean_ms=15.6, markers=5, max_ms=21.0, mean_submit_to_ack_ms=146.0}

## Resources per phase and node

| Phase | Node | mean process CPU | mean host CPU | max heap MB | net rx MB/s | net tx MB/s | docs MB | index MB |
|---|---|---|---|---|---|---|---|---|
| setup | local-w1 | 0.03 | 0.16 | 20 | 0.0 | 0.0 | 0.0 | 0.0 |
| setup | local-w2 | 0.01 | 0.12 | 18 | 0.0 | 0.0 | 0.0 | 0.0 |
| setup | local-w3 | 0.01 | 0.15 | 24 | 0.0 | 0.0 | 0.0 | 0.0 |
| setup | coordinator | 0.01 | 0.16 | 31 | 0.0 | 0.0 | 0.0 | 0.0 |
| setup | gateway | 0.01 | 0.17 | 27 | 0.0 | 0.0 | 0.0 | 0.0 |
| pipeline | local-w1 | 0.16 | 0.71 | 200 | 0.01 | 0.04 | 97.76 | 19.85 |
| pipeline | local-w2 | 0.23 | 0.94 | 228 | 0.01 | 0.04 | 71.27 | 15.04 |
| pipeline | local-w3 | 0.16 | 0.7 | 211 | 0.01 | 0.04 | 83.28 | 14.88 |
| pipeline | coordinator | 0.04 | 0.78 | 69 | 0.01 | 0.04 | 0.0 | 0.0 |
| pipeline | gateway | 0.01 | 0.94 | 29 | 0.01 | 0.03 | 0.0 | 0.0 |
| catch-up | local-w1 | 0.22 | 1.0 | 238 | 0.16 | 0.18 | 97.76 | 21.49 |
| catch-up | local-w2 | 0.21 | 0.96 | 243 | 0.16 | 0.18 | 88.76 | 20.61 |
| catch-up | local-w3 | 0.18 | 0.94 | 279 | 0.16 | 0.18 | 83.28 | 20.37 |
| catch-up | coordinator | 0.04 | 0.84 | 75 | 0.0 | 0.0 | 0.0 | 0.0 |
| catch-up | gateway | 0.01 | 0.89 | 29 | 0.0 | 0.0 | 0.0 | 0.0 |
| search-c4-r1 | local-w1 | 0.12 | 0.84 | 252 | 0.02 | 0.06 | 97.76 | 21.49 |
| search-c4-r1 | local-w2 | 0.12 | 0.67 | 231 | 0.02 | 0.06 | 88.76 | 21.33 |
| search-c4-r1 | local-w3 | 0.13 | 0.79 | 292 | 0.02 | 0.06 | 83.28 | 21.29 |
| search-c4-r1 | coordinator | 0.03 | 0.87 | 115 | 0.02 | 0.05 | 0.0 | 0.0 |
| search-c4-r1 | gateway | 0.17 | 0.87 | 135 | 0.02 | 0.05 | 0.0 | 0.0 |
| search-c4-r2 | local-w1 | 0.09 | 0.72 | 216 | 0.02 | 0.05 | 97.76 | 21.49 |
| search-c4-r2 | local-w2 | 0.1 | 0.74 | 243 | 0.02 | 0.05 | 88.76 | 21.33 |
| search-c4-r2 | local-w3 | 0.1 | 0.7 | 261 | 0.02 | 0.06 | 83.28 | 21.29 |
| search-c4-r2 | coordinator | 0.02 | 0.73 | 145 | 0.02 | 0.06 | 0.0 | 0.0 |
| search-c4-r2 | gateway | 0.1 | 0.73 | 137 | 0.02 | 0.06 | 0.0 | 0.0 |
| search-c4-r3 | local-w1 | 0.09 | 0.7 | 218 | 0.03 | 0.1 | 97.76 | 21.49 |
| search-c4-r3 | local-w2 | 0.09 | 0.66 | 237 | 0.03 | 0.1 | 88.76 | 21.33 |
| search-c4-r3 | local-w3 | 0.09 | 0.67 | 274 | 0.03 | 0.1 | 83.28 | 21.29 |
| search-c4-r3 | coordinator | 0.01 | 0.66 | 64 | 0.03 | 0.1 | 0.0 | 0.0 |
| search-c4-r3 | gateway | 0.1 | 0.67 | 131 | 0.03 | 0.11 | 0.0 | 0.0 |
| search-c16-r1 | local-w1 | 0.13 | 0.94 | 231 | 0.01 | 0.08 | 97.76 | 21.49 |
| search-c16-r1 | local-w2 | 0.14 | 0.95 | 197 | 0.01 | 0.08 | 88.76 | 21.33 |
| search-c16-r1 | local-w3 | 0.13 | 0.94 | 286 | 0.01 | 0.09 | 83.28 | 21.29 |
| search-c16-r1 | coordinator | 0.02 | 0.94 | 104 | 0.01 | 0.09 | 0.0 | 0.0 |
| search-c16-r1 | gateway | 0.19 | 0.97 | 84 | 0.01 | 0.09 | 0.0 | 0.0 |
| search-c16-r2 | local-w1 | 0.15 | 0.99 | 215 | 0.01 | 0.09 | 97.76 | 21.49 |
| search-c16-r2 | local-w2 | 0.15 | 1.0 | 200 | 0.0 | 0.08 | 88.76 | 21.33 |
| search-c16-r2 | local-w3 | 0.14 | 1.0 | 285 | 0.01 | 0.09 | 83.28 | 21.29 |
| search-c16-r2 | coordinator | 0.01 | 0.99 | 142 | 0.01 | 0.09 | 0.0 | 0.0 |
| search-c16-r2 | gateway | 0.19 | 1.0 | 38 | 0.01 | 0.09 | 0.0 | 0.0 |
| search-c16-r3 | local-w1 | 0.15 | 1.0 | 226 | 0.01 | 0.09 | 97.76 | 21.49 |
| search-c16-r3 | local-w2 | 0.15 | 1.0 | 208 | 0.01 | 0.09 | 88.76 | 21.33 |
| search-c16-r3 | local-w3 | 0.14 | 1.0 | 276 | 0.01 | 0.1 | 83.28 | 21.29 |
| search-c16-r3 | coordinator | 0.01 | 1.0 | 144 | 0.01 | 0.09 | 0.0 | 0.0 |
| search-c16-r3 | gateway | 0.19 | 1.0 | 151 | 0.01 | 0.09 | 0.0 | 0.0 |
| mixed | local-w1 | 0.18 | 0.99 | 315 | 0.05 | 1.04 | 169.56 | 26.37 |
| mixed | local-w2 | 0.16 | 1.0 | 423 | 0.04 | 1.03 | 142.39 | 26.69 |
| mixed | local-w3 | 0.17 | 0.98 | 367 | 0.05 | 1.04 | 144.49 | 26.13 |
| mixed | coordinator | 0.02 | 0.99 | 78 | 0.04 | 1.01 | 0.0 | 0.0 |
| mixed | gateway | 0.07 | 0.99 | 126 | 0.04 | 1.01 | 0.0 | 0.0 |
| freshness | local-w1 | 0.12 | 0.8 | 336 | 0.03 | 0.13 | 169.56 | 27.65 |
| freshness | local-w2 | 0.1 | 0.33 | 432 | 0.02 | 0.1 | 155.53 | 27.47 |
| freshness | local-w3 | 0.13 | 0.85 | 324 | 0.02 | 0.1 | 144.49 | 27.41 |
| freshness | coordinator | 0.01 | 0.62 | 90 | 0.01 | 0.11 | 0.0 | 0.0 |
| freshness | gateway | 0.04 | 0.66 | 127 | 0.01 | 0.11 | 0.0 | 0.0 |
| end | local-w1 | 0.03 | 0.31 | 347 | 0.0 | 0.0 | 169.56 | 27.65 |
| end | local-w2 | 0.02 | 0.41 | 246 | 0.0 | 0.0 | 155.53 | 27.47 |
| end | local-w3 | 0.03 | 0.34 | 335 | 0.0 | 0.0 | 144.49 | 27.41 |
| end | coordinator | 0.01 | 0.27 | 92 | 0.02 | 0.25 | 0.0 | 0.0 |
| end | gateway | 0.01 | 0.28 | 127 | 0.02 | 0.25 | 0.0 | 0.0 |
