# Benchmark bench-A-pilot-2proc-20261202-213603

Design **A**, configuration `pilot-2proc`: 1 physical host(s) with workers, 2 worker process(es).

## Pipeline

| Measure | Value |
|---|---|
| books | 200 |
| ingested | 200 |
| indexed | 200 |
| failed | 0 |
| ingestion_docs_per_s | 29.6 |
| ingestion_completion_s | 6.76 |
| indexing_docs_per_s | 27.21 |
| indexing_postings_per_s | 204898 |
| indexing_completion_s | 7.35 |
| end_to_end_s | 7.68 |

Replica catch-up after the last update: 9817 ms. Equivalence with the reference: {all_equal=true, matching_per_backend={local-w1=99/99, local-w2=99/99}}.

## Search on an idle cluster (mean of repetitions, ± sd)

| Clients | qps | mean ms | p95 ms | max ms | errors | timeouts |
|---|---|---|---|---|---|---|
| 4 | 1470.85 ± 300.2 | 2.79 ± 0.61 | 4.23 ± 1.34 | 24.46 | 0 | 0 |
| 16 | 3252.65 ± 133.24 | 4.92 ± 0.2 | 7.73 ± 0.41 | 60.07 | 0 | 0 |

## Search while indexing

{clients=16, search_while_indexing={requests=12107, successful=12107, errors=0, timeouts=0, window_s=7.697, qps=1572.95, mean_ms=9.56, p50_ms=7.24, p95_ms=22.29, p99_ms=49.27, max_ms=418.4, served_by={local-w1=6053, local-w2=6054}}, indexing_under_search_load={books=150, ingested=150, indexed=150, failed=0, ingestion_completion_s=5.12, ingestion_docs_per_s=29.31, indexing_completion_s=7.26, indexing_docs_per_s=20.67, indexing_postings_per_s=157251, end_to_end_s=7.48, ingested_by={local-w2=72, local-w1=78}, indexed_by={local-w1=58, local-w2=92}}, duration_s=8.169, search_qps_change_vs_idle_pct=-51.64, search_p95_idle_ms=7.73}

## Index freshness

{mean_submit_to_ack_ms=166.0, max_ms=128.0, markers=5, mean_ms=97.0}

## Resources per phase and node

