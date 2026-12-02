# Superseded pilot runs

These fault runs were made before two fixes that the pilot itself revealed, and are kept only as
evidence of that process. The report uses the runs in `results/pilot/runs/` made after the fixes.

- **Design B, `chaos-one-node-B-...-215731`**: the surviving workers' `GET /health` failed while
  Hazelcast recorded partition migrations (a live `subList` view of a changing list broke the JSON
  writer, `ConcurrentModificationException`), so the coordinator removed every worker from the search
  pool for about 20 s (633 failed requests). Fixed in `HazelcastIndex.describe()` (copy of the list)
  and `WorkerApp` (`/health` answers with the essentials if a detail cannot be written).
- **All designs**: the gateway tried at most 2 backends per request, so right after two of three
  machines failed together a request could hit both dead ones (5 failed requests in each
  `two-nodes` run). The gateway now tries up to 3 (`MAX_ATTEMPTS`).
