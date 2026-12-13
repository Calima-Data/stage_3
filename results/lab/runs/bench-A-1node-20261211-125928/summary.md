# Benchmark bench-A-1node-20261211-125928

Design **A**, configuration `1node`: 1 physical host(s) with workers, 1 worker process(es).

## Pipeline

| Measure | Value |
|---|---|
| books | 300 |
| ingested | 300 |
| indexed | 300 |
| failed | 0 |
| ingestion_docs_per_s | 38.32 |
| ingestion_completion_s | 7.83 |
| indexing_docs_per_s | 36.11 |
| indexing_postings_per_s | 273660 |
| indexing_completion_s | 8.31 |
| end_to_end_s | 8.44 |

Replica catch-up after the last update: 9988 ms. Equivalence with the reference: {all_equal=true, matching_per_backend={pc1=99/99}}.

## Search on an idle cluster (mean of repetitions, ± sd)

| Clients | qps | mean ms | p95 ms | max ms | errors | timeouts |
|---|---|---|---|---|---|---|
| 4 | 1818.4 ± 17.93 | 2.19 ± 0.02 | 2.7 ± 0.04 | 18.26 | 0 | 0 |
| 16 | 5305.13 ± 51.7 | 3.01 ± 0.03 | 4.93 ± 0.2 | 46.38 | 0 | 0 |

## Search while indexing

{clients=16, search_while_indexing={requests=70290, successful=70290, errors=0, timeouts=0, window_s=16.926, qps=4152.78, mean_ms=3.8, p50_ms=2.86, p95_ms=8.83, p99_ms=18.98, max_ms=281.29, served_by={pc1=70290}}, indexing_under_search_load={books=200, ingested=200, indexed=200, failed=0, ingestion_completion_s=16.32, ingestion_docs_per_s=12.26, indexing_completion_s=16.57, indexing_docs_per_s=12.07, indexing_postings_per_s=93203, end_to_end_s=16.73, ingested_by={pc1=200}, indexed_by={pc1=200}}, duration_s=18.196, search_qps_change_vs_idle_pct=-21.72, search_p95_idle_ms=4.93}

## Index freshness

{mean_submit_to_ack_ms=307.8, mean_ms=72.0, markers=5, max_ms=115.0}

## Resources per phase and node

| Phase | Node | mean process CPU | mean host CPU | max heap MB | net rx MB/s | net tx MB/s | docs MB | index MB |
|---|---|---|---|---|---|---|---|---|
| setup | pc1 | 0.0 | 0.02 | 114 | 0.0 | 0.0 | 338.73 | 70.47 |
| setup | coordinator | 0.01 | 0.19 | 147 | 0.0 | 0.0 | 0.0 | 0.0 |
| setup | gateway | 0.01 | 0.19 | 145 | 0.0 | 0.0 | 0.0 | 0.0 |
| pipeline | pc1 | 0.34 | 0.55 | 174 | 141.26 | 9.69 | 108.03 | 86.86 |
| pipeline | coordinator | 0.02 | 0.15 | 193 | 10.13 | 140.11 | 0.0 | 0.0 |
| pipeline | gateway | 0.01 | 0.15 | 145 | 10.13 | 140.11 | 0.0 | 0.0 |
| catch-up | pc1 | 0.13 | 0.23 | 112 | 2.86 | 0.08 | 200.12 | 111.01 |
| catch-up | coordinator | 0.01 | 0.07 | 87 | 0.91 | 2.45 | 0.0 | 0.0 |
| catch-up | gateway | 0.0 | 0.07 | 147 | 0.91 | 2.45 | 0.0 | 0.0 |
| search-c4-r1 | pc1 | 0.26 | 0.39 | 77 | 2.62 | 28.44 | 200.12 | 111.01 |
| search-c4-r1 | coordinator | 0.0 | 0.23 | 109 | 22.81 | 2.15 | 0.0 | 0.0 |
| search-c4-r1 | gateway | 0.07 | 0.23 | 167 | 22.79 | 2.15 | 0.0 | 0.0 |
| search-c4-r2 | pc1 | 0.27 | 0.42 | 73 | 2.67 | 27.81 | 200.12 | 111.01 |
| search-c4-r2 | coordinator | 0.0 | 0.19 | 133 | 24.1 | 2.27 | 0.0 | 0.0 |
| search-c4-r2 | gateway | 0.07 | 0.19 | 168 | 24.12 | 2.27 | 0.0 | 0.0 |
| search-c4-r3 | pc1 | 0.29 | 0.32 | 82 | 2.75 | 28.61 | 200.12 | 111.01 |
| search-c4-r3 | coordinator | 0.0 | 0.16 | 157 | 24.87 | 2.34 | 0.0 | 0.0 |
| search-c4-r3 | gateway | 0.07 | 0.16 | 173 | 24.85 | 2.34 | 0.0 | 0.0 |
| search-c16-r1 | pc1 | 0.86 | 0.92 | 110 | 7.21 | -95.92 | 200.12 | 111.01 |
| search-c16-r1 | coordinator | 0.0 | 0.37 | 175 | -104.98 | -165.43 | 0.0 | 0.0 |
| search-c16-r1 | gateway | 0.16 | 0.36 | 175 | -105.07 | -165.44 | 0.0 | 0.0 |
| search-c16-r2 | pc1 | 0.9 | 0.97 | 109 | 7.7 | 80.93 | 200.12 | 111.01 |
| search-c16-r2 | coordinator | 0.01 | 0.4 | 35 | 65.9 | 6.07 | 0.0 | 0.0 |
| search-c16-r2 | gateway | 0.18 | 0.4 | 172 | 65.84 | 6.07 | 0.0 | 0.0 |
| search-c16-r3 | pc1 | 0.9 | 0.98 | 113 | 8.3 | -91.92 | 200.12 | 111.01 |
| search-c16-r3 | coordinator | 0.0 | 0.42 | 55 | -113.15 | 6.05 | 0.0 | 0.0 |
| search-c16-r3 | gateway | 0.19 | 0.42 | 178 | -113.29 | 6.04 | 0.0 | 0.0 |
| mixed | pc1 | 0.87 | 0.97 | 273 | 56.32 | 64.92 | 338.73 | 116.53 |
| mixed | coordinator | 0.01 | 0.3 | 175 | 55.75 | 49.94 | 0.0 | 0.0 |
| mixed | gateway | 0.13 | 0.3 | 66 | 55.77 | 49.51 | 0.0 | 0.0 |
| freshness | pc1 | 0.11 | 0.15 | 234 | 1.14 | 0.29 | 338.73 | 70.25 |
| freshness | coordinator | 0.01 | 0.06 | 153 | 0.08 | 0.98 | 0.0 | 0.0 |
| freshness | gateway | 0.01 | 0.06 | 148 | 0.08 | 0.98 | 0.0 | 0.0 |
| end | pc1 | 0.01 | 0.04 | 119 | 0.11 | 0.16 | 338.73 | 70.47 |
| end | coordinator | 0.01 | 0.05 | 155 | 0.13 | 0.2 | 0.0 | 0.0 |
| end | gateway | 0.01 | 0.05 | 148 | 0.13 | 0.22 | 0.0 | 0.0 |
