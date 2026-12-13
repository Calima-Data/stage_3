# Benchmark bench-A-2nodes-20261211-125551

Design **A**, configuration `2nodes`: 2 physical host(s) with workers, 2 worker process(es).

## Pipeline

| Measure | Value |
|---|---|
| books | 300 |
| ingested | 300 |
| indexed | 300 |
| failed | 0 |
| ingestion_docs_per_s | 46.81 |
| ingestion_completion_s | 6.41 |
| indexing_docs_per_s | 46.03 |
| indexing_postings_per_s | 348825 |
| indexing_completion_s | 6.52 |
| end_to_end_s | 6.65 |

Replica catch-up after the last update: 11789 ms. Equivalence with the reference: {matching_per_backend={pc1=99/99, pc2=99/99}, all_equal=true}.

## Search on an idle cluster (mean of repetitions, ± sd)

| Clients | qps | mean ms | p95 ms | max ms | errors | timeouts |
|---|---|---|---|---|---|---|
| 4 | 1855.95 ± 55.94 | 2.15 ± 0.06 | 2.73 ± 0.08 | 14.56 | 0 | 0 |
| 16 | 7141.98 ± 27.92 | 2.24 ± 0.01 | 2.8 ± 0.01 | 50.37 | 0 | 0 |

## Search while indexing

{clients=16, search_while_indexing={requests=20785, successful=20785, errors=0, timeouts=0, window_s=5.303, qps=3919.48, mean_ms=3.95, p50_ms=2.72, p95_ms=6.37, p99_ms=17.44, max_ms=222.24, served_by={pc1=10393, pc2=10392}}, indexing_under_search_load={books=200, ingested=200, indexed=200, failed=0, ingestion_completion_s=4.86, ingestion_docs_per_s=41.15, indexing_completion_s=4.96, indexing_docs_per_s=40.34, indexing_postings_per_s=311530, end_to_end_s=5.13, ingested_by={pc1=98, pc2=102}, indexed_by={pc2=126, pc1=74}}, duration_s=6.179, search_qps_change_vs_idle_pct=-45.12, search_p95_idle_ms=2.8}

## Index freshness

{mean_ms=144.0, markers=5, max_ms=173.0, mean_submit_to_ack_ms=238.8}

## Resources per phase and node

