<div class="cover" markdown="1">

# Search Engine Project

<p class="subtitle">Stage 3: Building and Evaluating a Distributed Search Cluster</p>

| | |
|---|---|
| **Course** | Big Data, Grado en Ciencia e Ingeniería de Datos, Universidad de Las Palmas de Gran Canaria |
| **Academic year** | 2026/2027 |
| **Group** | Calima Data |
| **Members** | Abdelaziz Choukri Mohamed (42247957Q)<br>Guillermo Oltra Rodriguez (49497939F)<br>Jose Jesus Perez Suarez (42421772C)<br>Livingstone Amanfo Ofori |
| **Repository** | https://github.com/Calima-Data/stage_3 |
| **Video** | `<unlisted YouTube link>` |

</div>

<!-- TOC -->

> **Status of the numbers.** Sections 1 to 4 describe the system as delivered. The figures and tables of
> sections 5 and 6 currently come from the **pilot runs** in `results/pilot/` (one laptop, several worker
> processes: process scaling). They validate every experiment end to end. The lab runs replace them:
> `python scripts/plot_results.py` regenerates `results/figures/tables.md` from `results/runs/`, and every
> table below names the run IDs it comes from.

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

The exact hosts, IP addresses, process IDs, heap sizes and thread counts of every run are recorded in its
`environment.json`. Physical computers and worker processes are reported separately in every table.

### 2.2 Interchangeable workers: the node-by-task matrix

`tools.jar matrix` gives each worker in turn the only `ingest` and `index` roles through the deployed role
mechanism, submits one book, and records the claim tokens of the ingestion and the indexing it performed;
then it sends searches through the gateway with known request IDs and records the worker that served each.
Supporting processes do not appear: they never execute application tasks.

**Table 1.** Node-by-task matrix (pilot; the lab version lists one row per worker machine). Tokens are the
first 8 characters of the claim tokens in each run's `events.json`; request IDs are `<run_id>-qN` and appear in
the gateway's `access.csv` and in each worker's counters.

| Design | Worker | Ingestion: book · task token | Indexing: book · task token | Search: request ID | Run |
|---|---|---|---|---|---|
| A | local-w1 | 9347729 · `5b18f0d4` | 9347729 · `e2ce4469` | `…-q1` | `matrix-A-pilot-3proc-20261202-214209` |
| A | local-w2 | 9347730 · `bfddbc5a` | 9347730 · `f24e862e` | `…-q2` | `matrix-A-pilot-3proc-20261202-214209` |
| A | local-w3 | 9347731 · `0ce5d8aa` | 9347731 · `f038f202` | `…-q0` | `matrix-A-pilot-3proc-20261202-214209` |
| B | local-w1 | 9348612 · `b2b49c10` | 9348612 · `ec05b77d` | `…-q2` | `matrix-B-pilot-3proc-20261202-215652` |
| B | local-w2 | 9348613 · `e27f3c7e` | 9348613 · `b6c39412` | `…-q0` | `matrix-B-pilot-3proc-20261202-215652` |
| B | local-w3 | 9348614 · `5e415b78` | 9348614 · `5f50d13a` | `…-q1` | `matrix-B-pilot-3proc-20261202-215652` |

Every worker performed every task with the deployed software, its role mechanism changing between rows.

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

**Table 2.** Discovery trace under 20 requests/s (pilot), in milliseconds from each action. *Registry* is the
coordinator's health-check decision, *gateway* the change in its routing table, *served* the first request
answered by that worker.

| Step | Design | Registry | Gateway | Served | Requests failed | Run |
|---|---|---|---|---|---|---|
| New instance joins (search role assigned) | A | ready after 997 | routes after 1 187 | first after 1 246 | 0 of 651 | `trace-A-pilot-3proc-20261202-214213` |
| | B | 989 | 1 241 | 1 254 | 0 of 718 | `trace-B-pilot-3proc-20261202-215654` |
| Instance stops and leaves the pool | A | removed after 1 808 | stops routing after 1 811 | — | | |
| | B | 1 807 | 1 810 | — | | |
| Recovered instance serves again (restart planned at 15 000) | A | ready at 17 023 | 17 462 | 17 585 | | |
| | B | 19 939 | 20 075 | 20 505 | | |

No request failed in either trace: the gateway retried each request that reached the stopped instance on a
ready one before the registry removed it. Changes propagate from the registry to the gateway in under
500 ms (its refresh period). The recovered A replica is ready two seconds after its JVM starts, the time to
apply the updates it missed; the B member needs five, the time to rejoin the Hazelcast cluster and receive
partitions.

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
  coordinator, which therefore does more work in A. Both are reported as resources of the design.

### 4.3 Configurations

