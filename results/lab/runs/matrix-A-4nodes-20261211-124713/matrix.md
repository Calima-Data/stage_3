# Node-by-task matrix, run matrix-A-4nodes-20261211-124713

Design A. Each row is one application worker; the coordinator and the gateway are supporting infrastructure and do not appear. Task tokens identify the claims in the coordinator's event log (`events.json`); request IDs appear in the gateway's `access.csv` and in the worker's counters.

| Worker | Host | Ingestion (book, task token) | Indexing (book, task token) | Search (request ID) |
|---|---|---|---|---|
| pc1 | PC-1423 / 10.22.146.87 | 9293234, `bede3c3b-7826-4cdc-bfd1-e787246dd53b` | 9293234, `7919a503-44ef-447a-a7c8-09bb2064ca43` | `matrix-A-4nodes-20261211-124713-q0` |
| pc2 | PC-1427 / 10.22.146.91 | 9293235, `996cb950-177b-478a-810a-ebac37e89bdf` | 9293235, `4229f24b-124d-4579-a12f-da9e631697ba` | `matrix-A-4nodes-20261211-124713-q1` |
| pc3 | PC-1416 / 10.22.146.80 | 9293236, `8f8c5d22-490a-466d-8a8e-e03a199e9a69` | 9293236, `c0e198ff-40a0-43b5-919b-94fa1111e6fd` | `matrix-A-4nodes-20261211-124713-q2` |
| pc4 | PC-1426 / 10.22.146.90 | 9293237, `e906d0e0-b874-4691-8e17-8e16ac471c1b` | 9293237, `c547690c-e855-43d0-90ad-9225bcacccc7` | `matrix-A-4nodes-20261211-124713-q3` |
