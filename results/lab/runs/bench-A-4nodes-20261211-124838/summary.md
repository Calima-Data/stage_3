# Benchmark bench-A-4nodes-20261211-124838

Design **A**, configuration `4nodes`: 4 physical host(s) with workers, 4 worker process(es).

## Pipeline

| Measure | Value |
|---|---|
| books | 300 |
| ingested | 300 |
| indexed | 300 |
| failed | 0 |
| ingestion_docs_per_s | 65.66 |
| ingestion_completion_s | 4.57 |
| indexing_docs_per_s | 65.79 |
| indexing_postings_per_s | 498529 |
| indexing_completion_s | 4.56 |
| end_to_end_s | 4.66 |

Replica catch-up after the last update: 12621 ms. Equivalence with the reference: {matching_per_backend={pc1=99/99, pc2=99/99, pc3=99/99, pc4=99/99}, all_equal=true}.

## Search on an idle cluster (mean of repetitions, ± sd)

| Clients | qps | mean ms | p95 ms | max ms | errors | timeouts |
|---|---|---|---|---|---|---|
| 4 | 1914.95 ± 114.89 | 2.09 ± 0.13 | 2.7 ± 0.23 | 44.22 | 0 | 0 |
| 16 | 7350.85 ± 59.63 | 2.17 ± 0.02 | 2.71 ± 0.02 | 53.95 | 0 | 0 |

## Search while indexing

{clients=16, search_while_indexing={requests=10945, successful=10945, errors=0, timeouts=0, window_s=3.299, qps=3317.67, mean_ms=4.47, p50_ms=2.95, p95_ms=8.24, p99_ms=14.4, max_ms=232.38, served_by={pc1=2737, pc2=2736, pc3=2736, pc4=2736}}, indexing_under_search_load={books=200, ingested=200, indexed=200, failed=0, ingestion_completion_s=3.02, ingestion_docs_per_s=66.18, indexing_completion_s=2.97, indexing_docs_per_s=67.25, indexing_postings_per_s=519356, end_to_end_s=3.08, ingested_by={pc1=47, pc3=51, pc2=49, pc4=53}, indexed_by={pc2=62, pc4=53, pc1=42, pc3=43}}, duration_s=4.242, search_qps_change_vs_idle_pct=-54.87, search_p95_idle_ms=2.71}

## Index freshness

{mean_submit_to_ack_ms=128.6, max_ms=187.0, markers=5, mean_ms=154.6}

## Resources per phase and node

