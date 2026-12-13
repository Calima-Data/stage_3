# Comparison tables

Scale axis: worker machines. Every cell names its run ID.

## Ingestion and indexing

| Design | Scale | Ingestion docs/s | Indexing docs/s | Indexing postings/s | End to end s | Run |
|---|---|---|---|---|---|---|
| A | 1 | 38.32 | 36.11 | 273660 | 8.44 | `bench-A-1node-20261211-125928` |
| A | 2 | 46.81 | 46.03 | 348825 | 6.65 | `bench-A-2nodes-20261211-125551` |
| A | 3 | 58.18 | 59.43 | 450335 | 5.23 | `bench-A-3nodes-20261211-125219` |
| A | 4 | 65.66 | 65.79 | 498529 | 4.66 | `bench-A-4nodes-20261211-124838` |
| B | 1 | 35.24 | 31.05 | 235257 | 9.82 | `bench-B-1node-20261211-134734` |
| B | 2 | 46.18 | 45.66 | 345958 | 6.73 | `bench-B-2nodes-20261211-134430` |
| B | 3 | 56.7 | 53.81 | 407766 | 5.67 | `bench-B-3nodes-20261211-134129` |
| B | 4 | 72.66 | 70.64 | 535270 | 4.32 | `bench-B-4nodes-20261211-133831` |

## Search on an idle cluster (mean ± sd over repetitions)

| Design | Scale | Clients | qps | mean ms | p95 ms | max ms | errors | timeouts | Run |
|---|---|---|---|---|---|---|---|---|---|
| A | 1 | 4 | 1818.4 ± 17.93 | 2.19 ± 0.02 | 2.7 ± 0.04 | 18.26 | 0 | 0 | `bench-A-1node-20261211-125928` |
| A | 1 | 16 | 5305.13 ± 51.7 | 3.01 ± 0.03 | 4.93 ± 0.2 | 46.38 | 0 | 0 | `bench-A-1node-20261211-125928` |
| A | 2 | 4 | 1855.95 ± 55.94 | 2.15 ± 0.06 | 2.73 ± 0.08 | 14.56 | 0 | 0 | `bench-A-2nodes-20261211-125551` |
| A | 2 | 16 | 7141.98 ± 27.92 | 2.24 ± 0.01 | 2.8 ± 0.01 | 50.37 | 0 | 0 | `bench-A-2nodes-20261211-125551` |
| A | 3 | 4 | 1920.77 ± 15.11 | 2.07 ± 0.02 | 2.59 ± 0.02 | 14.5 | 0 | 0 | `bench-A-3nodes-20261211-125219` |
| A | 3 | 16 | 7149.52 ± 102.99 | 2.24 ± 0.03 | 2.75 ± 0.04 | 48.15 | 0 | 0 | `bench-A-3nodes-20261211-125219` |
| A | 4 | 4 | 1914.95 ± 114.89 | 2.09 ± 0.13 | 2.7 ± 0.23 | 44.22 | 0 | 0 | `bench-A-4nodes-20261211-124838` |
| A | 4 | 16 | 7350.85 ± 59.63 | 2.17 ± 0.02 | 2.71 ± 0.02 | 53.95 | 0 | 0 | `bench-A-4nodes-20261211-124838` |
| B | 1 | 4 | 3280.43 ± 114.9 | 1.21 ± 0.04 | 1.49 ± 0.04 | 27.33 | 0 | 0 | `bench-B-1node-20261211-134734` |
| B | 1 | 16 | 10758.05 ± 76.57 | 1.49 ± 0.01 | 1.76 ± 0.02 | 61.27 | 0 | 0 | `bench-B-1node-20261211-134734` |
| B | 2 | 4 | 2853.9 ± 69.98 | 1.4 ± 0.04 | 1.83 ± 0.04 | 22.78 | 0 | 0 | `bench-B-2nodes-20261211-134430` |
| B | 2 | 16 | 8781.45 ± 160.0 | 1.82 ± 0.03 | 2.29 ± 0.07 | 50.54 | 0 | 0 | `bench-B-2nodes-20261211-134430` |
| B | 3 | 4 | 2141.77 ± 119.39 | 1.86 ± 0.11 | 2.62 ± 0.49 | 20.99 | 0 | 0 | `bench-B-3nodes-20261211-134129` |
| B | 3 | 16 | 8115.53 ± 131.42 | 1.97 ± 0.04 | 2.72 ± 0.03 | 47.65 | 0 | 0 | `bench-B-3nodes-20261211-134129` |
| B | 4 | 4 | 2416.87 ± 74.92 | 1.65 ± 0.05 | 2.05 ± 0.03 | 33.05 | 0 | 0 | `bench-B-4nodes-20261211-133831` |
| B | 4 | 16 | 8242.47 ± 91.13 | 1.94 ± 0.02 | 2.35 ± 0.06 | 46.32 | 0 | 0 | `bench-B-4nodes-20261211-133831` |

