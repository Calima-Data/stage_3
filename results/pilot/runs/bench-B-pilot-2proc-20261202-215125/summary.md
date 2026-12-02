# Benchmark bench-B-pilot-2proc-20261202-215125

Design **B**, configuration `pilot-2proc`: 1 physical host(s) with workers, 2 worker process(es).

## Pipeline

| Measure | Value |
|---|---|
| books | 200 |
| ingested | 200 |
| indexed | 200 |
| failed | 0 |
| ingestion_docs_per_s | 19.22 |
| ingestion_completion_s | 10.4 |
| indexing_docs_per_s | 15.84 |
| indexing_postings_per_s | 119259 |
| indexing_completion_s | 12.63 |
| end_to_end_s | 12.88 |

Replica catch-up after the last update: 37 ms. Equivalence with the reference: {all_equal=true, matching_per_backend={local-w1=99/99, local-w2=99/99}}.

## Search on an idle cluster (mean of repetitions, ± sd)

| Clients | qps | mean ms | p95 ms | max ms | errors | timeouts |
|---|---|---|---|---|---|---|
| 4 | 1969.02 ± 416.36 | 2.09 ± 0.5 | 3.26 ± 1.26 | 20.94 | 0 | 0 |
| 16 | 5096.49 ± 18.25 | 3.14 ± 0.01 | 4.67 ± 0.04 | 33.17 | 0 | 0 |

## Search while indexing

{clients=16, search_while_indexing={requests=11429, successful=11429, errors=0, timeouts=0, window_s=9.938, qps=1150.03, mean_ms=12.99, p50_ms=4.98, p95_ms=50.64, p99_ms=124.37, max_ms=584.98, served_by={local-w2=5715, local-w1=5714}}, indexing_under_search_load={books=150, ingested=150, indexed=150, failed=0, ingestion_completion_s=6.21, ingestion_docs_per_s=24.14, indexing_completion_s=9.65, indexing_docs_per_s=15.55, indexing_postings_per_s=118289, end_to_end_s=9.74, ingested_by={local-w1=80, local-w2=70}, indexed_by={local-w1=81, local-w2=69}}, duration_s=10.225, search_qps_change_vs_idle_pct=-77.43, search_p95_idle_ms=4.67}

## Index freshness

{mean_submit_to_ack_ms=308.4, mean_ms=9.4, markers=5, max_ms=11.0}

## Resources per phase and node