| Phase | Node | mean process CPU | mean host CPU | max heap MB | net rx MB/s | net tx MB/s | docs MB | index MB |
|---|---|---|---|---|---|---|---|---|
| setup | pc1 | 0.01 | 0.11 | 127 | 0.0 | 0.0 | 0.0 | 0.07 |
| setup | pc2 | 0.01 | 0.03 | 70 | 0.0 | 0.0 | 0.0 | 0.07 |
| setup | pc3 | 0.01 | 0.03 | 109 | 0.0 | 0.0 | 0.0 | 0.07 |
| setup | pc4 | 0.01 | 0.04 | 32 | 0.0 | 0.0 | 0.0 | 0.07 |
| setup | coordinator | 0.02 | 0.16 | 38 | 0.0 | 0.0 | 0.0 | 0.0 |
| setup | gateway | 0.01 | 0.15 | 70 | 0.0 | 0.0 | 0.0 | 0.0 |
| pipeline | pc1 | 0.31 | 0.48 | 143 | 211.34 | 123.35 | 90.09 | 12.25 |
| pipeline | pc2 | 0.19 | 0.3 | 216 | 227.56 | 174.13 | 101.87 | 25.32 |
| pipeline | pc3 | 0.42 | 0.63 | 221 | 137.06 | 76.95 | 68.32 | 12.66 |
| pipeline | pc4 | 0.22 | 0.33 | 182 | 129.1 | 79.97 | 12.19 | 19.35 |
| pipeline | coordinator | 0.06 | 0.23 | 179 | 19.01 | 295.49 | 0.0 | 0.0 |
| pipeline | gateway | 0.0 | 0.22 | 70 | 19.0 | 295.25 | 0.0 | 0.0 |
| catch-up | pc1 | 0.09 | 0.12 | 305 | 2.08 | 0.6 | 96.71 | 82.17 |
| catch-up | pc2 | 0.03 | 0.05 | 283 | 1.32 | 0.46 | 103.25 | 82.18 |
| catch-up | pc3 | 0.09 | 0.12 | 309 | 2.78 | 0.06 | 104.68 | 82.21 |
| catch-up | pc4 | 0.03 | 0.06 | 169 | 1.94 | 0.06 | 95.6 | 82.2 |
| catch-up | coordinator | 0.01 | 0.12 | 215 | 0.88 | 11.88 | 0.0 | 0.0 |
| catch-up | gateway | 0.01 | 0.12 | 72 | 0.88 | 11.92 | 0.0 | 0.0 |
| search-c4-r1 | pc1 | 0.08 | 0.12 | 269 | 0.63 | 6.3 | 96.71 | 82.17 |
| search-c4-r1 | pc2 | 0.05 | 0.07 | 336 | 0.65 | 6.48 | 103.25 | 82.18 |
| search-c4-r1 | pc3 | 0.09 | 0.13 | 320 | 0.65 | 6.46 | 104.68 | 82.21 |
| search-c4-r1 | pc4 | 0.06 | 0.08 | 192 | 0.67 | 6.63 | 95.6 | 82.2 |
| search-c4-r1 | coordinator | 0.01 | 0.31 | 239 | 22.35 | 2.2 | 0.0 | 0.0 |
| search-c4-r1 | gateway | 0.13 | 0.32 | 139 | 22.36 | 2.2 | 0.0 | 0.0 |
| search-c4-r2 | pc1 | 0.07 | 0.1 | 291 | 0.73 | 7.38 | 96.71 | 82.17 |
| search-c4-r2 | pc2 | 0.04 | 0.06 | 315 | 0.75 | 7.54 | 103.25 | 82.18 |
| search-c4-r2 | pc3 | 0.07 | 0.1 | 317 | 0.72 | 7.37 | 104.68 | 82.21 |
| search-c4-r2 | pc4 | 0.04 | 0.06 | 176 | 0.75 | 7.57 | 95.6 | 82.2 |
| search-c4-r2 | coordinator | 0.01 | 0.21 | 129 | 25.55 | 2.47 | 0.0 | 0.0 |
| search-c4-r2 | gateway | 0.07 | 0.2 | 142 | 25.56 | 2.47 | 0.0 | 0.0 |
| search-c4-r3 | pc1 | 0.08 | 0.11 | 293 | 0.78 | 7.51 | 96.71 | 82.17 |
| search-c4-r3 | pc2 | 0.04 | 0.07 | 320 | 0.8 | 7.69 | 103.25 | 82.18 |
| search-c4-r3 | pc3 | 0.07 | 0.1 | 315 | 0.72 | 6.91 | 104.68 | 82.21 |
| search-c4-r3 | pc4 | 0.04 | 0.07 | 171 | 0.74 | 7.07 | 95.6 | 82.2 |
| search-c4-r3 | coordinator | 0.01 | 0.25 | 149 | 26.15 | 2.53 | 0.0 | 0.0 |
| search-c4-r3 | gateway | 0.08 | 0.26 | 144 | 26.13 | 2.53 | 0.0 | 0.0 |
| search-c16-r1 | pc1 | 0.26 | 0.3 | 267 | 2.57 | 26.74 | 96.71 | 82.17 |
| search-c16-r1 | pc2 | 0.14 | 0.17 | 340 | 2.65 | 27.28 | 103.25 | 82.18 |
| search-c16-r1 | pc3 | 0.24 | 0.28 | 315 | 2.6 | 27.04 | 104.68 | 82.21 |
| search-c16-r1 | pc4 | 0.14 | 0.17 | 177 | 2.69 | 27.74 | 95.6 | 82.2 |
| search-c16-r1 | coordinator | 0.01 | 0.55 | 135 | 90.19 | 8.41 | 0.0 | 0.0 |
| search-c16-r1 | gateway | 0.25 | 0.56 | 148 | 90.03 | 8.39 | 0.0 | 0.0 |
| search-c16-r2 | pc1 | 0.27 | 0.31 | 158 | 2.51 | 26.25 | 96.71 | 82.17 |
| search-c16-r2 | pc2 | 0.15 | 0.17 | 341 | 2.84 | 29.38 | 103.25 | 82.18 |
| search-c16-r2 | pc3 | 0.26 | 0.3 | 319 | 2.74 | 28.61 | 104.68 | 82.21 |
| search-c16-r2 | pc4 | 0.15 | 0.18 | 174 | 2.84 | 29.4 | 95.6 | 82.2 |
| search-c16-r2 | coordinator | 0.01 | 0.51 | 153 | 92.59 | 8.55 | 0.0 | 0.0 |
| search-c16-r2 | gateway | 0.24 | 0.52 | 150 | 92.56 | 8.55 | 0.0 | 0.0 |
| search-c16-r3 | pc1 | 0.27 | 0.32 | 201 | 2.75 | 28.64 | 96.71 | 82.17 |
| search-c16-r3 | pc2 | 0.15 | 0.17 | 330 | 2.83 | 29.42 | 103.25 | 82.18 |
| search-c16-r3 | pc3 | 0.27 | 0.31 | 296 | 2.75 | 28.68 | 104.68 | 82.21 |
| search-c16-r3 | pc4 | 0.15 | 0.18 | 175 | 2.83 | 29.29 | 95.6 | 82.2 |
| search-c16-r3 | coordinator | 0.01 | 0.52 | 135 | -86.54 | -170.29 | 0.0 | 0.0 |
| search-c16-r3 | gateway | 0.25 | 0.52 | 154 | -86.71 | -170.3 | 0.0 | 0.0 |
| mixed | pc1 | 0.41 | 0.58 | 283 | 106.43 | 84.85 | 96.71 | 82.58 |
| mixed | pc2 | 0.22 | 0.31 | 269 | -969.07 | 95.02 | 103.25 | 88.98 |
| mixed | pc3 | 0.36 | 0.52 | 217 | 131.48 | 87.83 | 104.68 | 109.97 |
| mixed | pc4 | 0.23 | 0.32 | 154 | 140.76 | 102.27 | 122.46 | 88.76 |
| mixed | coordinator | 0.03 | 0.46 | 160 | 64.08 | 234.89 | 0.0 | 0.0 |
| mixed | gateway | 0.15 | 0.46 | 128 | 63.82 | 234.86 | 0.0 | 0.0 |
| freshness | pc1 | 0.1 | 0.13 | 271 | 2.47 | 0.4 | 168.76 | 70.19 |
| freshness | pc2 | 0.04 | 0.06 | 179 | 1.77 | 0.61 | 167.84 | 70.28 |
| freshness | pc3 | 0.11 | 0.17 | 314 | 0.13 | 0.05 | 181.31 | 131.51 |
| freshness | pc4 | 0.06 | 0.08 | 131 | 0.67 | 0.06 | 159.55 | 70.19 |
| freshness | coordinator | 0.01 | 0.11 | 164 | 1.77 | 4.3 | 0.0 | 0.0 |
| freshness | gateway | 0.01 | 0.1 | 84 | 2.07 | 4.32 | 0.0 | 0.0 |
| end | pc1 | 0.01 | 0.03 | 106 | 0.0 | 0.0 | 168.76 | 70.47 |
| end | pc2 | 0.01 | 0.03 | 184 | 0.0 | 0.0 | 167.84 | 70.47 |
| end | pc3 | 0.01 | 0.03 | 173 | 0.0 | 0.0 | 181.31 | 131.51 |
| end | pc4 | 0.0 | 0.02 | 102 | 0.12 | 0.12 | 159.55 | 70.47 |
| end | coordinator | 0.01 | 0.12 | 153 | 0.0 | 0.0 | 0.0 | 0.0 |
| end | gateway | 0.01 | 0.07 | 84 | 0.0 | 0.0 | 0.0 | 0.0 |
