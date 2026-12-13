# Benchmark bench-A-3nodes-20261211-125219

Design **A**, configuration `3nodes`: 3 physical host(s) with workers, 3 worker process(es).

## Pipeline

| Measure | Value |
|---|---|
| books | 300 |
| ingested | 300 |
| indexed | 300 |
| failed | 0 |
| ingestion_docs_per_s | 58.18 |
| ingestion_completion_s | 5.16 |
| indexing_docs_per_s | 59.43 |
| indexing_postings_per_s | 450335 |
| indexing_completion_s | 5.05 |
| end_to_end_s | 5.23 |

Replica catch-up after the last update: 16796 ms. Equivalence with the reference: {matching_per_backend={pc1=99/99, pc2=99/99, pc3=99/99}, all_equal=true}.

## Search on an idle cluster (mean of repetitions, ± sd)

| Clients | qps | mean ms | p95 ms | max ms | errors | timeouts |
|---|---|---|---|---|---|---|
| 4 | 1920.77 ± 15.11 | 2.07 ± 0.02 | 2.59 ± 0.02 | 14.5 | 0 | 0 |
| 16 | 7149.52 ± 102.99 | 2.24 ± 0.03 | 2.75 ± 0.04 | 48.15 | 0 | 0 |

## Search while indexing

{clients=16, search_while_indexing={requests=14648, successful=14648, errors=0, timeouts=0, window_s=4.071, qps=3598.13, mean_ms=4.14, p50_ms=2.89, p95_ms=7.24, p99_ms=17.6, max_ms=225.88, served_by={pc3=4883, pc1=4883, pc2=4882}}, indexing_under_search_load={books=200, ingested=200, indexed=200, failed=0, ingestion_completion_s=3.79, ingestion_docs_per_s=52.74, indexing_completion_s=3.81, indexing_docs_per_s=52.44, indexing_postings_per_s=404972, end_to_end_s=3.99, ingested_by={pc1=72, pc2=79, pc3=49}, indexed_by={pc3=58, pc1=49, pc2=93}}, duration_s=4.281, search_qps_change_vs_idle_pct=-49.67, search_p95_idle_ms=2.75}

## Index freshness

{mean_submit_to_ack_ms=175.2, max_ms=197.0, markers=5, mean_ms=126.2}

## Resources per phase and node

