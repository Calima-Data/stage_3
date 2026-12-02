# Node-by-task matrix, run matrix-A-pilot-3proc-20261202-214209

Design A. Each row is one application worker; the coordinator and the gateway are supporting infrastructure and do not appear. Task tokens identify the claims in the coordinator's event log (`events.json`); request IDs appear in the gateway's `access.csv` and in the worker's counters.

| Worker | Host | Ingestion (book, task token) | Indexing (book, task token) | Search (request ID) |
|---|---|---|---|---|
| local-w1 | LAPTOP-AJIV34T3 / 127.0.0.1 | 9347729, `5b18f0d4-dd41-4e95-90f3-c138810d7973` | 9347729, `e2ce4469-c5b9-4a12-b6a7-75237781fbe3` | `matrix-A-pilot-3proc-20261202-214209-q1` |
| local-w2 | LAPTOP-AJIV34T3 / 127.0.0.1 | 9347730, `bfddbc5a-2476-440f-8112-d56e8e4a728b` | 9347730, `f24e862e-6e10-4090-8d46-5a96f21f1a30` | `matrix-A-pilot-3proc-20261202-214209-q2` |
| local-w3 | LAPTOP-AJIV34T3 / 127.0.0.1 | 9347731, `0ce5d8aa-ea54-48ac-90f1-c8d9e0d769cd` | 9347731, `f038f202-56a7-446c-8196-1920eef723ca` | `matrix-A-pilot-3proc-20261202-214209-q0` |