## Search while indexing, freshness and equivalence

| Design | Scale | qps while indexing | change vs idle | p95 ms while indexing | Freshness mean / max ms | Equal to reference | Run |
|---|---|---|---|---|---|---|---|
| A | 1 | 4152.78 | -21.72 % | 8.83 | 72.0 / 115.0 | True | `bench-A-1node-20261211-125928` |
| A | 2 | 3919.48 | -45.12 % | 6.37 | 144.0 / 173.0 | True | `bench-A-2nodes-20261211-125551` |
| A | 3 | 3598.13 | -49.67 % | 7.24 | 126.2 / 197.0 | True | `bench-A-3nodes-20261211-125219` |
| A | 4 | 3317.67 | -54.87 % | 8.24 | 154.6 / 187.0 | True | `bench-A-4nodes-20261211-124838` |
| B | 1 | 6414.94 | -40.37 % | 7.89 | 5.2 / 7.0 | True | `bench-B-1node-20261211-134734` |
| B | 2 | 2632.95 | -70.02 % | 23.36 | 13.6 / 19.0 | True | `bench-B-2nodes-20261211-134430` |
| B | 3 | 2348.54 | -71.06 % | 24.04 | 22.0 / 27.0 | True | `bench-B-3nodes-20261211-134129` |
| B | 4 | 1645.09 | -80.04 % | 29.06 | 27.6 / 45.0 | True | `bench-B-4nodes-20261211-133831` |

## Fault tests

| Design | Scenario | Losses | Limit test | Failed requests | Longest outage s | p95 ms during | Lost docs | Index books missing | Equal to reference | Run |
|---|---|---|---|---|---|---|---|---|---|---|
| A | one-node | 1 | False | 0 | 0 | 7.41 | 0 | 0 | True | `chaos-one-node-A-4nodes-20261211-130340` |
| A | one-node | 1 | False | 0 | 0 | 6.62 | 0 | 0 | True | `chaos-one-node-A-4nodes-20261211-130630` |
| A | one-node | 1 | False | 2 | 0 | 4.92 | 0 | 0 | True | `chaos-one-node-A-video-20261211-132335` |
| A | three-nodes | 3 | True | 359 | 4 | 6.99 | 0 | 0 | True | `chaos-three-nodes-A-4nodes-20261211-131218` |
| A | two-nodes | 2 | True | 0 | 0 | 8.23 | 0 | 0 | True | `chaos-two-nodes-A-4nodes-20261211-130923` |
| B | one-node | 1 | False | 0 | 0 | 2090.51 | 0 | 0 | True | `chaos-one-node-B-4nodes-20261211-135133` |
| B | one-node | 1 | False | 214 | 4 | 2699.95 | 0 | 0 | True | `chaos-one-node-B-4nodes-20261211-135347` |
| B | one-node | 1 | False | 5 | 0 | 2560.19 | 0 | 0 | True | `chaos-one-node-B-video-20261211-133429` |
| B | three-nodes | 3 | True | 456 | 10 | 4.43 | 0 | 142 | False | `chaos-three-nodes-B-4nodes-20261211-135849` |
| B | two-nodes | 2 | True | 236 | 4 | 2693.26 | 0 | 75 | False | `chaos-two-nodes-B-4nodes-20261211-135600` |
