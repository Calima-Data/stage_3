# Benchmark bench-B-4nodes-20261211-133831

Design **B**, configuration `4nodes`: 4 physical host(s) with workers, 4 worker process(es).

## Pipeline

| Measure | Value |
|---|---|
| books | 300 |
| ingested | 300 |
| indexed | 300 |
| failed | 0 |
| ingestion_docs_per_s | 72.66 |
| ingestion_completion_s | 4.13 |
| indexing_docs_per_s | 70.64 |
| indexing_postings_per_s | 535270 |
| indexing_completion_s | 4.25 |
| end_to_end_s | 4.32 |

Replica catch-up after the last update: 36 ms. Equivalence with the reference: {all_equal=true, matching_per_backend={pc1=99/99, pc2=99/99, pc3=99/99, pc4=99/99}}.

## Search on an idle cluster (mean of repetitions, ± sd)

| Clients | qps | mean ms | p95 ms | max ms | errors | timeouts |
|---|---|---|---|---|---|---|
| 4 | 2416.87 ± 74.92 | 1.65 ± 0.05 | 2.05 ± 0.03 | 33.05 | 0 | 0 |
| 16 | 8242.47 ± 91.13 | 1.94 ± 0.02 | 2.35 ± 0.06 | 46.32 | 0 | 0 |

## Search while indexing

{clients=16, search_while_indexing={requests=5414, successful=5414, errors=0, timeouts=0, window_s=3.291, qps=1645.09, mean_ms=9.22, p50_ms=4.17, p95_ms=29.06, p99_ms=54.38, max_ms=257.31, served_by={pc1=1354, pc2=1354, pc3=1353, pc4=1353}}, indexing_under_search_load={books=200, ingested=200, indexed=200, failed=0, ingestion_completion_s=3.11, ingestion_docs_per_s=64.23, indexing_completion_s=3.23, indexing_docs_per_s=62.0, indexing_postings_per_s=478786, end_to_end_s=3.28, ingested_by={pc4=59, pc2=57, pc1=36, pc3=48}, indexed_by={pc1=35, pc4=59, pc3=40, pc2=66}}, duration_s=4.189, search_qps_change_vs_idle_pct=-80.04, search_p95_idle_ms=2.35}

## Index freshness

{max_ms=45.0, mean_submit_to_ack_ms=129.0, mean_ms=27.6, markers=5}

## Resources per phase and node