| Configuration | Worker machines | Worker processes | Notes |
|---|---|---|---|
| Baseline `1node` | 1 | 1 | No replica on a second machine: a scaling baseline, not a valid cluster deployment |
| `2nodes` | 2 | 2 | Minimum valid deployment: every service on two machines |
| `3nodes` | 3 | 3 | |
| `4nodes` | 4 | 4 | Also used for the fault tests |

The pilot used the same four steps as worker processes on one laptop (`pilot-1proc` … `pilot-3proc`).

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
restarts it 40 s later. The video also shows a **network disconnection** (cable unplugged) run with
`FAULT=manual`, labelled as such. Availability (failed requests, seconds with no successful answer, latency
per window) and integrity (documents and updates acknowledged before and during the fault, reconciled with
what the nodes hold after recovery, and the query set against the reference) are reported separately.

### 4.6 Reproducing

The commands, in order, are in [GUIA_LABORATORIO.md](GUIA_LABORATORIO.md) and the README; every run writes
`results/runs/<run_id>/` and a line in `results/runs/index.csv`.

## 5. Results

> All numbers in this section are **pilot** results: up to three worker processes and every supporting process
> on one laptop (Windows 11, JDK 17), so they show process scaling over a shared CPU and loopback network.
> Network transfer is not counted on loopback, and B's remote accesses cost far less than on a LAN. They are
> kept to show that each experiment works and what to look for; the lab runs replace them.

### 5.1 Query equivalence

Before any speed comparison, each ready backend answered the 99 distinct queries of the set; every backend of
every run matched the reference exactly, in number of matches and in the first ten books and their order
(`equivalence.json` of each bench run, e.g. 99/99 on each of the three replicas of
`bench-A-pilot-3proc-20261202-213912` and on each of the three members of `bench-B-pilot-3proc-20261202-215417`).

### 5.2 Ingestion and indexing

**Table 3.** 200 books (completion points: last INGESTED, last INDEXED).

| Design | Worker processes | Ingestion docs/s | Indexing docs/s | Indexing postings/s | Run |
|---|---|---|---|---|---|
| A | 1 | 41.4 | 30.1 | 226 876 | `bench-A-pilot-1proc-20261202-213255` |
| A | 2 | 29.6 | 27.2 | 204 898 | `bench-A-pilot-2proc-20261202-213603` |
| A | 3 | 29.9 | 27.2 | 204 564 | `bench-A-pilot-3proc-20261202-213912` |
| B | 1 | 35.7 | 24.7 | 185 628 | `bench-B-pilot-1proc-20261202-214835` |
| B | 2 | 19.2 | 15.8 | 119 259 | `bench-B-pilot-2proc-20261202-215125` |
| B | 3 | 17.0 | 13.1 | 98 864 | `bench-B-pilot-3proc-20261202-215417` |

On one CPU, more processes cannot add throughput, so the pilot only shows the cost of each design's write
path. In A an indexer sends one compressed update to the log and is done; the copying is done later, by every
replica. In B an indexer waits for about 271 entry processors per book, each applied on an owner and then on a
backup; with more members more of them cross process boundaries, and indexing slows from 24.7 to 13.1
documents per second. Whether B's write path scales on separate machines is the first question for the lab.

### 5.3 Search on an idle cluster

![Figure 3.](../results/pilot/figures/search_qps_c16.png)

**Figure 3.** Successful queries per second with 16 closed-loop clients, mean ± sd of 3 repetitions.

**Table 4.** Search with 16 clients (4 clients in `results/pilot/figures/tables.md`). No errors or timeouts.

| Design | Worker processes | qps | mean ms | p95 ms | max ms | Run |
|---|---|---|---|---|---|---|
| A | 1 | 3 458 ± 105 | 4.63 | 7.11 | 45.4 | `bench-A-pilot-1proc-20261202-213255` |
| A | 2 | 3 253 ± 133 | 4.92 | 7.73 | 60.1 | `bench-A-pilot-2proc-20261202-213603` |
| A | 3 | 3 184 ± 53 | 5.02 | 7.78 | 79.2 | `bench-A-pilot-3proc-20261202-213912` |
| B | 1 | 7 068 ± 65 | 2.26 | 3.31 | 36.3 | `bench-B-pilot-1proc-20261202-214835` |
| B | 2 | 5 096 ± 18 | 3.14 | 4.67 | 33.2 | `bench-B-pilot-2proc-20261202-215125` |
| B | 3 | 4 180 ± 61 | 3.82 | 5.77 | 37.4 | `bench-B-pilot-3proc-20261202-215417` |

B answers from memory and is faster than A's SQLite reads at every step, but it loses throughput with every
member added, because a growing share of each query's posting lists lives in another process. A's replicas
are independent, so A stays flat on one CPU and should grow with machines in the lab. The cache was off in
both designs.

### 5.4 Search while indexing

**Table 5.** The same 16 clients while 150 more books are ingested and indexed (only requests sent while the
pipeline was running count).