| Phase | Node | mean process CPU | mean host CPU | max heap MB | net rx MB/s | net tx MB/s | docs MB | index MB |
|---|---|---|---|---|---|---|---|---|
| setup | pc1 | 0.0 | 0.04 | 120 | 0.0 | 0.0 | 168.76 | 70.47 |
| setup | pc2 | 0.0 | 0.01 | 198 | 0.0 | 0.0 | 167.84 | 70.47 |
| setup | pc3 | 0.0 | 0.02 | 188 | 0.0 | 0.0 | 181.31 | 131.51 |
| setup | coordinator | 0.02 | 0.22 | 187 | 0.0 | 0.0 | 0.0 | 0.0 |
| setup | gateway | 0.0 | 0.15 | 86 | 0.0 | 0.0 | 0.0 | 0.0 |
| pipeline | pc1 | 0.23 | 0.44 | 204 | -682.29 | -754.28 | 5.05 | 82.71 |
| pipeline | pc2 | 0.16 | 0.29 | 330 | 193.29 | -725.8 | 126.42 | 82.13 |
| pipeline | pc3 | 0.23 | 0.42 | 275 | -638.11 | 110.91 | 131.91 | 131.51 |
| pipeline | coordinator | 0.03 | 0.17 | 195 | 11.3 | 172.86 | 0.0 | 0.0 |
| pipeline | gateway | 0.0 | 0.17 | 86 | 11.3 | 172.78 | 0.0 | 0.0 |
| catch-up | pc1 | 0.09 | 0.2 | 290 | 11.26 | 3.73 | 119.82 | 111.11 |
| catch-up | pc2 | 0.04 | 0.12 | 216 | 11.76 | 8.14 | 138.56 | 111.1 |
| catch-up | pc3 | 0.1 | 0.24 | 232 | 3.9 | 0.71 | 141.85 | 131.51 |
| catch-up | coordinator | 0.01 | 0.06 | 206 | 0.15 | 7.37 | 0.0 | 0.0 |
| catch-up | gateway | 0.0 | 0.06 | 88 | 0.15 | 7.37 | 0.0 | 0.0 |
| search-c4-r1 | pc1 | 0.09 | 0.12 | 268 | 0.88 | 8.95 | 119.82 | 111.11 |
| search-c4-r1 | pc2 | 0.05 | 0.07 | 206 | 0.91 | 9.11 | 138.56 | 111.1 |
| search-c4-r1 | pc3 | 0.09 | 0.12 | 278 | 0.9 | -162.43 | 141.85 | 131.51 |
| search-c4-r1 | coordinator | 0.01 | 0.21 | 222 | 23.11 | 2.22 | 0.0 | 0.0 |
| search-c4-r1 | gateway | 0.07 | 0.21 | 151 | 23.11 | 2.22 | 0.0 | 0.0 |
| search-c4-r2 | pc1 | 0.09 | 0.13 | 99 | 0.91 | 9.24 | 119.82 | 111.11 |
| search-c4-r2 | pc2 | 0.05 | 0.07 | 208 | 0.93 | 9.48 | 138.56 | 111.1 |
| search-c4-r2 | pc3 | 0.09 | 0.12 | 279 | 0.97 | 9.87 | 141.85 | 131.51 |
| search-c4-r2 | coordinator | 0.01 | 0.18 | 230 | 25.73 | 2.45 | 0.0 | 0.0 |
| search-c4-r2 | gateway | 0.07 | 0.18 | 157 | 25.73 | 2.45 | 0.0 | 0.0 |
| search-c4-r3 | pc1 | 0.09 | 0.12 | 98 | 0.99 | 10.07 | 119.82 | 111.11 |
| search-c4-r3 | pc2 | 0.05 | 0.07 | 210 | 0.93 | 9.43 | 138.56 | 111.1 |
| search-c4-r3 | pc3 | 0.09 | 0.12 | 272 | 0.99 | 10.06 | 141.85 | 131.51 |
| search-c4-r3 | coordinator | 0.01 | 0.16 | 112 | 24.21 | 2.31 | 0.0 | 0.0 |
| search-c4-r3 | gateway | 0.07 | 0.17 | 156 | 24.21 | 2.31 | 0.0 | 0.0 |
| search-c16-r1 | pc1 | 0.33 | 0.37 | 100 | 3.44 | 35.65 | 119.82 | 111.11 |
| search-c16-r1 | pc2 | 0.19 | 0.21 | 210 | 3.51 | 36.09 | 138.56 | 111.1 |
| search-c16-r1 | pc3 | 0.32 | 0.36 | 273 | 3.47 | 35.96 | 141.85 | 131.51 |
| search-c16-r1 | coordinator | 0.01 | 0.54 | 154 | -89.78 | 8.2 | 0.0 | 0.0 |
| search-c16-r1 | gateway | 0.24 | 0.53 | 154 | -89.74 | 8.2 | 0.0 | 0.0 |
| search-c16-r2 | pc1 | 0.35 | 0.39 | 97 | 3.64 | 38.03 | 119.82 | 111.11 |
| search-c16-r2 | pc2 | 0.2 | 0.22 | 208 | 3.75 | 38.92 | 138.56 | 111.1 |
| search-c16-r2 | pc3 | 0.34 | 0.38 | 274 | 3.64 | 38.08 | 141.85 | 131.51 |
| search-c16-r2 | coordinator | 0.01 | 0.51 | 80 | 99.0 | 9.16 | 0.0 | 0.0 |
| search-c16-r2 | gateway | 0.24 | 0.5 | 148 | 98.94 | 9.15 | 0.0 | 0.0 |
| search-c16-r3 | pc1 | 0.35 | 0.4 | 102 | 3.61 | 37.64 | 119.82 | 111.11 |
| search-c16-r3 | pc2 | 0.2 | 0.23 | 203 | 3.73 | 38.65 | 138.56 | 111.1 |
| search-c16-r3 | pc3 | 0.35 | 0.39 | 259 | 3.6 | 37.68 | 141.85 | 131.51 |
| search-c16-r3 | coordinator | 0.01 | 0.51 | 136 | -80.59 | 9.08 | 0.0 | 0.0 |
| search-c16-r3 | gateway | 0.25 | 0.52 | 158 | -80.84 | 9.05 | 0.0 | 0.0 |
| mixed | pc1 | 0.46 | 0.69 | 155 | 136.59 | 99.42 | 183.54 | 150.01 |
| mixed | pc2 | 0.3 | 0.4 | 245 | 129.87 | 83.26 | 170.56 | 114.86 |
| mixed | pc3 | 0.48 | 0.69 | 141 | 191.41 | 118.25 | 198.74 | 131.51 |
| mixed | coordinator | 0.02 | 0.42 | 191 | 37.63 | 115.79 | 0.0 | 0.0 |
| mixed | gateway | 0.13 | 0.4 | 140 | 37.93 | 112.03 | 0.0 | 0.0 |
| freshness | pc1 | 0.11 | 0.15 | 423 | 1.47 | 0.08 | 202.99 | 70.38 |
| freshness | pc2 | 0.05 | 0.08 | 169 | 2.09 | 0.49 | 226.82 | 70.29 |
| freshness | pc3 | 0.12 | 0.16 | 343 | 12.79 | 9.81 | 247.66 | 70.29 |
| freshness | coordinator | 0.01 | 0.09 | 194 | 3.33 | 4.56 | 0.0 | 0.0 |
| freshness | gateway | 0.02 | 0.09 | 142 | 3.55 | 5.18 | 0.0 | 0.0 |
| end | pc1 | 0.0 | 0.04 | 211 | 0.0 | 0.0 | 202.99 | 70.38 |
| end | pc2 | 0.0 | 0.02 | 108 | 0.0 | 0.0 | 226.82 | 70.29 |
| end | pc3 | 0.02 | 0.03 | 272 | 0.0 | 0.0 | 247.66 | 70.29 |
| end | coordinator | 0.02 | 0.1 | 196 | 0.0 | 0.0 | 0.0 | 0.0 |
| end | gateway | 0.01 | 0.1 | 142 | 0.0 | 0.0 | 0.0 | 0.0 |
