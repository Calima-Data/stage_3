# Benchmark bench-A-pilot-3proc-20261202-213912

Design **A**, configuration `pilot-3proc`: 1 physical host(s) with workers, 3 worker process(es).

## Pipeline

| Measure | Value |
|---|---|
| books | 200 |
| ingested | 200 |
| indexed | 200 |
| failed | 0 |
| ingestion_docs_per_s | 29.94 |
| ingestion_completion_s | 6.68 |
| indexing_docs_per_s | 27.17 |
| indexing_postings_per_s | 204564 |
| indexing_completion_s | 7.36 |
| end_to_end_s | 7.57 |

Replica catch-up after the last update: 12649 ms. Equivalence with the reference: {matching_per_backend={local-w1=99/99, local-w2=99/99, local-w3=99/99}, all_equal=true}.

## Search on an idle cluster (mean of repetitions, ± sd)

| Clients | qps | mean ms | p95 ms | max ms | errors | timeouts |
|---|---|---|---|---|---|---|
| 4 | 1443.8 ± 369.72 | 2.91 ± 0.87 | 4.38 ± 1.77 | 25.21 | 0 | 0 |
| 16 | 3184.4 ± 53.47 | 5.02 ± 0.09 | 7.78 ± 0.21 | 79.22 | 0 | 0 |

## Search while indexing

{clients=16, search_while_indexing={requests=6565, successful=6565, errors=0, timeouts=0, window_s=6.204, qps=1058.19, mean_ms=14.1, p50_ms=8.72, p95_ms=43.36, p99_ms=92.43, max_ms=299.45, served_by={local-w3=2189, local-w1=2188, local-w2=2188}}, indexing_under_search_load={books=150, ingested=150, indexed=150, failed=0, ingestion_completion_s=4.53, ingestion_docs_per_s=33.11, indexing_completion_s=5.97, indexing_docs_per_s=25.11, indexing_postings_per_s=191028, end_to_end_s=6.09, ingested_by={local-w1=52, local-w2=50, local-w3=48}, indexed_by={local-w3=56, local-w1=50, local-w2=44}}, duration_s=8.184, search_qps_change_vs_idle_pct=-66.77, search_p95_idle_ms=7.78}

## Index freshness

{mean_ms=148.4, markers=5, max_ms=167.0, mean_submit_to_ack_ms=207.6}

## Resources per phase and node

