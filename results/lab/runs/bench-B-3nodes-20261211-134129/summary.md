# Benchmark bench-B-3nodes-20261211-134129

Design **B**, configuration `3nodes`: 3 physical host(s) with workers, 3 worker process(es).

## Pipeline

| Measure | Value |
|---|---|
| books | 300 |
| ingested | 300 |
| indexed | 300 |
| failed | 0 |
| ingestion_docs_per_s | 56.7 |
| ingestion_completion_s | 5.29 |
| indexing_docs_per_s | 53.81 |
| indexing_postings_per_s | 407766 |
| indexing_completion_s | 5.58 |
| end_to_end_s | 5.67 |

Replica catch-up after the last update: 43 ms. Equivalence with the reference: {all_equal=true, matching_per_backend={pc1=99/99, pc2=99/99, pc3=99/99}}.

## Search on an idle cluster (mean of repetitions, ± sd)

| Clients | qps | mean ms | p95 ms | max ms | errors | timeouts |
|---|---|---|---|---|---|---|
| 4 | 2141.77 ± 119.39 | 1.86 ± 0.11 | 2.62 ± 0.49 | 20.99 | 0 | 0 |
| 16 | 8115.53 ± 131.42 | 1.97 ± 0.04 | 2.72 ± 0.03 | 47.65 | 0 | 0 |

## Search while indexing

{clients=16, search_while_indexing={requests=11273, successful=11273, errors=0, timeouts=0, window_s=4.8, qps=2348.54, mean_ms=6.68, p50_ms=2.8, p95_ms=24.04, p99_ms=48.62, max_ms=255.59, served_by={pc3=3758, pc1=3758, pc2=3757}}, indexing_under_search_load={books=200, ingested=200, indexed=200, failed=0, ingestion_completion_s=4.31, ingestion_docs_per_s=46.46, indexing_completion_s=4.48, indexing_docs_per_s=44.6, indexing_postings_per_s=344461, end_to_end_s=4.6, ingested_by={pc3=52, pc2=75, pc1=73}, indexed_by={pc3=59, pc1=69, pc2=72}}, duration_s=6.092, search_qps_change_vs_idle_pct=-71.06, search_p95_idle_ms=2.72}

## Index freshness

{mean_submit_to_ack_ms=125.6, max_ms=27.0, markers=5, mean_ms=22.0}

## Resources per phase and node