| Phase | Node | mean process CPU | mean host CPU | max heap MB | net rx MB/s | net tx MB/s | docs MB | index MB |
|---|---|---|---|---|---|---|---|---|
| setup | local-w1 | 0.02 | 0.16 | 20 | 0.0 | 0.0 | 0.0 | 0.0 |
| setup | local-w2 | 0.02 | 0.17 | 23 | 0.0 | 0.0 | 0.0 | 0.0 |
| setup | coordinator | 0.01 | 0.16 | 25 | 0.0 | 0.0 | 0.0 | 0.0 |
| setup | gateway | 0.01 | 0.16 | 27 | 0.0 | 0.0 | 0.0 | 0.0 |
| pipeline | local-w1 | 0.3 | 0.87 | 268 | 0.0 | 0.03 | 128.47 | 28.76 |
| pipeline | local-w2 | 0.3 | 0.86 | 297 | 0.0 | 0.03 | 66.35 | 28.18 |
| pipeline | coordinator | 0.03 | 0.94 | 59 | 0.0 | 0.04 | 0.0 | 0.0 |
| pipeline | gateway | 0.01 | 0.9 | 27 | 0.0 | 0.03 | 0.0 | 0.0 |
| catch-up | coordinator | 0.05 | 0.92 | 63 | 0.0 | 0.0 | 0.0 | 0.0 |
| catch-up | gateway | 0.01 | 0.83 | 27 | 0.0 | 0.0 | 0.0 | 0.0 |
| search-c4-r1 | local-w1 | 0.14 | 0.81 | 282 | 0.02 | 0.04 | 134.9 | 32.06 |
| search-c4-r1 | local-w2 | 0.15 | 0.8 | 292 | 0.02 | 0.04 | 134.9 | 32.06 |
| search-c4-r1 | coordinator | 0.02 | 0.81 | 91 | 0.02 | 0.04 | 0.0 | 0.0 |
| search-c4-r1 | gateway | 0.17 | 0.82 | 143 | 0.02 | 0.04 | 0.0 | 0.0 |
| search-c4-r2 | local-w1 | 0.1 | 0.6 | 292 | 0.05 | 0.05 | 134.9 | 32.06 |
| search-c4-r2 | local-w2 | 0.11 | 0.6 | 309 | 0.05 | 0.05 | 134.9 | 32.06 |
| search-c4-r2 | coordinator | 0.01 | 0.59 | 119 | 0.05 | 0.05 | 0.0 | 0.0 |
| search-c4-r2 | gateway | 0.1 | 0.6 | 145 | 0.05 | 0.05 | 0.0 | 0.0 |
| search-c4-r3 | local-w1 | 0.1 | 0.54 | 305 | 0.02 | 0.05 | 134.9 | 32.06 |
| search-c4-r3 | local-w2 | 0.1 | 0.57 | 314 | 0.02 | 0.05 | 134.9 | 32.06 |
| search-c4-r3 | coordinator | 0.02 | 0.58 | 145 | 0.02 | 0.05 | 0.0 | 0.0 |
| search-c4-r3 | gateway | 0.1 | 0.58 | 145 | 0.02 | 0.05 | 0.0 | 0.0 |
| search-c16-r1 | local-w1 | 0.18 | 0.94 | 296 | 0.01 | 0.04 | 134.9 | 32.06 |
| search-c16-r1 | local-w2 | 0.18 | 0.92 | 311 | 0.01 | 0.04 | 134.9 | 32.06 |
| search-c16-r1 | coordinator | 0.02 | 0.96 | 37 | 0.01 | 0.04 | 0.0 | 0.0 |
| search-c16-r1 | gateway | 0.21 | 0.96 | 146 | 0.01 | 0.04 | 0.0 | 0.0 |
| search-c16-r2 | local-w1 | 0.19 | 0.99 | 291 | 0.0 | 0.03 | 134.9 | 32.06 |
| search-c16-r2 | local-w2 | 0.2 | 0.99 | 314 | 0.0 | 0.03 | 134.9 | 32.06 |
| search-c16-r2 | coordinator | 0.02 | 0.99 | 63 | 0.0 | 0.03 | 0.0 | 0.0 |
| search-c16-r2 | gateway | 0.22 | 0.99 | 145 | 0.0 | 0.04 | 0.0 | 0.0 |
| search-c16-r3 | local-w1 | 0.19 | 0.99 | 298 | 0.01 | 0.04 | 134.9 | 32.06 |
| search-c16-r3 | local-w2 | 0.21 | 1.0 | 300 | 0.0 | 0.04 | 134.9 | 32.06 |
| search-c16-r3 | coordinator | 0.02 | 0.99 | 89 | 0.0 | 0.04 | 0.0 | 0.0 |
| search-c16-r3 | gateway | 0.21 | 1.0 | 143 | 0.0 | 0.04 | 0.0 | 0.0 |
| mixed | local-w1 | 0.24 | 0.99 | 429 | 0.04 | 0.99 | 228.93 | 39.67 |
| mixed | local-w2 | 0.24 | 0.99 | 591 | 0.04 | 0.99 | 187.88 | 39.2 |
| mixed | coordinator | 0.03 | 0.98 | 117 | 0.01 | 0.04 | 0.0 | 0.0 |
| mixed | gateway | 0.09 | 0.99 | 134 | 0.04 | 0.99 | 0.0 | 0.0 |
| freshness | local-w1 | 0.1 | 0.53 | 414 | 0.01 | 0.02 | 234.79 | 41.27 |
| freshness | local-w2 | 0.14 | 0.57 | 393 | 0.01 | 0.02 | 234.79 | 41.27 |
| freshness | coordinator | 0.01 | 0.51 | 127 | 0.01 | 0.02 | 0.0 | 0.0 |
| freshness | gateway | 0.04 | 0.37 | 19 | 0.01 | 0.02 | 0.0 | 0.0 |
| end | local-w1 | 0.02 | 0.17 | 418 | 0.0 | 0.0 | 234.79 | 41.27 |
| end | local-w2 | 0.02 | 0.18 | 402 | 0.0 | 0.0 | 234.79 | 41.27 |
| end | coordinator | 0.01 | 0.2 | 131 | 0.0 | 0.0 | 0.0 | 0.0 |
| end | gateway | 0.01 | 0.18 | 19 | 0.0 | 0.0 | 0.0 | 0.0 |
