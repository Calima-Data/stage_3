# Comparison tables

Scale axis: worker processes on one machine (process scaling). Every cell names its run ID.

## Ingestion and indexing

| Design | Scale | Ingestion docs/s | Indexing docs/s | Indexing postings/s | End to end s | Run |
|---|---|---|---|---|---|---|
| A | 1 | 41.43 | 30.13 | 226876 | 6.97 | `bench-A-pilot-1proc-20261202-213255` |
| A | 2 | 29.6 | 27.21 | 204898 | 7.68 | `bench-A-pilot-2proc-20261202-213603` |
| A | 3 | 29.94 | 27.17 | 204564 | 7.57 | `bench-A-pilot-3proc-20261202-213912` |
| B | 1 | 35.73 | 24.65 | 185628 | 8.4 | `bench-B-pilot-1proc-20261202-214835` |
| B | 2 | 19.22 | 15.84 | 119259 | 12.88 | `bench-B-pilot-2proc-20261202-215125` |
| B | 3 | 17.03 | 13.13 | 98864 | 15.52 | `bench-B-pilot-3proc-20261202-215417` |

## Search on an idle cluster (mean ± sd over repetitions)

| Design | Scale | Clients | qps | mean ms | p95 ms | max ms | errors | timeouts | Run |
|---|---|---|---|---|---|---|---|---|---|
| A | 1 | 4 | 1711.91 ± 240.2 | 2.36 ± 0.36 | 3.52 ± 0.91 | 36.63 | 0 | 0 | `bench-A-pilot-1proc-20261202-213255` |
| A | 1 | 16 | 3458.05 ± 104.86 | 4.63 ± 0.14 | 7.11 ± 0.32 | 45.43 | 0 | 0 | `bench-A-pilot-1proc-20261202-213255` |
| A | 2 | 4 | 1470.85 ± 300.2 | 2.79 ± 0.61 | 4.23 ± 1.34 | 24.46 | 0 | 0 | `bench-A-pilot-2proc-20261202-213603` |
| A | 2 | 16 | 3252.65 ± 133.24 | 4.92 ± 0.2 | 7.73 ± 0.41 | 60.07 | 0 | 0 | `bench-A-pilot-2proc-20261202-213603` |
| A | 3 | 4 | 1443.8 ± 369.72 | 2.91 ± 0.87 | 4.38 ± 1.77 | 25.21 | 0 | 0 | `bench-A-pilot-3proc-20261202-213912` |
| A | 3 | 16 | 3184.4 ± 53.47 | 5.02 ± 0.09 | 7.78 ± 0.21 | 79.22 | 0 | 0 | `bench-A-pilot-3proc-20261202-213912` |
| B | 1 | 4 | 2550.22 ± 359.72 | 1.58 ± 0.24 | 2.41 ± 0.84 | 25.97 | 0 | 0 | `bench-B-pilot-1proc-20261202-214835` |
| B | 1 | 16 | 7067.76 ± 64.57 | 2.26 ± 0.02 | 3.31 ± 0.07 | 36.34 | 0 | 0 | `bench-B-pilot-1proc-20261202-214835` |
| B | 2 | 4 | 1969.02 ± 416.36 | 2.09 ± 0.5 | 3.26 ± 1.26 | 20.94 | 0 | 0 | `bench-B-pilot-2proc-20261202-215125` |
| B | 2 | 16 | 5096.49 ± 18.25 | 3.14 ± 0.01 | 4.67 ± 0.04 | 33.17 | 0 | 0 | `bench-B-pilot-2proc-20261202-215125` |
| B | 3 | 4 | 1638.02 ± 376.37 | 2.54 ± 0.67 | 3.93 ± 1.66 | 23.77 | 0 | 0 | `bench-B-pilot-3proc-20261202-215417` |
| B | 3 | 16 | 4180.42 ± 61.02 | 3.82 ± 0.06 | 5.77 ± 0.13 | 37.37 | 0 | 0 | `bench-B-pilot-3proc-20261202-215417` |

## Search while indexing, freshness and equivalence

| Design | Scale | qps while indexing | change vs idle | p95 ms while indexing | Freshness mean / max ms | Equal to reference | Run |
|---|---|---|---|---|---|---|---|
| A | 1 | 2301.53 | -33.44 % | 12.58 | 133.8 / 174.0 | True | `bench-A-pilot-1proc-20261202-213255` |
| A | 2 | 1572.95 | -51.64 % | 22.29 | 97.0 / 128.0 | True | `bench-A-pilot-2proc-20261202-213603` |
| A | 3 | 1058.19 | -66.77 % | 43.36 | 148.4 / 167.0 | True | `bench-A-pilot-3proc-20261202-213912` |
| B | 1 | 4253.4 | -39.82 % | 8.0 | 5.0 / 7.0 | True | `bench-B-pilot-1proc-20261202-214835` |
| B | 2 | 1150.03 | -77.43 % | 50.64 | 9.4 / 11.0 | True | `bench-B-pilot-2proc-20261202-215125` |
| B | 3 | 364.92 | -91.27 % | 172.38 | 15.6 / 21.0 | True | `bench-B-pilot-3proc-20261202-215417` |

## Fault tests

| Design | Scenario | Losses | Limit test | Failed requests | Longest outage s | p95 ms during | Lost docs | Index books missing | Equal to reference | Run |
|---|---|---|---|---|---|---|---|---|---|---|
| A | one-node | 1 | False | 0 | 0 | 14.67 | 0 | 0 | True | `chaos-one-node-A-pilot-3proc-20261202-220532` |
| A | two-nodes | 2 | True | 0 | 0 | 6.53 | 0 | 0 | True | `chaos-two-nodes-A-pilot-3proc-20261202-220724` |
| B | one-node | 1 | False | 0 | 0 | 1276.44 | 0 | 0 | True | `chaos-one-node-B-pilot-3proc-20261202-220937` |
| B | two-nodes | 2 | True | 1 | 0 | 36.42 | 0 | 59 | False | `chaos-two-nodes-B-pilot-3proc-20261202-221106` |