| Phase | Node | mean process CPU | mean host CPU | max heap MB | net rx MB/s | net tx MB/s | docs MB | index MB |
|---|---|---|---|---|---|---|---|---|
| setup | pc1 | 0.0 | 0.01 | 426 | 0.0 | 0.0 | 157.85 | 25.38 |
| setup | pc2 | 0.0 | 0.03 | 338 | 0.0 | 0.0 | 179.89 | 25.46 |
| setup | pc3 | 0.0 | 0.05 | 539 | 0.0 | 0.0 | 168.03 | 25.42 |
| setup | coordinator | 0.01 | 0.05 | 69 | 0.0 | 0.0 | 0.0 | 0.0 |
| setup | gateway | 0.0 | 0.04 | 77 | 0.0 | 0.0 | 0.0 | 0.0 |
| pipeline | pc1 | 0.33 | 0.54 | 483 | 265.25 | -666.73 | 89.11 | 25.38 |
| pipeline | pc2 | 0.2 | 0.33 | 526 | -647.92 | 142.49 | 88.07 | 25.46 |
| pipeline | pc3 | 0.32 | 0.53 | 580 | -561.2 | -635.04 | 124.83 | 25.42 |
| pipeline | coordinator | 0.01 | 0.1 | 123 | 2.24 | 167.02 | 0.0 | 0.0 |
| pipeline | gateway | 0.0 | 0.1 | 79 | 2.25 | 168.0 | 0.0 | 0.0 |
| catch-up | pc1 | 0.36 | 0.55 | 528 | 0.0 | 0.0 | 89.11 | 25.38 |
| catch-up | pc2 | 0.19 | 0.34 | 645 | 0.0 | 0.0 | 88.07 | 25.46 |
| catch-up | pc3 | 0.39 | 0.63 | 275 | 0.0 | 0.0 | 124.83 | 25.42 |
| catch-up | coordinator | 0.01 | 0.13 | 127 | 0.0 | 0.0 | 0.0 | 0.0 |
| catch-up | gateway | 0.02 | 0.1 | 79 | 0.0 | 0.0 | 0.0 | 0.0 |
| search-c4-r1 | pc1 | 0.07 | 0.17 | 728 | -167.81 | 18.0 | 116.95 | 25.38 |
| search-c4-r1 | pc2 | 0.03 | 0.1 | 680 | 10.39 | 19.82 | 139.11 | 25.46 |
| search-c4-r1 | pc3 | 0.06 | 0.19 | 615 | 9.31 | 19.9 | 144.17 | 25.42 |
| search-c4-r1 | coordinator | 0.01 | 0.23 | 145 | 26.97 | 2.55 | 0.0 | 0.0 |
| search-c4-r1 | gateway | 0.07 | 0.23 | 182 | 26.98 | 2.55 | 0.0 | 0.0 |
| search-c4-r2 | pc1 | 0.06 | 0.11 | 733 | 12.73 | 20.9 | 116.95 | 25.38 |
| search-c4-r2 | pc2 | 0.03 | 0.07 | 664 | 11.53 | 21.8 | 139.11 | 25.46 |
| search-c4-r2 | pc3 | 0.05 | 0.1 | 655 | 10.66 | 22.79 | 144.17 | 25.42 |
| search-c4-r2 | coordinator | 0.01 | 0.24 | 96 | 29.39 | 2.79 | 0.0 | 0.0 |
| search-c4-r2 | gateway | 0.07 | 0.23 | 182 | 29.38 | 2.79 | 0.0 | 0.0 |
| search-c4-r3 | pc1 | 0.06 | 0.1 | 729 | 11.53 | 18.99 | 116.95 | 25.38 |
| search-c4-r3 | pc2 | 0.03 | 0.06 | 681 | 10.49 | -158.89 | 139.11 | 25.46 |
| search-c4-r3 | pc3 | 0.05 | 0.09 | 657 | 9.78 | 20.72 | 144.17 | 25.42 |
| search-c4-r3 | coordinator | 0.01 | 0.28 | 144 | 24.84 | 2.35 | 0.0 | 0.0 |
| search-c4-r3 | gateway | 0.07 | 0.28 | 170 | 24.82 | 2.35 | 0.0 | 0.0 |
| search-c16-r1 | pc1 | 0.14 | 0.21 | 722 | 44.54 | 73.84 | 116.95 | 25.38 |
| search-c16-r1 | pc2 | 0.09 | 0.12 | 698 | 41.06 | 78.16 | 139.11 | 25.46 |
| search-c16-r1 | pc3 | 0.14 | 0.22 | 674 | 38.09 | -89.79 | 144.17 | 25.42 |
| search-c16-r1 | coordinator | 0.01 | 0.58 | 66 | -68.6 | 9.44 | 0.0 | 0.0 |
| search-c16-r1 | gateway | 0.25 | 0.58 | 180 | -68.66 | 9.43 | 0.0 | 0.0 |
| search-c16-r2 | pc1 | 0.15 | 0.22 | 727 | 45.97 | -102.65 | 116.95 | 25.63 |
| search-c16-r2 | pc2 | 0.09 | 0.13 | 675 | -136.5 | 79.72 | 139.11 | 25.46 |
| search-c16-r2 | pc3 | 0.14 | 0.21 | 683 | 38.97 | 83.75 | 144.17 | 25.4 |
| search-c16-r2 | coordinator | 0.01 | 0.57 | 120 | 108.3 | 9.91 | 0.0 | 0.0 |
| search-c16-r2 | gateway | 0.24 | 0.56 | 178 | 108.25 | 9.91 | 0.0 | 0.0 |
| search-c16-r3 | pc1 | 0.15 | 0.22 | 753 | 47.23 | 78.28 | 116.95 | 25.63 |
| search-c16-r3 | pc2 | 0.1 | 0.13 | 653 | 43.55 | -96.24 | 139.11 | 25.46 |
| search-c16-r3 | pc3 | 0.15 | 0.22 | 651 | -138.23 | -92.43 | 144.17 | 25.4 |
| search-c16-r3 | coordinator | 0.01 | 0.56 | 148 | -68.52 | 10.08 | 0.0 | 0.0 |
| search-c16-r3 | gateway | 0.24 | 0.57 | 182 | 102.48 | 9.38 | 0.0 | 0.0 |
| mixed | pc1 | 0.45 | 0.64 | 706 | -629.03 | -672.66 | 177.12 | 33.84 |
| mixed | pc2 | 0.19 | 0.28 | 711 | 250.83 | 211.38 | 173.15 | 33.59 |
| mixed | pc3 | 0.44 | 0.61 | 661 | 166.41 | 136.22 | 222.49 | 33.68 |
| mixed | coordinator | 0.01 | 0.34 | 68 | 22.55 | 148.82 | 0.0 | 0.0 |
| mixed | gateway | 0.12 | 0.35 | 158 | 22.62 | 149.5 | 0.0 | 0.0 |
| freshness | pc1 | 0.1 | 0.19 | 599 | 29.6 | 41.03 | 197.87 | 33.97 |
| freshness | pc2 | 0.04 | 0.06 | 432 | 22.51 | 36.18 | 237.88 | 33.77 |
| freshness | pc3 | 0.1 | 0.2 | 438 | 15.49 | 29.18 | 222.49 | 33.68 |
| freshness | coordinator | 0.01 | 0.21 | 80 | 0.18 | 0.17 | 0.0 | 0.0 |
| freshness | gateway | 0.09 | 0.27 | 110 | 0.19 | 0.17 | 0.0 | 0.0 |
| end | pc1 | 0.01 | 0.05 | 604 | 0.0 | 0.0 | 197.87 | 33.97 |
| end | pc2 | 0.0 | 0.02 | 438 | 0.0 | 0.0 | 237.88 | 33.77 |
| end | pc3 | 0.01 | 0.03 | 449 | 0.95 | 1.24 | 241.72 | 33.68 |
| end | coordinator | 0.0 | 0.09 | 86 | 0.41 | 0.17 | 0.0 | 0.0 |
| end | gateway | 0.0 | 0.09 | 110 | 0.35 | 0.17 | 0.0 | 0.0 |