| Phase | Node | mean process CPU | mean host CPU | max heap MB | net rx MB/s | net tx MB/s | docs MB | index MB |
|---|---|---|---|---|---|---|---|---|
| setup | pc1 | 0.01 | 0.02 | 233 | 0.0 | 0.0 | 202.99 | 70.47 |
| setup | pc2 | 0.0 | 0.01 | 125 | 0.0 | 0.0 | 226.82 | 70.47 |
| setup | coordinator | 0.01 | 0.1 | 218 | 0.0 | 0.0 | 0.0 | 0.0 |
| setup | gateway | 0.01 | 0.07 | 144 | 0.0 | 0.0 | 0.0 | 0.0 |
| pipeline | pc1 | 0.25 | 0.45 | 263 | 202.29 | -624.43 | 187.34 | 83.91 |
| pipeline | pc2 | 0.17 | 0.28 | 186 | 173.96 | 99.72 | 135.89 | 88.47 |
| pipeline | coordinator | 0.04 | 0.14 | 205 | 12.4 | -529.98 | 0.0 | 0.0 |
| pipeline | gateway | 0.01 | 0.14 | 144 | 12.4 | -529.98 | 0.0 | 0.0 |
| catch-up | pc1 | 0.15 | 0.3 | 245 | 16.84 | 10.91 | 200.12 | 111.25 |
| catch-up | pc2 | 0.06 | 0.18 | 62 | -386.21 | 0.06 | 200.12 | 111.25 |
| catch-up | coordinator | 0.01 | 0.07 | 228 | 1.34 | 13.14 | 0.0 | 0.0 |
| catch-up | gateway | 0.01 | 0.06 | 146 | 1.34 | 13.14 | 0.0 | 0.0 |
| search-c4-r1 | pc1 | 0.13 | 0.24 | 113 | 1.31 | 13.42 | 200.12 | 111.25 |
| search-c4-r1 | pc2 | 0.08 | 0.13 | 156 | 1.31 | 13.41 | 200.12 | 111.25 |
| search-c4-r1 | coordinator | 0.01 | 0.25 | 99 | 22.03 | 2.11 | 0.0 | 0.0 |
| search-c4-r1 | gateway | 0.07 | 0.24 | 161 | 22.03 | 2.11 | 0.0 | 0.0 |
| search-c4-r2 | pc1 | 0.13 | 0.16 | 103 | 1.36 | 13.96 | 200.12 | 111.25 |
| search-c4-r2 | pc2 | 0.08 | 0.1 | 172 | 1.31 | 13.4 | 200.12 | 111.25 |
| search-c4-r2 | coordinator | 0.01 | 0.22 | 139 | 22.78 | 2.16 | 0.0 | 0.0 |
| search-c4-r2 | gateway | 0.08 | 0.22 | 163 | 22.78 | 2.16 | 0.0 | 0.0 |
| search-c4-r3 | pc1 | 0.14 | 0.2 | 108 | 1.46 | 14.98 | 200.12 | 111.25 |
| search-c4-r3 | pc2 | 0.08 | 0.1 | 173 | 1.51 | 15.28 | 200.12 | 111.25 |
| search-c4-r3 | coordinator | 0.01 | 0.17 | 179 | 24.0 | 2.27 | 0.0 | 0.0 |
| search-c4-r3 | gateway | 0.07 | 0.17 | 161 | 24.0 | 2.27 | 0.0 | 0.0 |
| search-c16-r1 | pc1 | 0.52 | 0.57 | 108 | 4.84 | 50.66 | 200.12 | 111.25 |
| search-c16-r1 | pc2 | 0.3 | 0.33 | 186 | 5.33 | 55.28 | 200.12 | 111.25 |
| search-c16-r1 | coordinator | 0.01 | 0.5 | 179 | -90.22 | 8.17 | 0.0 | 0.0 |
| search-c16-r1 | gateway | 0.24 | 0.51 | 158 | -90.22 | 8.17 | 0.0 | 0.0 |
| search-c16-r2 | pc1 | 0.54 | 0.59 | 109 | 5.32 | 55.3 | 200.12 | 111.25 |
| search-c16-r2 | pc2 | 0.32 | 0.35 | 186 | 5.48 | -122.09 | 200.12 | 111.25 |
| search-c16-r2 | coordinator | 0.01 | 0.51 | 86 | 87.88 | 8.1 | 0.0 | 0.0 |
| search-c16-r2 | gateway | 0.24 | 0.51 | 168 | 87.73 | 8.08 | 0.0 | 0.0 |
| search-c16-r3 | pc1 | 0.56 | 0.61 | 101 | 5.55 | -113.43 | 200.12 | 111.25 |
| search-c16-r3 | pc2 | 0.31 | 0.35 | 168 | 5.27 | 54.81 | 200.12 | 111.25 |
| search-c16-r3 | coordinator | 0.01 | 0.5 | 126 | -78.54 | 8.58 | 0.0 | 0.0 |
| search-c16-r3 | gateway | 0.24 | 0.5 | 169 | -78.7 | 8.57 | 0.0 | 0.0 |
| mixed | pc1 | 0.64 | 0.82 | 462 | -713.11 | 96.44 | 311.88 | 152.06 |
| mixed | pc2 | 0.38 | 0.51 | 303 | 169.45 | 118.23 | 216.4 | 166.22 |
| mixed | coordinator | 0.02 | 0.31 | 223 | 77.95 | 172.86 | 0.0 | 0.0 |
| mixed | gateway | 0.13 | 0.34 | 166 | 78.42 | 172.91 | 0.0 | 0.0 |
| freshness | pc1 | 0.1 | 0.13 | 266 | 1.49 | 1.06 | 338.73 | 70.36 |
| freshness | pc2 | 0.05 | 0.07 | 197 | 0.62 | 0.06 | 338.73 | 70.36 |
| freshness | coordinator | 0.01 | 0.1 | 129 | 2.79 | 1.95 | 0.0 | 0.0 |
| freshness | gateway | 0.01 | 0.08 | 143 | 3.0 | 1.97 | 0.0 | 0.0 |
| end | pc1 | 0.02 | 0.08 | 93 | 0.0 | 0.0 | 338.73 | 70.36 |
| end | pc2 | 0.0 | 0.02 | 37 | 0.0 | 0.0 | 338.73 | 70.36 |
| end | coordinator | 0.01 | 0.05 | 131 | 0.0 | 0.0 | 0.0 | 0.0 |
| end | gateway | 0.01 | 0.05 | 143 | 0.0 | 0.0 | 0.0 | 0.0 |