| Design | Worker processes | qps | change vs idle | p95 ms | Run |
|---|---|---|---|---|---|
| A | 1 | 2 302 | −33 % | 12.6 | `bench-A-pilot-1proc-20261202-213255` |
| A | 3 | 1 058 | −67 % | 43.4 | `bench-A-pilot-3proc-20261202-213912` |
| B | 1 | 4 253 | −40 % | 8.0 | `bench-B-pilot-1proc-20261202-214835` |
| B | 3 | 365 | −91 % | 172.4 | `bench-B-pilot-3proc-20261202-215417` |

The Stage 2 review asked us not to call search independent of writes, and these numbers show why. Search
remains available in both designs, but writes slow it down. In A every replica applies every update, so three
replicas triple the apply work competing for the same CPU. In B the entry processors run on the same
partition threads that serve the queries' lookups, and the drop is the largest measured.

### 5.5 Index freshness

**Table 6.** Time from "update acknowledged by the coordinator" to a correct answer from **every** ready backend
(5 probe books per run).

| Design | Worker processes | Mean ms | Max ms | Runs |
|---|---|---|---|---|
| A | 1 / 2 / 3 | 134 / 97 / 148 | 174 / 128 / 167 | `bench-A-pilot-*` |
| B | 1 / 2 / 3 | 5 / 9 / 16 | 7 / 11 / 21 | `bench-B-pilot-*` |

In A, visibility waits for the slowest replica's next log poll (every 200 ms) and its apply; in B the metadata
write itself publishes the book to every member. After a burst, A replicas needed 6.7 to 12.6 s to apply the
whole backlog (`replica_catch_up_ms_after_last_index`), while serving the previous version within the 5 s
readiness rule.

### 5.6 Resources

**Table 7.** Data held per worker at the end of each run (pilot, about 350 books).

| Design | Worker processes | Index per worker | Index, whole cluster | Documents per worker |
|---|---|---|---|---|
| A | 1 / 2 / 3 | 96 MB on disk (SQLite) | 96 / 192 / 303 MB | 235 / 235 / 147–166 MB |
| B | 1 / 2 / 3 | 41 / 41 / 27.5 MB in RAM (owned + backup) | 41 / 83 / 83 MB | 235 / 235 / 145–170 MB |

A stores a full copy per replica; B stores every entry twice in total, however many members there are, but in
RAM: heap in use at the end of the runs was 245 to 420 MB per B member against 25 to 245 MB per A worker.
During the 16-client search phase each A worker used 16–17 % of the host's CPU with three processes, each B
worker 14–15 %, and the gateway 15–19 %. Per-node CPU, heap, network and data sizes for every phase are in each run's `resources.csv` and
`summary.md`.

### 5.7 Fault tests

![Figure 4.](../results/pilot/figures/chaos_chaos-one-node-B-pilot-3proc-20261202-220937.png)

**Figure 4.** Design B, one worker process stopped at 15 s and restarted by its supervisor 20 s later, under
30 searches/s. Every request succeeded.

**Table 8.** Faults with 3 worker processes, search at 30 requests/s, 300 books submitted 2 s before the fault.
Fault type: controlled process stop, restart after 20 s.

| Design | Scenario | Failed requests | p95 during / max ms | Stops routing / declared dead / tasks taken over (ms after fault) | Serves again (ms) | Integrity | Run |
|---|---|---|---|---|---|---|---|
| A | one node | 0 | 14.7 / 560 | 748 / 3 045 / 4 tasks at 3 058–3 121 | 50 617 | no loss | `chaos-one-node-A-pilot-3proc-20261202-220532` |
| A | two nodes (limit) | 0 | 6.5 / 481 | 718 / 2 973 / 7 tasks at 2 981–3 081 | 52 918 | no loss | `chaos-two-nodes-A-pilot-3proc-20261202-220724` |
| B | one node | 0 | **1 276 / 3 042** | 746 / 2 991 / 4 tasks at 3 038–3 441 | **25 653** | no loss | `chaos-one-node-B-pilot-3proc-20261202-220937` |
| B | two nodes (limit) | 1 | 36.4 / 968 | 819 / 2 854 / 8 tasks at 2 872–2 972 | 25 568 | **59 books lost from the index** (RAM); no document lost | `chaos-two-nodes-B-pilot-3proc-20261202-221106` |

- **Availability.** Both designs kept answering through every fault; the one failed request of B's limit test
  happened while two of three members were leaving together. The gateway stops routing to a stopped worker
  within 0.75 s, on the first failed request and before the registry (2 s), and retries that request elsewhere.
