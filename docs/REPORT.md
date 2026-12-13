<div class="cover" markdown="1">

# Search Engine Project

<p class="subtitle">Stage 3: Building and Evaluating a Distributed Search Cluster</p>

| | |
|---|---|
| **Course** | Big Data, Grado en Ciencia e Ingeniería de Datos, Universidad de Las Palmas de Gran Canaria |
| **Academic year** | 2026/2027 |
| **Group** | Calima Data |
| **Members** | Abdelaziz Choukri Mohamed (42247957Q)<br>Guillermo Oltra Rodriguez (49497939F)<br>Jose Jesus Perez Suarez (42421772C)<br>Livingstone Amanfo Ofori |
| **Repository** | [https://github.com/Calima-Data/stage_3](https://github.com/Calima-Data/stage_3) |
| **Video** | [https://youtu.be/QgwpXSqGTOo](https://youtu.be/QgwpXSqGTOo) |

</div>

<!-- TOC -->

> **Where the numbers come from.** Every table and figure of sections 2, 5 and 6 comes from the **lab
> session of 11 December 2026**: four physical lab computers as workers and one machine for the supporting
> processes (section 2.1). The raw runs are in `results/lab/runs/`, and
> `python scripts/plot_results.py --results results/lab` regenerates `results/lab/figures/` (charts,
> `tables.md` and `runs_used.csv`). Every table names the run IDs it comes from. The earlier one-laptop
> pilot (`results/pilot/`) is kept only as the record of how each experiment was validated. The benchmarks'
> per-request logs (`search_requests.csv`) are stored gzipped.

## 1. Objectives and alternatives

### 1.1 What changed from Stage 2

Stage 2 ran an Ingestion, an Indexing and a Search service and a Control Module on one machine, sharing a
datalake folder and one SQLite datamart. Stage 3 runs the same search engine on a cluster of lab machines:

- **One worker program** replaces the three services. Every worker can ingest, index and search; its roles
  are configuration, and the coordinator changes them while it runs (no restart, no code change).
- **Pull-based coordination** replaces the orchestrator's calls: workers claim tasks with a token and a
  lease, and a completion counts only with the current token.
- **Each node keeps its own documents**, and every document is stored on two nodes and read over HTTP.
  Nothing is shared through a file system.
- **Search goes through a gateway** that routes only to instances whose readiness check passes, in a pool
  discovered through a registry.
- **Two index designs** are deployed and compared; the query semantics (AND matching, filters, BM25,
  stable pagination) and the tokenizer are the Stage 2 ones, now in one shared implementation.

### 1.2 The designs deployed

The two designs differ in **index placement, update propagation and the location of query computation**:

| | **A: complete local index copies** | **B: distributed in-memory index** |
|---|---|---|
| Where the index is | A full SQLite index on every search replica | One Hazelcast index partitioned by term over the RAM of every worker |
| How an update spreads | Appended to a versioned log at the coordinator; every replica applies the log in order | Entry processors on the owners of the book's term partitions, then the metadata write |
| Where a query is computed | Entirely on the replica that receives it | Posting lists fetched from their owners; ranking on the receiving worker |
| Index copies | One per search replica | One owner plus one backup per partition |

Documents are handled identically in both, so the comparison isolates the index.

### 1.3 The decision the comparison addresses

**For the tested workload — a fixed corpus being ingested and indexed while clients search it — which
index design should the cluster adopt?** The criteria are search throughput and tail latency, the cost of
ingestion and indexing, the time until an update is searchable (freshness), memory and storage per node,
and behaviour under node loss, with availability and data integrity judged separately.

## 2. Deployment and coordination

### 2.1 Components and hosts

![Figure 1. Design A.](figures/design_a.svg)

**Figure 1.** Design A: every search replica holds a full SQLite index and follows the coordinator's index log.

![Figure 2. Design B.](figures/design_b.svg)

**Figure 2.** Design B: the index is partitioned by term over the Hazelcast members, each partition with a backup.

| Component | Kind | Hosts | Processes | Internal threads |
|---|---|---|---|---|
| Gateway | Supporting infrastructure | Infrastructure machine | 1 | 128 HTTP threads |
| Coordinator (queue, registry, index log) | Supporting infrastructure | Infrastructure machine | 1 | HTTP threads + 16 health-check threads |
| Gutenberg stand-in | Workload | Infrastructure machine | 1 | — |
| Worker | **Application worker** | One per worker machine (1–4) | 1 per machine, under a supervisor | 2 ingestion, 2 indexing, 64 HTTP; B adds Hazelcast's threads |

**Hosts in the lab.** All machines were on the same wired subnet (10.22.146.0/24) and ran the same JDK
(Temurin 17.0.20), shipped with the package so that no lab installation was needed.

| Machine | Role | Hostname / IP | Cores | RAM | Processes |
|---|---|---|---|---|---|
| Infrastructure | Coordinator, gateway, Gutenberg stand-in, lab tool and load generator | Group laptop / 10.22.146.166 (Ethernet) | 16 | 16 GB | 1 each |
| PC1 | Worker `pc1` | PC-1423 / 10.22.146.87 | 8 | 16 GB | 1 worker under its supervisor |
| PC2 | Worker `pc2` | PC-1427 / 10.22.146.91 | 12 | 32 GB | 1 worker under its supervisor |
| PC3 | Worker `pc3` | PC-1416 / 10.22.146.80 | 8 | 16 GB | 1 worker under its supervisor |
| PC4 | Worker `pc4` | PC-1426 / 10.22.146.90 | 12 | 32 GB | 1 worker under its supervisor |

The four worker machines are not identical (two with 8 cores and two with 12), which matters for the
scaling study: the 1-node configuration is PC1 (8 cores), the second machine is PC2 (12 cores), the third
PC3 (8 cores) and the fourth PC4 (12 cores).

Every lab computer ran a small agent (`scripts/lab/agent-template.ps1`), started once by hand, that
downloads the package and the JDK from the infrastructure machine and keeps the worker in the state the
infrastructure machine publishes: design A, design B or stopped. This let the scaling runs stop and restart
workers without anyone at the lab computers. The agent only starts and stops the worker process; the faults
of section 5.7 are injected by the lab tool as described in section 4.5.

The exact hosts, IP addresses, process IDs, heap sizes and thread counts of every run are recorded in its
`environment.json`. Physical computers and worker processes are reported separately in every table.

### 2.2 Interchangeable workers: the node-by-task matrix

`tools.jar matrix` gives each worker in turn the only `ingest` and `index` roles through the deployed role
mechanism, submits one book, and records the claim tokens of the ingestion and the indexing it performed;
then it sends searches through the gateway with known request IDs and records the worker that served each.
Supporting processes do not appear: they never execute application tasks.

**Table 1.** Node-by-task matrix in the lab, design A, one row per worker machine
(`matrix-A-4nodes-20261211-124713`). Tokens are the first 8 characters of the claim tokens in the run's
`events.json`; request IDs are `<run_id>-qN` and appear in the gateway's `access.csv` and in each worker's counters.

| Worker | Host | Ingestion: book · task token | Indexing: book · task token | Search: request ID |
|---|---|---|---|---|
| pc1 | PC-1423 / 10.22.146.87 | 9293234 · `bede3c3b` | 9293234 · `7919a503` | `…-q0` |
| pc2 | PC-1427 / 10.22.146.91 | 9293235 · `996cb950` | 9293235 · `4229f24b` | `…-q1` |
| pc3 | PC-1416 / 10.22.146.80 | 9293236 · `8f8c5d22` | 9293236 · `c0e198ff` | `…-q2` |
| pc4 | PC-1426 / 10.22.146.90 | 9293237 · `e906d0e0` | 9293237 · `c547690c` | `…-q3` |

Every worker performed every task with the deployed software, its role mechanism changing between rows.
The `matrix` command was not repeated for design B in the lab session; the same evidence comes from
design B's 4-node benchmark (`bench-B-4nodes-20261211-133831`, `tasks.json` and `summary.json`), in which
the four machines ingested 78, 82, 64 and 76 of the 300 books, indexed 73, 92, 61 and 74, and served
40 977 to 40 978 searches each in the last 16-client repetition. The pilot also ran `matrix` for B
(`results/pilot/runs/matrix-B-pilot-3proc-20261202-215652`).

### 2.3 Coordination and state

**Finding and claiming work.** Workers poll `POST /tasks/claim` for the roles they hold. The coordinator
gives the next ready task with a fresh token and a 120 s lease: ingestion takes PENDING books, indexing
takes INGESTED ones. An indexer can therefore receive a book only after both copies of its document exist.

**Reporting completion.** A step is recorded only with the claim's token, in one transaction: INGESTED with
the document's checksum and holders; INDEXED with the version that includes the update (in design A the
append to the index log is part of that same transaction). A repeated report with the same token returns
the first result; a report with an old token is refused (`409 stale_claim`).

**Resuming after failure.** The coordinator checks every worker each second. After three failed checks the
worker is declared dead and its claims are released at once, so another worker takes them over; a worker
that is alive but stuck loses its claim when the lease expires. A restarted worker registers again, and its
supervisor restarts it after a controlled stop.

**A newly assigned worker gets its state without copying files.** Documents are read from any holder over
HTTP (`GET /internal/docs/{id}?sha=`). A new design A replica replays the index log from version 0 and
becomes ready when it has caught up; a new design B member joins the Hazelcast cluster and receives
partitions through migration.

| | Design A | Design B |
|---|---|---|
| Document placement and durability | Local disk of the ingesting worker and of one peer (2 copies); content-addressed | Same |
| Index placement and replication | Full copy on each search replica; the log is the source of truth | 271 partitions per map spread over the members, 1 synchronous backup each |
| When a search sees an update | When the replica that answers has applied the update's version | When the indexer's metadata write returns, on every member |
| Readiness | Search role, log reachable once, no missing update older than 5 s | Search role, Hazelcast member, shared index readable within 400 ms |
| Still depends on | Coordinator (updates and routing changes), gateway | Coordinator (tasks and routing changes), gateway, a surviving owner or backup of every partition |

### 2.4 Discovery, readiness and routing

The public API is the gateway's: `/search`, `/search/filters`, `/books/{id}` are forwarded unchanged to the
same routes of a worker, and `/documents/{w1+w2}` (the course client's route) is translated to
`/search?q=w1 w2&limit=10`. Health, task, document-transfer and administration endpoints are not public:
they live on the workers' internal routes, the coordinator and the gateway's admin port.

A worker registers as it starts. The coordinator's health checks decide the **ready pool**: a worker joins
on the first check that reports it ready, and leaves on a check that reports it not ready or after two
failed checks. The gateway refreshes its routing table from that pool every 500 ms and, in addition, ejects
a backend for 3 s as soon as a request to it fails, retrying the (read-only) request on the next one, up to three backends per request.

`tools.jar trace` records, under steady traffic, a new search instance joining, an instance stopping and
leaving the pool, and the same instance recovering and serving again:

**Table 2.** Discovery trace in the lab under 20 requests/s, 4 worker machines, in milliseconds from each
action. *Registry* is the coordinator's health-check decision, *gateway* the change in its routing table,
*served* the first request answered by that worker.

| Step | Design | Registry | Gateway | Served | Requests failed | Run |
|---|---|---|---|---|---|---|
| New instance joins (`pc1`, search role assigned) | A | ready after 848 | routes after 1 048 | first after 1 163 | 0 of 877 | `trace-A-4nodes-20261211-124751` |
| | B | 925 | 1 173 | 1 294 | 2 of 949 (timeouts) | `trace-B-4nodes-20261211-133742` |
| Instance (`pc4`) stops and leaves the pool | A | removed after 2 231 | stops routing after 2 239 | — | | |
| | B | 2 204 | 2 208 | — | | |
| Recovered instance serves again (restart planned at 20 000) | A | ready at 29 005 | 29 016 | 29 144 | | |
| | B | 31 932 | 32 180 | 32 428 | | |

In A no request failed: the gateway retried each request that reached the stopped instance on a ready one.
In B two requests sent 0.2–0.3 s after the stop timed out (5 s), because queries whose posting lists lived
on the stopped member waited for Hazelcast to promote the backups (section 5.7). Changes propagate from
the registry to the gateway within its 500 ms refresh period. The recovered A replica became ready 9 s after
its planned restart, the time for the JVM to start and apply the updates it missed; the B member needed
12 s, the time to rejoin the Hazelcast cluster and receive partitions.

## 3. Implementation

| Module | Responsibility | Main classes |
|---|---|---|
| `common` | Configuration, HTTP server conventions, HTTP client with a total deadline, SQLite access, tokenizer, metrics | `Config`, `HttpServers`, `Http`, `Sqlite`, `Tokenizer`, `BookIds`, `SystemMetrics` |
| `core` | Parser, metadata, index updates, the query semantics shared by both designs, the reference index | `GutenbergParser`, `MetadataExtractor`, `BookIndex`, `SearchLogic`, `IndexView`, `MemoryIndex` |
| `coordinator` | Work queue, registry and health checks, index log, evidence | `TaskStore`, `Registry`, `CoordinatorApp` |
| `gateway` | Public API, routing table, ejection and retry, access log | `GatewayApp`, `BackendPool` |
| `worker` | Pipeline threads, document store, design A, design B, supervisor | `Pipeline`, `DocumentStore`, `LocalReplica`, `HazelcastIndex`, `Supervisor` |
| `tools` | The lab tool: stand-in, corpus, matrix, trace, bench, chaos, integrity, reference answers | `Lab`, `Bench`, `Chaos`, `Integrity`, `Reference` |

Design-specific code is confined to two classes behind one interface (`IndexBackend`): `LocalReplica` and
`HazelcastIndex`. Ranking is written once against `IndexView`, so equal index contents give equal answers;
the reference answers use the same code over an in-memory index. The 55 unit and integration tests include
one that builds the same books into design A, a two-member design B and the reference and requires
identical answers, and one regression test for each finding of the Stage 2 review (appendix A).

## 4. Experimental method

### 4.1 Workload and question

The question is the one of section 1.3. The workload, identical for both designs and every scale:

- **Corpus**: 80 real Project Gutenberg books (`workload/corpus_ids.txt`, 54 MB) served by a local
  stand-in, so that runs do not depend on the Internet and both designs index exactly the same text; book
  IDs beyond the 80 replay one of them.
- **Queries**: 100 fixed queries (`workload/queries.txt`, seed 42): 80 drawn like the course's client, one
  or two words of its word list, and 20 content queries. Several are very common words, which match every
  book and are the most expensive queries in both designs.
- **Expected results**: the reference answers (number of matches and first ten books, in order) for the
  same books, computed with the shared ranking code.

### 4.2 Controls

- Same jars, configuration files (`deploy/designA`, `deploy/designB`), corpus, query set, thread counts,
  heap sizes and machines for paired runs. Result cache **off** in both designs.
- Before any speed is compared, every ready backend must give the reference answers (`equivalence.json`).
- Every benchmark starts from an empty cluster (`reset`), so runs are independent.
- The runner runs on the infrastructure machine, with the coordinator and gateway clocks; offsets are
  recorded in `environment.json`.
- Unavoidable differences: design B uses more memory for Hazelcast itself; design A's index log lives on the
  coordinator, which therefore does more work in A. Both are reported as resources of the design. The worker
  machines differ (8 or 12 cores), but each configuration used the same machines in both designs, and the
  designs ran one after the other in the same session (A from 12:47, B from 13:37).
- The load generator and the gateway share the infrastructure machine, so search throughput with 16 clients
  can be bounded by that machine rather than by the workers; section 5.3 discusses where this shows.

### 4.3 Configurations

| Configuration | Worker machines | Worker processes | Notes |
|---|---|---|---|
| Baseline `1node` | 1 | 1 | No replica on a second machine: a scaling baseline, not a valid cluster deployment |
| `2nodes` | 2 | 2 | Minimum valid deployment: every service on two machines |
| `3nodes` | 3 | 3 | |
| `4nodes` | 4 | 4 | Also used for the fault tests |

In the lab the configurations ran from 4 down to 1 worker machine, stopping PC4, then PC3, then PC2 between
benchmarks; each benchmark starts by clearing the cluster, so the order does not carry state over. The pilot
used the same steps as worker processes on one laptop (`pilot-1proc` … `pilot-3proc`).

### 4.4 Measurements and windows

| Measure | How | Completion point / window |
|---|---|---|
| Ingestion | Stored documents per second for books 1..BOOKS (300) | From submission to the last INGESTED |
| Indexing | Indexed documents and postings per second | From the first index claim to the last INDEXED |
| Search | Closed loop, 4 and 16 clients, random query from the set | 5 s warm-up, 20 s window, 3 repetitions; qps, mean, p95, max, errors, timeouts (5 s) |
| Search while indexing | Same load while 200 more books are ingested and indexed | Only requests sent while the pipeline is running |
| Freshness | 5 probe books with a unique term; time from "INDEXED acknowledged" to the first correct answer from **each** ready backend | Worst backend per probe |
| Resources | Every node sampled once a second: process and host CPU, heap, host network bytes, document and index size | Per phase of the run |
| Recovery | See section 4.5 | Per fault run |

### 4.5 Fault scenarios

Every scenario starts from a healthy baseline (150 books indexed, every replica caught up) and keeps an
open-loop search load of 40 requests/s before, during and after the fault. Two seconds before the fault,
300 more books are submitted, so ingestion and indexing are running when the nodes go down.

| Scenario | Victims (4 workers) | Survivors | Declared tolerance | Kind |
|---|---|---|---|---|
| `one-node` (×2) | 1 | 3 | A: 1 (documents); B: 1 (`HZ_BACKUPS=1`) | Within tolerance |
| `two-nodes` | 2 together | 2 | | Beyond the declared tolerance: **limit test** |
| `three-nodes` | 3 together | 1 | | Limit test |

The fault is a **controlled process stop**: the victim's worker halts without cleanup and its supervisor
restarts it 40 s later. Victims are the last workers by name (`pc4`; `pc3`, `pc4`; `pc2` to `pc4`), so `pc1`
survives every scenario. Each design also has a one-node run recorded for the video (label `video`): in
design A it is a **network disconnection** (PC4's cable unplugged, `FAULT=manual`), in design B another
controlled stop. Availability (failed requests, seconds with no successful answer, latency
per window) and integrity (documents and updates acknowledged before and during the fault, reconciled with
what the nodes hold after recovery, and the query set against the reference) are reported separately.

### 4.6 Reproducing

The deployment commands and the experiments, in order, are in the README; every run writes
`results/runs/<run_id>/` and a line in `results/runs/index.csv`. The lab session itself was driven by
`scripts/lab/run_design.sh` (the whole sequence of one design, unattended), with the per-machine agent of
section 2.1; their output is in `results/lab/driver-logs/`.

## 5. Results

> Lab results, 11 December 2026: one to four worker machines (section 2.1), the coordinator, gateway, stand-in
> and load generator on the infrastructure machine. 300 books per benchmark plus 200 during the mixed phase;
> faults with four workers. Charts: `results/lab/figures/`; all tables, with every repetition:
> `results/lab/figures/tables.md`.

### 5.1 Query equivalence

Before any speed comparison, each ready backend answered the 99 distinct queries of the set; every backend of
every lab benchmark matched the reference exactly, in number of matches and in the first ten books and their
order (`equivalence.json` of each bench run: 99/99 on each of the four replicas of
`bench-A-4nodes-20261211-124838` and on each of the four members of `bench-B-4nodes-20261211-133831`).

### 5.2 Ingestion and indexing

![Figure 3.](../results/lab/figures/indexing.png)

**Figure 3.** Indexing throughput by number of worker machines (300 books).

**Table 3.** 300 books (completion points: last INGESTED, last INDEXED).

| Design | Worker machines | Ingestion docs/s | Indexing docs/s | Indexing postings/s | End to end s | Run |
|---|---|---|---|---|---|---|
| A | 1 | 38.3 | 36.1 | 273 660 | 8.44 | `bench-A-1node-20261211-125928` |
| A | 2 | 46.8 | 46.0 | 348 825 | 6.65 | `bench-A-2nodes-20261211-125551` |
| A | 3 | 58.2 | 59.4 | 450 335 | 5.23 | `bench-A-3nodes-20261211-125219` |
| A | 4 | 65.7 | 65.8 | 498 529 | 4.66 | `bench-A-4nodes-20261211-124838` |
| B | 1 | 35.2 | 31.1 | 235 257 | 9.82 | `bench-B-1node-20261211-134734` |
| B | 2 | 46.2 | 45.7 | 345 958 | 6.73 | `bench-B-2nodes-20261211-134430` |
| B | 3 | 56.7 | 53.8 | 407 766 | 5.67 | `bench-B-3nodes-20261211-134129` |
| B | 4 | 72.7 | 70.6 | 535 270 | 4.32 | `bench-B-4nodes-20261211-133831` |

Both write paths scale with machines, and on real machines B's does too, which the one-CPU pilot could not
show (there B slowed with every process). From one to four machines A's indexing rate grows 1.8 times and B's
2.3 times; with one machine B is slower than A (31 against 36 documents per second), with four it is faster
(71 against 66). In A every indexer appends its update to the one log at the coordinator, and every replica
must then apply every update; in B the entry processors run on the owners of the book's partitions, which
spread over more machines as the cluster grows. Neither scales linearly: every book is also copied to a second
machine, every step is a round trip to the coordinator, and one machine serves the whole corpus. With 300
books the runs last 4 to 10 s, so the difference between A and B at four machines (8 %) is within what one
repetition can resolve; the trend with machines is the robust result.

### 5.3 Search on an idle cluster

![Figure 4.](../results/lab/figures/search_qps_c16.png)

**Figure 4.** Successful queries per second with 16 closed-loop clients, mean ± sd of 3 repetitions.

**Table 4.** Search with 16 clients (4 clients in `results/lab/figures/tables.md`). No errors or timeouts.

| Design | Worker machines | qps | mean ms | p95 ms | max ms | Run |
|---|---|---|---|---|---|---|
| A | 1 | 5 305 ± 52 | 3.01 | 4.93 | 46.4 | `bench-A-1node-20261211-125928` |
| A | 2 | 7 142 ± 28 | 2.24 | 2.80 | 50.4 | `bench-A-2nodes-20261211-125551` |
| A | 3 | 7 150 ± 103 | 2.24 | 2.75 | 48.2 | `bench-A-3nodes-20261211-125219` |
| A | 4 | 7 351 ± 60 | 2.17 | 2.71 | 54.0 | `bench-A-4nodes-20261211-124838` |
| B | 1 | 10 758 ± 77 | 1.49 | 1.76 | 61.3 | `bench-B-1node-20261211-134734` |
| B | 2 | 8 781 ± 160 | 1.82 | 2.29 | 50.5 | `bench-B-2nodes-20261211-134430` |
| B | 3 | 8 116 ± 131 | 1.97 | 2.72 | 47.7 | `bench-B-3nodes-20261211-134129` |
| B | 4 | 8 242 ± 91 | 1.94 | 2.35 | 46.3 | `bench-B-4nodes-20261211-133831` |

- **A** gains 35 % from the first to the second machine and then stays at about 7 200–7 350 qps. Its replicas
  share nothing, so the plateau is not in the workers: with 16 closed-loop clients, throughput is clients
  divided by latency, and at 2.2 ms the latency is mostly the round trip through the gateway, which runs on the
  same machine as the clients. The 4-client runs show the same: about 1 900 qps at every scale.
- **B** is fastest with one machine (10 758 qps), when every posting list is local, and loses about 20 %
  when a second machine joins and part of each query's posting lists must be fetched over the network; from
  then on the remote share changes little and throughput stays at 8 100–8 800 qps.
- **Between the designs**, B answers from memory and stays ahead of A's SQLite reads at every scale: by 12 %
  at four machines (8 242 against 7 351 qps, p95 2.35 against 2.71 ms). The cache was off in both.

### 5.4 Search while indexing

![Figure 5.](../results/lab/figures/mixed_effect.png)

**Figure 5.** Change in search throughput while 200 more books are ingested and indexed.

**Table 5.** The same 16 clients while 200 more books are ingested and indexed (only requests sent while the
pipeline was running count; the window lasts 3 to 7 s).

| Design | Worker machines | qps | change vs idle | p95 ms | Run |
|---|---|---|---|---|---|
| A | 1 | 4 153 | −22 % | 8.8 | `bench-A-1node-20261211-125928` |
| A | 2 | 3 919 | −45 % | 6.4 | `bench-A-2nodes-20261211-125551` |
| A | 3 | 3 598 | −50 % | 7.2 | `bench-A-3nodes-20261211-125219` |
| A | 4 | 3 318 | −55 % | 8.2 | `bench-A-4nodes-20261211-124838` |
| B | 1 | 6 415 | −40 % | 7.9 | `bench-B-1node-20261211-134734` |
| B | 2 | 2 633 | −70 % | 23.4 | `bench-B-2nodes-20261211-134430` |
| B | 3 | 2 349 | −71 % | 24.0 | `bench-B-3nodes-20261211-134129` |
| B | 4 | 1 645 | −80 % | 29.1 | `bench-B-4nodes-20261211-133831` |

The Stage 2 review asked us not to call search independent of writes, and both designs confirm it: search
stays available, but writes slow it down. In A every replica applies every update, so the more replicas, the
more apply work runs next to the searches, and p95 stays under 9 ms. In B the entry processors run on the same
partition threads that answer the queries' lookups, on every member: with more than one machine search drops
by 70–80 % and p95 rises to 23–29 ms. This is the largest difference between the designs in normal operation.

### 5.5 Index freshness

**Table 6.** Time from "update acknowledged by the coordinator" to a correct answer from **every** ready backend
(5 probe books per run), and time for every replica to apply the last update of the 300-book burst.

| Design | Worker machines | Freshness mean ms | Freshness max ms | Catch-up after the burst | Runs |
|---|---|---|---|---|---|
| A | 1 / 2 / 3 / 4 | 72 / 144 / 126 / 155 | 115 / 173 / 197 / 187 | 10.0 / 11.8 / 16.8 / 12.6 s | `bench-A-*-20261211-*` |
| B | 1 / 2 / 3 / 4 | 5 / 14 / 22 / 28 | 7 / 19 / 27 / 45 | 34–43 ms | `bench-B-*-20261211-*` |

In A, visibility waits for the slowest replica's next log poll (every 200 ms) and its apply; in B the metadata
write itself publishes the book to every member. After a burst, A replicas need 10 to 17 s to apply the whole
backlog, during which they keep serving the previous versions within the 5 s readiness rule.

### 5.6 Resources

![Figure 6.](../results/lab/figures/storage_per_node.png)

**Figure 6.** Index and documents held per worker at the end of each benchmark.

**Table 7.** Data held per worker at the end of each benchmark (505 books).

| Design | Worker machines | Index per worker | Index, whole cluster | Documents per worker | Heap in use per worker |
|---|---|---|---|---|---|
| A | 1 / 2 / 3 / 4 | 70.3–70.5 MB on disk (SQLite) | 70 / 141 / 211 / 343 MB | 339 MB with 1–2 machines, 158–181 MB with 4 | 37–272 MB |
| B | 1 / 2 / 3 / 4 | 50.7 / 50.7 / 33.7–34.0 / 25.2–25.5 MB in RAM | 51 / 101 / 101 / 101 MB | 339 MB with 1–2 machines, 158–181 MB with 4 | 205–711 MB |

A stores a full copy per replica, so its cluster-wide index grows with every replica; B stores every entry twice
(owner and backup) however many members there are, but in RAM, and its members' heaps were two to three times
A's. One A replica in the 4-node run (pc3) held a 131 MB file for the same 70 MB index: SQLite keeps the pages
freed by an earlier reset in the file. Every document is on two machines in both designs. Per-node CPU, heap,
network and data sizes for every phase are in each run's `resources.csv` and `summary.md`.

### 5.7 Fault tests

![Figure 7.](../results/lab/figures/chaos_chaos-one-node-B-4nodes-20261211-135347.png)

**Figure 7.** Design B, `pc4` stopped at 20 s and restarted by its supervisor 40 s later, under 40 searches/s:
the requests whose terms lived on `pc4` waited for the backups to be promoted.

**Table 8.** Faults with 4 worker machines, search at 40 requests/s, 300 books submitted 2 s before the fault.
Fault type: controlled process stop, restart after 40 s, except the cable run. Times in ms after the fault.

| Design | Scenario | Failed requests (longest outage) | p95 / max during, ms | Stops routing / declared dead / tasks taken over | Serves again | Integrity | Run |
|---|---|---|---|---|---|---|---|
| A | one node | 0 | 7.4 / 1 022 | 1 204 / 2 906 / 3 at 3 525–3 786 | 64 891 | no loss | `chaos-one-node-A-4nodes-20261211-130340` |
| A | one node (repeat) | 0 | 6.6 / 1 004 | 1 198 / 2 973 / 2 at 3 500–3 517 | 63 803 | no loss | `chaos-one-node-A-4nodes-20261211-130630` |
| A | one node, **cable unplugged** | 2 (0 s) | 4.9 / 25 | see below | 88 892 | no loss | `chaos-one-node-A-video-20261211-132335` |
| A | two nodes (limit) | 0 | 8.2 / 2 336 | 1 007–1 203 / 2 981 / 8 at 3 566–4 164 | 64 052–71 777 | no loss | `chaos-two-nodes-A-4nodes-20261211-130923` |
| A | three nodes (limit) | 359 (4 s) | 7.0 / 1 521 | 1 179–1 229 / 2 858 / 12 at 3 742–29 324 | 64 851–70 550 | no loss | `chaos-three-nodes-A-4nodes-20261211-131218` |
| B | one node | 0 | **2 091 / 4 736** | 1 205 / 2 548 / 3 at 3 789–4 908 | 52 187 | no loss | `chaos-one-node-B-4nodes-20261211-135133` |
| B | one node (repeat) | 214 (4 s) | 2 700 / 4 998 | 1 203 / 2 427 / 4 at 3 758–5 491 | 52 138 | no loss | `chaos-one-node-B-4nodes-20261211-135347` |
| B | one node (video) | 5 (0 s) | 2 560 / 4 965 | 1 208 / 2 795 / 4 at 3 768–5 272 | 51 263 | no loss | `chaos-one-node-B-video-20261211-133429` |
| B | two nodes (limit) | 236 (4 s) | 2 693 / 4 988 | 1 178–1 208 / 2 686 / 8 at 3 717–5 750 | 52 478–52 554 | **75 books missing from the index**; no document lost | `chaos-two-nodes-B-4nodes-20261211-135600` |
| B | three nodes (limit) | 456 (10 s) | 4.4 / 70 | 1 182–1 219 / 2 612 / 11 at 3 749–14 778 | 52 478–52 551 | **142 books missing from the index**; no document lost | `chaos-three-nodes-B-4nodes-20261211-135849` |

- **Availability within the declared tolerance.** With one machine lost, A answered every request in both
  runs, with p95 unchanged (7 ms): its answers are local to each replica. B kept answering, but every query
  whose terms lived on the lost member waited until Hazelcast promoted the backups and migrated partitions:
  p95 rose to 2.1–2.7 s and the slowest queries reached the 5 s timeout; in one of its three one-node runs
  214 requests failed in the first 8 s.
- **Limit tests.** With two machines lost together, A still answered every request and lost nothing. B lost
  the entries of 75 books whose partitions had both owner and backup on the two stopped members, which the
  integrity check and the query check detected (1 of 99 queries matched before recovery);
  `recover-index` requeued every book and, 18 s later, all four members held all 450 books and every query
  matched the reference again (`recover-B-4nodes-20261211-135804`). With three of four machines lost, A's
  only survivor took over all ingestion, indexing, log application and search, missed two health checks 20 s
  after the fault and was out of the pool for 3 s: 359 requests failed, but no data was lost. B lost the
  entries of 142 books.
- **Cable disconnection (design A).** The operator unplugged PC4's cable a few seconds before pressing Enter,
  so the run's fault time is late: the gateway ejected `pc4` on a connection timeout and the registry removed
  it and declared it dead 2.7 and 2.4 s *before* the recorded fault (`gateway_pool_events.json`,
  `events.json`), which is why its summary shows `null` detection times. The 2 failed requests were sent in
  that interval; the 3 704 requests sent after them, until the cable was plugged back, all succeeded. When the cable was
  plugged back, `pc4` registered again and served within 0.6 s of reconnection, with all 450 books.
- **Task takeover.** In every run the victims' claims were released when they were declared dead (2.4–3.0 s)
  and other workers claimed them within 0.5–3 s; every book ended INDEXED, none twice.
- **Recovery.** A recovered A replica must apply every update it missed before it is ready: it served again
  64–72 s after the fault, 24–32 s after its restart. A recovered B member is ready as soon as it rejoins:
  51–53 s after the fault, 11–13 s after its restart.
- **Documents.** No acknowledged document was lost in any run: the stopped machines' disks survived, and
  documents ingested during the fault keep a single copy until re-replication exists (9 to 146 of 450
  *under-replicated*, decision D4).

## 6. Design choice

**Recommendation for the tested workload: design A, complete local index copies.** The workload is a search
service that must keep answering while books are added and machines fail, and design A is the one whose
search behaviour does not depend on other machines:

1. **Stable latency through node loss.** With one or two of four machines stopped, A answered every request
   with p95 at 7–8 ms (Table 8); B's p95 rose to 2.1–2.7 s while backups were promoted, and one of its
   one-node runs failed 214 requests.
2. **No index loss beyond the declared tolerance.** A's two- and three-node limit tests lost nothing; B lost
   75 and 142 books' index entries and needed an 18 s rebuild from the datalake. For search, A tolerates the
   loss of every replica but one; B tolerates `HZ_BACKUPS` members at a time.
3. **Search that tolerates writes.** While indexing, A kept p95 under 9 ms and lost 22–55 % of its
   throughput; B lost 70–80 % with p95 at 23–29 ms on more than one machine (Table 5).

**What A costs, and where B wins.**

- *Search speed*: B answers 12 % more queries at four machines (8 242 against 7 351 qps) and up to 46 % more on
  one machine, from memory (Table 4).
- *Indexing at scale*: B's write path scaled better (2.3 against 1.8 times from one to four machines) and was
  8 % faster at four (Table 3).
- *Freshness*: updates appear within 30–45 ms in B against about 150–200 ms in A, and an A replica needs
  10–17 s to absorb a burst (Table 6).
- *Recovery*: a returning A replica replays everything it missed before serving (24–32 s after its restart,
  against 11–13 s for B).
- *Storage*: a full index per replica, 343 MB cluster-wide at four machines against B's 101 MB, though B's is
  in RAM and its members' heaps are two to three times larger (Table 7).
- *Coordinator*: A's index log lives there; while it is down, A replicas serve but receive no new updates.

**Limits of the evidence.** One session, one run per benchmark configuration (three search repetitions each)
and two or three runs per fault scenario: B's one-node failures (0, 214 and 5 requests) show how much a fault
run can vary. The load generator shares the infrastructure machine with the gateway, which likely caps both
designs' search throughput at four machines. The worker machines are not identical (8 or 12 cores). The
corpus (505 books, 70 MB of index) fits easily on one machine, and the cache was off in both designs.

**What would change the decision.**

- *A freshness requirement* of tens of milliseconds: B.
- *An index larger than one machine's disk or memory*: B, the only design that partitions the index.
- *A read-only or rarely updated index on reliable machines*: B's faster search would weigh more, and its
  weaknesses (writes and member loss) less.
- *B with two backups* (`HZ_BACKUPS=2`): it should survive the two-node test; the same runs would show its cost
  in memory and indexing speed.
- *A load generator on its own machine*: would show whether A's search throughput keeps growing beyond two
  machines; until then the throughput comparison at four machines is a lower bound for both designs.

**Remaining work.** Re-replication of under-replicated documents after a node loss; a second gateway and a
replicated coordinator, which both designs still depend on; log compaction or snapshots, so that a new A
replica does not replay the whole log; and, for B, two backups, which the same runs would compare.

**Notes on the lab session.** The course's `load-test.jar` failed in the lab with
`NoClassDefFoundError: sun/misc/IOUtils`: the jar distributed in the virtual campus was compiled from an older
source than the JDK 9+ `Main.java` in the same zip. It is recompiled from that unchanged source in
`workload/course-client/` (see its README), and checked afterwards against a one-machine cluster: 565 requests
and no exceptions in its first minute. No lab result depends on it; the benchmarks use the lab tool's own load generator.

## Appendix A. Stage 2 review: corrections

| Finding | Correction | Evidence |
|---|---|---|
| A rebuild could erase a book committed after its pre-lock source list | No rebuild from a list remains. Replicas of design A replay an ordered log; design B re-indexes by requeuing tasks. Neither deletes a book it did not replace | `DesignEquivalenceTest` |
| An expired ingestion owner could overwrite the winner's files before its completion was rejected | Documents are stored under their content checksum, and the coordinator records which checksum was acknowledged; completions need the current token | `DocumentStoreTest`, `TaskStoreTest` |
| The control request parser could change numeric IDs or fail on boundaries | Exact integers only (1.5 and "12" are rejected), and ranges are walked with a `long` | `BookIdsTest` |
| Java 17 response bodies could outlast the declared timeout | One deadline covers connection, headers and body | `HttpDeadlineTest` |
| Report: Search independent of writes | Measured, not assumed: section 5.4 reports search with and without concurrent indexing for both designs | `bench`, phase *mixed* |