| Phase | Node | mean process CPU | mean host CPU | max heap MB | net rx MB/s | net tx MB/s | docs MB | index MB |
|---|---|---|---|---|---|---|---|---|
| setup | local-w1 | 0.01 | 0.29 | 17 | 0.0 | 0.0 | 0.0 | 0.02 |
| setup | local-w2 | 0.01 | 0.29 | 14 | 0.0 | 0.0 | 0.0 | 0.02 |
| setup | coordinator | 0.02 | 0.27 | 32 | 0.0 | 0.0 | 0.0 | 0.0 |
| setup | gateway | 0.01 | 0.3 | 29 | 0.0 | 0.0 | 0.0 | 0.0 |
| pipeline | local-w1 | 0.19 | 0.78 | 183 | 0.01 | 0.05 | 68.18 | 5.57 |
| pipeline | local-w2 | 0.2 | 0.78 | 159 | 0.02 | 0.07 | 2.56 | 9.64 |
| pipeline | coordinator | 0.06 | 0.78 | 144 | 0.01 | 0.04 | 0.0 | 0.0 |
| pipeline | gateway | 0.01 | 0.81 | 29 | 0.02 | 0.07 | 0.0 | 0.0 |
| catch-up | local-w1 | 0.1 | 0.48 | 335 | 0.02 | 0.05 | 134.9 | 39.31 |
| catch-up | local-w2 | 0.09 | 0.46 | 120 | 0.02 | 0.05 | 134.9 | 33.64 |
| catch-up | coordinator | 0.03 | 0.45 | 176 | 0.02 | 0.05 | 0.0 | 0.0 |
| catch-up | gateway | 0.01 | 0.44 | 31 | 0.02 | 0.05 | 0.0 | 0.0 |
| search-c4-r1 | local-w1 | 0.13 | 0.75 | 245 | 0.04 | 0.07 | 134.9 | 54.0 |
| search-c4-r1 | local-w2 | 0.13 | 0.75 | 128 | 0.04 | 0.07 | 134.9 | 54.0 |
| search-c4-r1 | coordinator | 0.02 | 0.77 | 204 | 0.04 | 0.07 | 0.0 | 0.0 |
| search-c4-r1 | gateway | 0.16 | 0.76 | 145 | 0.04 | 0.07 | 0.0 | 0.0 |
| search-c4-r2 | local-w1 | 0.1 | 0.52 | 299 | 0.02 | 0.04 | 134.9 | 54.0 |
| search-c4-r2 | local-w2 | 0.1 | 0.52 | 123 | 0.02 | 0.04 | 134.9 | 54.0 |
| search-c4-r2 | coordinator | 0.01 | 0.51 | 208 | 0.02 | 0.04 | 0.0 | 0.0 |
| search-c4-r2 | gateway | 0.08 | 0.51 | 143 | 0.02 | 0.04 | 0.0 | 0.0 |
| search-c4-r3 | local-w1 | 0.1 | 0.58 | 300 | 0.06 | 0.06 | 134.9 | 54.0 |
| search-c4-r3 | local-w2 | 0.1 | 0.6 | 126 | 0.06 | 0.06 | 134.9 | 54.0 |
| search-c4-r3 | coordinator | 0.01 | 0.59 | 66 | 0.06 | 0.06 | 0.0 | 0.0 |
| search-c4-r3 | gateway | 0.08 | 0.58 | 135 | 0.06 | 0.09 | 0.0 | 0.0 |
| search-c16-r1 | local-w1 | 0.2 | 0.91 | 274 | 0.02 | 0.06 | 134.9 | 54.0 |
| search-c16-r1 | local-w2 | 0.21 | 0.91 | 132 | 0.02 | 0.06 | 134.9 | 54.0 |
| search-c16-r1 | coordinator | 0.02 | 0.94 | 96 | 0.02 | 0.06 | 0.0 | 0.0 |
| search-c16-r1 | gateway | 0.15 | 0.95 | 148 | 0.02 | 0.06 | 0.0 | 0.0 |
| search-c16-r2 | local-w1 | 0.23 | 1.0 | 270 | 0.02 | 0.07 | 134.9 | 54.0 |
| search-c16-r2 | local-w2 | 0.24 | 1.0 | 136 | 0.03 | 0.07 | 134.9 | 54.0 |
| search-c16-r2 | coordinator | 0.01 | 1.0 | 124 | 0.02 | 0.07 | 0.0 | 0.0 |
| search-c16-r2 | gateway | 0.15 | 1.0 | 140 | 0.02 | 0.07 | 0.0 | 0.0 |
| search-c16-r3 | local-w1 | 0.24 | 1.0 | 296 | 0.02 | 0.07 | 134.9 | 54.0 |
| search-c16-r3 | local-w2 | 0.24 | 1.0 | 129 | 0.02 | 0.07 | 134.9 | 54.0 |
| search-c16-r3 | coordinator | 0.02 | 1.0 | 148 | 0.01 | 0.07 | 0.0 | 0.0 |
| search-c16-r3 | gateway | 0.16 | 1.0 | 148 | 0.02 | 0.08 | 0.0 | 0.0 |
| mixed | local-w1 | 0.23 | 0.99 | 178 | 0.03 | 0.05 | 161.24 | 54.46 |
| mixed | local-w2 | 0.24 | 0.99 | 183 | 0.03 | 0.05 | 181.98 | 54.0 |
| mixed | coordinator | 0.02 | 1.0 | 164 | 0.03 | 0.06 | 0.0 | 0.0 |
| mixed | gateway | 0.11 | 1.0 | 146 | 0.03 | 0.05 | 0.0 | 0.0 |
| freshness | local-w1 | 0.07 | 0.36 | 182 | 0.03 | 0.51 | 234.79 | 95.84 |
| freshness | local-w2 | 0.08 | 0.38 | 171 | 0.03 | 0.51 | 234.79 | 95.89 |
| freshness | coordinator | 0.01 | 0.35 | 112 | 0.03 | 0.51 | 0.0 | 0.0 |
| freshness | gateway | 0.01 | 0.33 | 96 | 0.03 | 0.51 | 0.0 | 0.0 |
| end | local-w1 | 0.02 | 0.17 | 85 | 0.0 | 0.0 | 234.79 | 95.84 |
| end | local-w2 | 0.01 | 0.15 | 61 | 0.0 | 0.0 | 234.79 | 95.89 |
| end | coordinator | 0.0 | 0.11 | 114 | 0.0 | 0.0 | 0.0 | 0.0 |
| end | gateway | 0.01 | 0.13 | 96 | 0.0 | 0.0 | 0.0 | 0.0 |