- **Latency during a fault.** A's answers are local, so the survivors' latency did not move. In B every query
  whose terms live on the lost member waits until Hazelcast promotes the backups (detection 0.35 s and promotion
  0.7 s in the pilot's worker logs), so p95 rose to 1.3 s and the slowest query took 3 s.
- **Recovery.** A recovered replica must apply every update it missed (about 300 books here) before it is ready:
  50 s after the fault for 20 s of downtime. A recovered B member is ready as soon as it rejoins (25 s).
- **Task takeover.** In every run the victims' claims were released when they were declared dead (about 3 s) and
  other workers claimed them within 0.1 s; all 400 books ended INDEXED, none twice.
- **Integrity.** No acknowledged document was lost in any run: the stopped nodes' disks survived, and documents
  ingested during the fault have a single copy until re-replication exists (55 to 216 of 400
  *under-replicated*, decision D4). A replicas lost nothing, because each keeps its index on disk. B with one
  backup lost 59 books' entries when two of three members stopped together, which both the integrity check and
  the query check detected; `recover-index` re-indexed every book from the datalake in 26 s and the queries
  matched the reference again (`recover-B-pilot-3proc-20261202-221230`).

Two earlier fault runs exposed defects that were fixed before these runs: B survivors failing their health
checks during partition migration (a `/health` serialization error) and the gateway giving up after two dead
backends. They are kept in `results/pilot/superseded/` with an explanation.

## 6. Design choice

> Provisional, from the pilot. The lab runs decide; the criteria and the experiments that would change the
> choice are stated below.

**Recommendation for the tested workload: design A, complete local index copies.** The workload is a search
service that must keep answering while books are added and machines fail, and design A is the one whose search
behaviour does not depend on other machines:

1. **Stable latency through node loss.** With one or two of three workers stopped, A's p95 stayed at 7–15 ms
   and no request failed (Table 8); B's p95 rose to 1.3 s while backups were promoted.
2. **No index loss beyond the declared tolerance.** A's two-node limit test lost nothing; B's lost 59 books'
   entries and needed a 26 s rebuild. For search, A tolerates the loss of every replica but one; B tolerates
   `HZ_BACKUPS` members.
3. **Throughput that should grow with machines.** A's queries never leave the replica; B's lose throughput with
   each member added (Figure 3), even over loopback.
4. **Cheaper indexing.** An A indexer publishes one update to the log; B's write path slowed with each member
   (Table 3) and degraded concurrent search the most (Table 5).

**What A costs, and where B wins.**

- *Storage*: a full index per replica, three times B's cluster-wide footprint at three replicas (Table 7).
- *Freshness*: updates appear within about 150 ms in A against 5–20 ms in B (Table 6).
- *Recovery*: a returning A replica replays everything it missed before serving (50 s against 25 s).
- *Coordinator*: A's index log lives there; while it is down, A replicas serve but receive no new updates.
- *Speed at small scale*: one in-memory member answers twice as many queries as SQLite (Table 4).

**Limits of the evidence.** Process scaling on one host shares CPU, memory and disk between replicas, and
loopback hides network cost, which favours B's remote lookups and penalises A's parallel applies. The corpus
(about 350 books, 96 MB of index) fits easily in RAM, and the cache was off in both designs.

**What would change the decision.**

- *A freshness requirement* of tens of milliseconds: B.
- *An index larger than one machine's disk or memory*: B, the only design that partitions the index.
- *Lab latency during faults*: if B's p95 during a member loss falls to A's level on real machines (for example
  because with more members each loss affects fewer partitions), the latency argument weakens.
- *Lab scaling*: if B's search throughput grows with real machines instead of falling, B wins on speed.
- *A write-heavy workload*: A's per-replica apply cost would dominate; Tables 3 and 5 should be repeated with
  larger update bursts.

**Remaining work.** Re-replication of under-replicated documents after a node loss; a second gateway and a
replicated coordinator, which both designs still depend on; log compaction or snapshots, so that a new A
replica does not replay the whole log; and, for B, two backups, which the same runs would compare.

## Appendix A. Stage 2 review: corrections

| Finding | Correction | Evidence |
|---|---|---|
| A rebuild could erase a book committed after its pre-lock source list | No rebuild from a list remains. Replicas of design A replay an ordered log; design B re-indexes by requeuing tasks. Neither deletes a book it did not replace | `DesignEquivalenceTest` |
| An expired ingestion owner could overwrite the winner's files before its completion was rejected | Documents are stored under their content checksum, and the coordinator records which checksum was acknowledged; completions need the current token | `DocumentStoreTest`, `TaskStoreTest` |
| The control request parser could change numeric IDs or fail on boundaries | Exact integers only (1.5 and "12" are rejected), and ranges are walked with a `long` | `BookIdsTest` |
| Java 17 response bodies could outlast the declared timeout | One deadline covers connection, headers and body | `HttpDeadlineTest` |
| Report: Search independent of writes | Measured, not assumed: section 5.4 reports search with and without concurrent indexing for both designs | `bench`, phase *mixed* |