| Phase | Node | mean process CPU | mean host CPU | max heap MB | net rx MB/s | net tx MB/s | docs MB | index MB |
|---|---|---|---|---|---|---|---|---|
| setup | pc1 | 0.0 | 0.02 | 233 | 0.0 | 0.0 | 163.02 | 23.79 |
| setup | pc2 | 0.0 | 0.03 | 192 | 0.0 | 0.0 | 178.74 | 23.88 |
| setup | pc3 | 0.0 | 0.02 | 220 | 0.0 | 0.0 | 141.72 | 23.84 |
| setup | pc4 | 0.02 | 0.07 | 97 | 0.0 | 0.0 | 114.5 | 23.59 |
| setup | coordinator | 0.01 | 0.13 | 72 | 0.0 | 0.0 | 0.0 | 0.0 |
| setup | gateway | 0.01 | 0.11 | 97 | 0.0 | 0.0 | 0.0 | 0.0 |
| pipeline | pc1 | 0.22 | 0.36 | 382 | 167.52 | 113.61 | 0.0 | 7.73 |
| pipeline | pc2 | 0.1 | 0.17 | 323 | 80.29 | 58.77 | 0.0 | 7.96 |
| pipeline | pc3 | 0.24 | 0.4 | 440 | 244.1 | 150.04 | 0.54 | 7.76 |
| pipeline | pc4 | 0.32 | 0.42 | 378 | 202.45 | 166.04 | 114.5 | 11.24 |
| pipeline | coordinator | 0.02 | 0.1 | 116 | 4.27 | 292.35 | 0.0 | 0.0 |
| pipeline | gateway | 0.0 | 0.11 | 97 | 4.26 | 290.7 | 0.0 | 0.0 |
| catch-up | pc1 | 0.51 | 0.78 | 448 | 585.21 | 451.07 | 97.11 | 15.96 |
| catch-up | pc2 | 0.21 | 0.21 | 312 | 0.0 | 0.0 | 0.0 | 16.35 |
| catch-up | pc3 | 0.49 | 0.75 | 388 | 470.47 | 368.0 | 0.54 | 15.98 |
| catch-up | pc4 | 0.34 | 0.5 | 301 | 606.17 | 461.37 | 86.06 | 18.83 |
| catch-up | coordinator | 0.01 | 0.1 | 130 | 5.64 | 226.42 | 0.0 | 0.0 |
| catch-up | gateway | 0.0 | 0.1 | 97 | 5.65 | 231.32 | 0.0 | 0.0 |
| search-c4-r1 | pc1 | 0.07 | 0.13 | 558 | 13.41 | 19.27 | 97.11 | 19.15 |
| search-c4-r1 | pc2 | 0.04 | 0.08 | 518 | -169.38 | 19.64 | 103.17 | 19.2 |
| search-c4-r1 | pc3 | 0.07 | 0.13 | 524 | 10.12 | 15.18 | 98.33 | 19.18 |
| search-c4-r1 | pc4 | 0.05 | 0.1 | 321 | 9.71 | 18.05 | 101.62 | 18.97 |
| search-c4-r1 | coordinator | 0.01 | 0.17 | 144 | 29.17 | 2.71 | 0.0 | 0.0 |
| search-c4-r1 | gateway | 0.07 | 0.17 | 165 | 29.17 | 2.71 | 0.0 | 0.0 |
| search-c4-r2 | pc1 | 0.06 | 0.1 | 561 | 12.39 | 19.17 | 97.11 | 19.15 |
| search-c4-r2 | pc2 | 0.03 | 0.05 | 555 | 10.41 | 21.76 | 103.17 | 19.2 |
| search-c4-r2 | pc3 | 0.04 | 0.09 | 513 | 10.45 | 15.71 | 98.33 | 19.18 |
| search-c4-r2 | pc4 | 0.03 | 0.06 | 340 | 11.02 | 20.53 | 101.62 | 18.97 |
| search-c4-r2 | coordinator | 0.01 | 0.15 | 129 | -146.74 | 2.97 | 0.0 | 0.0 |
| search-c4-r2 | gateway | 0.06 | 0.15 | 169 | -146.74 | 2.97 | 0.0 | 0.0 |
| search-c4-r3 | pc1 | 0.06 | 0.11 | 564 | 13.06 | 20.12 | 97.11 | 19.15 |
| search-c4-r3 | pc2 | 0.03 | 0.06 | 545 | 10.89 | 22.81 | 103.17 | 19.2 |
| search-c4-r3 | pc3 | 0.05 | 0.09 | 492 | -166.84 | 17.81 | 98.33 | 19.18 |
| search-c4-r3 | pc4 | 0.03 | 0.06 | 348 | 11.32 | 21.25 | 101.62 | 18.97 |
| search-c4-r3 | coordinator | 0.01 | 0.15 | 145 | 30.85 | 2.88 | 0.0 | 0.0 |
| search-c4-r3 | gateway | 0.06 | 0.14 | 177 | 30.85 | 2.88 | 0.0 | 0.0 |
| search-c16-r1 | pc1 | 0.14 | 0.21 | 568 | 38.77 | 60.9 | 97.11 | 19.15 |
| search-c16-r1 | pc2 | 0.09 | 0.12 | 564 | 34.18 | -105.42 | 103.17 | 19.2 |
| search-c16-r1 | pc3 | 0.12 | 0.17 | 522 | 36.77 | -122.47 | 98.33 | 19.18 |
| search-c16-r1 | pc4 | 0.09 | 0.13 | 348 | -143.72 | -111.35 | 101.62 | 18.97 |
| search-c16-r1 | coordinator | 0.01 | 0.47 | 127 | 112.34 | 10.27 | 0.0 | 0.0 |
| search-c16-r1 | gateway | 0.23 | 0.48 | 173 | 112.48 | 10.28 | 0.0 | 0.0 |
| search-c16-r2 | pc1 | 0.14 | 0.2 | 547 | -141.23 | 58.9 | 97.11 | 19.15 |
| search-c16-r2 | pc2 | 0.08 | 0.11 | 562 | 34.35 | 73.63 | 103.17 | 19.2 |
| search-c16-r2 | pc3 | 0.12 | 0.17 | 527 | 37.25 | 56.87 | 98.33 | 19.18 |
| search-c16-r2 | pc4 | 0.08 | 0.13 | 333 | 35.64 | 68.55 | 101.62 | 18.97 |
| search-c16-r2 | coordinator | 0.01 | 0.52 | 143 | -68.37 | 10.09 | 0.0 | 0.0 |
| search-c16-r2 | gateway | 0.24 | 0.52 | 181 | -68.5 | 10.07 | 0.0 | 0.0 |
| search-c16-r3 | pc1 | 0.13 | 0.21 | 571 | 39.32 | 61.91 | 97.11 | 19.15 |
| search-c16-r3 | pc2 | 0.08 | 0.12 | 557 | 32.76 | -101.28 | 103.17 | 19.2 |
| search-c16-r3 | pc3 | 0.11 | 0.17 | 531 | 35.79 | 54.75 | 98.33 | 19.18 |
| search-c16-r3 | pc4 | 0.08 | 0.13 | 356 | 34.26 | -105.86 | 101.62 | 18.97 |
| search-c16-r3 | coordinator | 0.01 | 0.54 | 127 | -65.66 | 9.68 | 0.0 | 0.0 |
| search-c16-r3 | gateway | 0.26 | 0.54 | 175 | -65.55 | 9.69 | 0.0 | 0.0 |
| mixed | pc1 | 0.37 | 0.53 | 558 | 127.39 | 78.03 | 97.11 | 25.17 |
| mixed | pc2 | 0.19 | 0.29 | 618 | 215.65 | 175.77 | 103.17 | 21.3 |
| mixed | pc3 | 0.46 | 0.66 | 386 | 161.36 | 131.24 | 98.33 | 25.22 |
| mixed | pc4 | 0.25 | 0.36 | 450 | 151.95 | 129.55 | 169.43 | 23.22 |
| mixed | coordinator | 0.02 | 0.27 | 135 | 13.89 | 185.37 | 0.0 | 0.0 |
| mixed | gateway | 0.1 | 0.3 | 141 | 13.83 | 185.22 | 0.0 | 0.0 |
| freshness | pc1 | 0.2 | 0.32 | 359 | 16.93 | 22.73 | 157.85 | 25.37 |
| freshness | pc2 | 0.04 | 0.07 | 259 | 1.23 | 1.79 | 179.89 | 25.46 |
| freshness | pc3 | 0.07 | 0.16 | 443 | 5.81 | 7.02 | 168.03 | 25.42 |
| freshness | pc4 | 0.04 | 0.09 | 354 | 10.95 | 17.88 | 169.43 | 25.16 |
| freshness | coordinator | 0.01 | 0.18 | 41 | 0.31 | 0.22 | 0.0 | 0.0 |
| freshness | gateway | 0.08 | 0.21 | 75 | 0.31 | 0.22 | 0.0 | 0.0 |
| end | pc1 | 0.01 | 0.04 | 370 | 1.6 | 1.62 | 157.85 | 25.38 |
| end | pc2 | 0.0 | 0.02 | 271 | 1.55 | 1.48 | 179.89 | 25.46 |
| end | pc3 | 0.01 | 0.05 | 455 | 1.53 | 1.53 | 168.03 | 25.42 |
| end | pc4 | 0.01 | 0.03 | 366 | 1.55 | 1.49 | 171.7 | 25.16 |
| end | coordinator | 0.01 | 0.03 | 47 | 0.5 | 0.19 | 0.0 | 0.0 |
| end | gateway | 0.0 | 0.03 | 75 | 0.5 | 0.19 | 0.0 | 0.0 |