| Phase | Node | mean process CPU | mean host CPU | max heap MB | net rx MB/s | net tx MB/s | docs MB | index MB |
|---|---|---|---|---|---|---|---|---|
| setup | local-w1 | 0.02 | 0.19 | 18 | 0.0 | 0.0 | 0.0 | 0.02 |
| setup | local-w2 | 0.02 | 0.2 | 17 | 0.0 | 0.0 | 0.0 | 0.02 |
| setup | local-w3 | 0.01 | 0.13 | 16 | 0.0 | 0.0 | 0.0 | 0.02 |
| setup | coordinator | 0.01 | 0.13 | 41 | 0.0 | 0.0 | 0.0 | 0.0 |
| setup | gateway | 0.01 | 0.28 | 27 | 0.0 | 0.0 | 0.0 | 0.0 |
| pipeline | local-w1 | 0.18 | 0.82 | 181 | 0.02 | 0.03 | 22.62 | 5.98 |
| pipeline | local-w2 | 0.09 | 0.51 | 142 | 0.02 | 0.04 | 46.88 | 7.07 |
| pipeline | local-w3 | 0.15 | 0.75 | 117 | 0.02 | 0.03 | 2.36 | 4.84 |
| pipeline | coordinator | 0.05 | 0.81 | 159 | 0.02 | 0.05 | 0.0 | 0.0 |
| pipeline | gateway | 0.01 | 0.67 | 27 | 0.02 | 0.03 | 0.0 | 0.0 |
| catch-up | local-w1 | 0.1 | 0.53 | 139 | 0.02 | 0.04 | 94.93 | 48.36 |
| catch-up | local-w2 | 0.09 | 0.53 | 236 | 0.02 | 0.05 | 94.16 | 33.4 |
| catch-up | local-w3 | 0.1 | 0.53 | 267 | 0.02 | 0.04 | 80.71 | 38.76 |
| catch-up | coordinator | 0.02 | 0.49 | 227 | 0.02 | 0.04 | 0.0 | 0.0 |
| catch-up | gateway | 0.01 | 0.48 | 27 | 0.02 | 0.05 | 0.0 | 0.0 |
| search-c4-r1 | local-w1 | 0.1 | 0.77 | 98 | 0.02 | 0.05 | 94.93 | 54.1 |
| search-c4-r1 | local-w2 | 0.1 | 0.75 | 231 | 0.02 | 0.05 | 94.16 | 54.1 |
| search-c4-r1 | local-w3 | 0.1 | 0.76 | 230 | 0.02 | 0.05 | 80.71 | 54.1 |
| search-c4-r1 | coordinator | 0.02 | 0.8 | 128 | 0.02 | 0.05 | 0.0 | 0.0 |
| search-c4-r1 | gateway | 0.16 | 0.78 | 145 | 0.02 | 0.05 | 0.0 | 0.0 |
| search-c4-r2 | local-w1 | 0.09 | 0.63 | 95 | 0.0 | 0.04 | 94.93 | 54.1 |
| search-c4-r2 | local-w2 | 0.09 | 0.63 | 224 | 0.0 | 0.04 | 94.16 | 54.1 |
| search-c4-r2 | local-w3 | 0.09 | 0.63 | 225 | 0.0 | 0.04 | 80.71 | 54.1 |
| search-c4-r2 | coordinator | 0.02 | 0.63 | 172 | 0.0 | 0.04 | 0.0 | 0.0 |
| search-c4-r2 | gateway | 0.09 | 0.62 | 147 | 0.0 | 0.04 | 0.0 | 0.0 |
| search-c4-r3 | local-w1 | 0.08 | 0.54 | 96 | 0.01 | 0.04 | 94.93 | 54.1 |
| search-c4-r3 | local-w2 | 0.08 | 0.53 | 231 | 0.01 | 0.04 | 94.16 | 54.1 |
| search-c4-r3 | local-w3 | 0.08 | 0.53 | 236 | 0.01 | 0.04 | 80.71 | 54.1 |
| search-c4-r3 | coordinator | 0.01 | 0.52 | 178 | 0.01 | 0.04 | 0.0 | 0.0 |
| search-c4-r3 | gateway | 0.08 | 0.53 | 146 | 0.01 | 0.04 | 0.0 | 0.0 |
| search-c16-r1 | local-w1 | 0.15 | 0.93 | 96 | 0.0 | 0.03 | 94.93 | 54.1 |
| search-c16-r1 | local-w2 | 0.16 | 0.94 | 233 | 0.0 | 0.03 | 94.16 | 54.1 |
| search-c16-r1 | local-w3 | 0.15 | 0.93 | 233 | 0.0 | 0.03 | 80.71 | 54.1 |
| search-c16-r1 | coordinator | 0.01 | 0.95 | 86 | 0.0 | 0.04 | 0.0 | 0.0 |
| search-c16-r1 | gateway | 0.15 | 0.95 | 144 | 0.0 | 0.03 | 0.0 | 0.0 |
| search-c16-r2 | local-w1 | 0.17 | 1.0 | 92 | 0.0 | 0.04 | 94.93 | 54.1 |
| search-c16-r2 | local-w2 | 0.16 | 1.0 | 224 | 0.0 | 0.04 | 94.16 | 54.1 |
| search-c16-r2 | local-w3 | 0.17 | 1.0 | 219 | 0.0 | 0.04 | 80.71 | 54.1 |
| search-c16-r2 | coordinator | 0.02 | 1.0 | 132 | 0.0 | 0.04 | 0.0 | 0.0 |
| search-c16-r2 | gateway | 0.15 | 0.99 | 150 | 0.0 | 0.04 | 0.0 | 0.0 |
| search-c16-r3 | local-w1 | 0.17 | 0.99 | 96 | 0.0 | 0.04 | 94.93 | 54.1 |
| search-c16-r3 | local-w2 | 0.17 | 0.99 | 224 | 0.0 | 0.04 | 94.16 | 54.1 |
| search-c16-r3 | local-w3 | 0.17 | 1.0 | 236 | 0.0 | 0.04 | 80.71 | 54.1 |
| search-c16-r3 | coordinator | 0.01 | 0.99 | 144 | 0.0 | 0.04 | 0.0 | 0.0 |
| search-c16-r3 | gateway | 0.15 | 0.99 | 146 | 0.0 | 0.04 | 0.0 | 0.0 |
| mixed | local-w1 | 0.19 | 0.99 | 161 | 0.01 | 0.04 | 166.3 | 54.1 |
| mixed | local-w2 | 0.17 | 0.99 | 204 | 0.01 | 0.04 | 156.62 | 54.6 |
| mixed | local-w3 | 0.17 | 0.99 | 254 | 0.01 | 0.04 | 146.66 | 73.19 |
| mixed | coordinator | 0.02 | 0.99 | 178 | 0.01 | 0.04 | 0.0 | 0.0 |
| mixed | gateway | 0.11 | 0.98 | 126 | 0.01 | 0.03 | 0.0 | 0.0 |
| freshness | local-w1 | 0.07 | 0.42 | 240 | 0.01 | 0.04 | 166.3 | 96.16 |
| freshness | local-w2 | 0.06 | 0.42 | 195 | 0.01 | 0.04 | 156.62 | 96.15 |
| freshness | local-w3 | 0.07 | 0.42 | 99 | 0.01 | 0.04 | 146.66 | 110.61 |
| freshness | coordinator | 0.01 | 0.38 | 218 | 0.02 | 0.04 | 0.0 | 0.0 |
| freshness | gateway | 0.01 | 0.39 | 61 | 0.01 | 0.04 | 0.0 | 0.0 |
| end | local-w1 | 0.01 | 0.16 | 243 | 0.0 | 0.0 | 166.3 | 96.16 |
| end | local-w2 | 0.01 | 0.18 | 107 | 0.0 | 0.0 | 156.63 | 96.15 |
| end | local-w3 | 0.01 | 0.18 | 25 | 0.64 | 0.11 | 146.66 | 110.61 |
| end | coordinator | 0.01 | 0.17 | 222 | 0.52 | 0.08 | 0.0 | 0.0 |
| end | gateway | 0.01 | 0.17 | 61 | 0.63 | 0.09 | 0.0 | 0.0 |
