# Node-by-task matrix, run matrix-B-pilot-3proc-20261202-215652

Design B. Each row is one application worker; the coordinator and the gateway are supporting infrastructure and do not appear. Task tokens identify the claims in the coordinator's event log (`events.json`); request IDs appear in the gateway's `access.csv` and in the worker's counters.

| Worker | Host | Ingestion (book, task token) | Indexing (book, task token) | Search (request ID) |
|---|---|---|---|---|
| local-w1 | LAPTOP-AJIV34T3 / 127.0.0.1 | 9348612, `b2b49c10-31c4-44d7-b272-38e1c194daeb` | 9348612, `ec05b77d-5640-4519-a7b7-94e1d77efd8f` | `matrix-B-pilot-3proc-20261202-215652-q2` |
| local-w2 | LAPTOP-AJIV34T3 / 127.0.0.1 | 9348613, `e27f3c7e-29d6-4bef-8dfd-6d093f52d370` | 9348613, `b6c39412-4571-428f-ab81-17f00b3bb887` | `matrix-B-pilot-3proc-20261202-215652-q0` |
| local-w3 | LAPTOP-AJIV34T3 / 127.0.0.1 | 9348614, `5e415b78-7bdd-4e84-aee7-52eb1eb71675` | 9348614, `5f50d13a-e251-462d-9ce7-79edc748014c` | `matrix-B-pilot-3proc-20261202-215652-q1` |
