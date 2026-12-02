# Benchmark bench-A-pilot-1proc-20261202-213255

Design **A**, configuration `pilot-1proc`: 1 physical host(s) with workers, 1 worker process(es).

## Pipeline

| Measure | Value |
|---|---|
| books | 200 |
| ingested | 200 |
| indexed | 200 |
| failed | 0 |
| ingestion_docs_per_s | 41.43 |
| ingestion_completion_s | 4.83 |
| indexing_docs_per_s | 30.13 |
| indexing_postings_per_s | 226876 |
| indexing_completion_s | 6.64 |
| end_to_end_s | 6.97 |

Replica catch-up after the last update: 6683 ms. Equivalence with the reference: {all_equal=true, matching_per_backend={local-w1=99/99}}.

## Search on an idle cluster (mean of repetitions, ± sd)

| Clients | qps | mean ms | p95 ms | max ms | errors | timeouts |
|---|---|---|---|---|---|---|
| 4 | 1711.91 ± 240.2 | 2.36 ± 0.36 | 3.52 ± 0.91 | 36.63 | 0 | 0 |
| 16 | 3458.05 ± 104.86 | 4.63 ± 0.14 | 7.11 ± 0.32 | 45.43 | 0 | 0 |

## Search while indexing

{clients=16, search_while_indexing={requests=26410, successful=26410, errors=0, timeouts=0, window_s=11.475, qps=2301.53, mean_ms=6.74, p50_ms=5.84, p95_ms=12.58, p99_ms=20.06, max_ms=111.28, served_by={local-w1=26410}}, indexing_under_search_load={books=150, ingested=150, indexed=150, failed=0, ingestion_completion_s=5.21, ingestion_docs_per_s=28.79, indexing_completion_s=11.08, indexing_docs_per_s=13.54, indexing_postings_per_s=102989, end_to_end_s=11.36, ingested_by={local-w1=150}, indexed_by={local-w1=150}}, duration_s=12.133, search_qps_change_vs_idle_pct=-33.44, search_p95_idle_ms=7.11}

## Index freshness

{markers=5, max_ms=174.0, mean_submit_to_ack_ms=186.4, mean_ms=133.8}

## Resources per phase and node

| Phase | Node | mean process CPU | mean host CPU | max heap MB | net rx MB/s | net tx MB/s | docs MB | index MB |
|---|---|---|---|---|---|---|---|---|
| setup | local-w1 | 0.02 | 0.4 | 17 | 0.0 | 0.0 | 0.0 | 0.02 |
| setup | coordinator | 0.02 | 0.47 | 21 | 0.0 | 0.0 | 0.0 | 0.0 |
| pipeline | gateway | 0.01 | 0.68 | 27 | 0.11 | 0.06 | 0.0 | 0.0 |
| pipeline | local-w1 | 0.26 | 0.69 | 188 | 0.03 | 0.04 | 134.9 | 14.37 |
| pipeline | coordinator | 0.05 | 0.7 | 133 | 0.04 | 0.05 | 0.0 | 0.0 |
| catch-up | local-w1 | 0.06 | 0.28 | 212 | 0.04 | 0.1 | 134.9 | 53.92 |
| catch-up | coordinator | 0.01 | 0.26 | 97 | 0.04 | 0.1 | 0.0 | 0.0 |
| catch-up | gateway | 0.01 | 0.28 | 29 | 0.04 | 0.1 | 0.0 | 0.0 |
| search-c4-r1 | local-w1 | 0.18 | 0.67 | 215 | 0.04 | 0.05 | 134.9 | 53.92 |
| search-c4-r1 | coordinator | 0.02 | 0.69 | 113 | 0.04 | 0.05 | 0.0 | 0.0 |
| search-c4-r1 | gateway | 0.16 | 0.7 | 143 | 0.04 | 0.05 | 0.0 | 0.0 |
| search-c4-r2 | local-w1 | 0.18 | 0.52 | 207 | 0.02 | 0.06 | 134.9 | 53.92 |
| search-c4-r2 | coordinator | 0.01 | 0.53 | 127 | 0.02 | 0.06 | 0.0 | 0.0 |
| search-c4-r2 | gateway | 0.08 | 0.53 | 145 | 0.02 | 0.05 | 0.0 | 0.0 |
| search-c4-r3 | local-w1 | 0.18 | 0.47 | 198 | 0.01 | 0.05 | 134.9 | 53.92 |
| search-c4-r3 | coordinator | 0.01 | 0.47 | 143 | 0.02 | 0.06 | 0.0 | 0.0 |
| search-c4-r3 | gateway | 0.08 | 0.47 | 145 | 0.02 | 0.06 | 0.0 | 0.0 |
| search-c16-r1 | local-w1 | 0.42 | 0.92 | 216 | 0.02 | 0.06 | 134.9 | 53.92 |
| search-c16-r1 | coordinator | 0.01 | 0.96 | 159 | 0.02 | 0.05 | 0.0 | 0.0 |
| search-c16-r1 | gateway | 0.17 | 0.94 | 145 | 0.02 | 0.05 | 0.0 | 0.0 |
| search-c16-r2 | local-w1 | 0.46 | 1.0 | 214 | 0.03 | 0.08 | 134.9 | 53.92 |
| search-c16-r2 | coordinator | 0.01 | 1.0 | 173 | 0.08 | 0.09 | 0.0 | 0.0 |
| search-c16-r2 | gateway | 0.16 | 1.0 | 145 | 0.08 | 0.09 | 0.0 | 0.0 |
| search-c16-r3 | local-w1 | 0.46 | 1.0 | 210 | 0.03 | 0.05 | 134.9 | 53.92 |
| search-c16-r3 | coordinator | 0.01 | 0.99 | 27 | 0.03 | 0.06 | 0.0 | 0.0 |
| search-c16-r3 | gateway | 0.16 | 0.99 | 151 | 0.03 | 0.05 | 0.0 | 0.0 |
| mixed | local-w1 | 0.43 | 0.99 | 195 | 0.05 | 0.05 | 234.79 | 56.95 |
| mixed | coordinator | 0.03 | 0.99 | 143 | 0.06 | 0.07 | 0.0 | 0.0 |
| mixed | gateway | 0.13 | 0.99 | 142 | 0.05 | 0.06 | 0.0 | 0.0 |
| freshness | local-w1 | 0.1 | 0.31 | 146 | 0.04 | 0.06 | 234.79 | 96.13 |
| freshness | coordinator | 0.01 | 0.3 | 147 | 0.04 | 0.06 | 0.0 | 0.0 |
| freshness | gateway | 0.01 | 0.27 | 124 | 0.03 | 0.05 | 0.0 | 0.0 |
| end | local-w1 | 0.01 | 0.13 | 146 | 0.09 | 0.16 | 234.79 | 96.13 |
| end | coordinator | 0.01 | 0.14 | 69 | 0.09 | 0.16 | 0.0 | 0.0 |
| end | gateway | 0.01 | 0.13 | 126 | 0.13 | 0.19 | 0.0 | 0.0 |
