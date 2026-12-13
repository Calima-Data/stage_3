# Stage 3: A Distributed Search Cluster — Calima Data

Search Engine Project · Big Data · Grado en Ciencia e Ingeniería de Datos · ULPGC

The Stage 2 search engine, now running on a cluster of lab machines. Every application worker can
ingest, index and search; each task runs on at least two machines; a registry with health checks
and a gateway route queries to ready instances only. Two designs that differ in **where the index
lives and how updates reach search** are deployed, measured under the same workload, and broken on
purpose to compare availability and data integrity.

- **Demonstration video:** `<add the unlisted YouTube link here>` — *[Stage 3] Search Engine Project – Calima Data (ULPGC)*
- **Report:** [docs/REPORT.md](docs/REPORT.md) (PDF in the virtual campus)
- **Design decisions:** [docs/DECISIONS.md](docs/DECISIONS.md)
- **Lab procedure, step by step (Spanish):** [docs/PASOS_LABORATORIO.md](docs/PASOS_LABORATORIO.md) (the one used in the lab session; [docs/GUIA_LABORATORIO.md](docs/GUIA_LABORATORIO.md) is the generic version)
- **Results of the lab session (11 Dec 2026):** [results/lab/](results/lab/), tables in [results/lab/figures/tables.md](results/lab/figures/tables.md)

## Contents

1. [What changed from Stage 2](#what-changed-from-stage-2)
2. [Architecture](#architecture)
3. [The two designs](#the-two-designs)
4. [Prerequisites and versions](#prerequisites-and-versions)
5. [Build](#build)
6. [Deploy on the lab machines](#deploy-on-the-lab-machines)
7. [Run the experiments](#run-the-experiments)
8. [API: public routes and internal endpoints](#api-public-routes-and-internal-endpoints)
9. [Configuration](#configuration)
10. [Results and run IDs](#results-and-run-ids)
11. [Development on one machine](#development-on-one-machine)
12. [Stage 2 review: corrections](#stage-2-review-corrections)
13. [Repository layout](#repository-layout)

## What changed from Stage 2

| Stage 2 (one machine) | Stage 3 (cluster) |
|---|---|
| Three service jars plus a Control Module | One `worker.jar` that can ingest, index and search; roles are configuration, changeable at run time |
| The Control Module pushed each step to a service | Workers **pull** tasks from the coordinator: claim with a token and a lease, report with the token |
| One datalake folder shared on disk | Each node stores documents locally; every document is kept on **2 nodes** and read over HTTP |
| One SQLite datamart shared by all processes | **A:** a full SQLite copy per search replica, fed by a versioned update log. **B:** a Hazelcast index in the RAM of all workers |
| Clients called a Search replica directly | A **gateway** routes `/search` to instances that pass **readiness checks**, discovered through a **registry** |
| Failure tests crashed processes on one host | Controlled stops (and cable disconnections) of whole worker machines under load |

The search semantics are unchanged: AND matching, `author`/`language`/`year` filters, BM25 ranking with
`book_id` tie-break, stable pagination, the same tokenizer and metadata rules.

## Architecture

```
                         clients (browser, curl, the course's load-test.jar)
                                         |
                       public API  GET /search  /search/filters  /books/{id}  /documents/{w1+w2}
                                         v
   INFRASTRUCTURE MACHINE   +---------------------------+        +------------------------------+
   (supporting processes,   |  Gateway  :8080 (admin    |  poll  |  Coordinator  :7000          |
    not workers)            |  :8081). Round-robin over |<-------|  - work queue (SQLite)       |
                            |  READY backends, ejects a |  pool  |  - registry + health checks  |
                            |  failing one, tries up to 3|        |  - index log (design A)      |
                            +------------+--------------+        +--------------+---------------+
                                         |  GET /search (internal)              ^  register, claim, complete
                                         v                                      |  GET /health every 1 s
   WORKER MACHINES   +-------------------+------+   +--------------------------+------+   +------ ... ---+
   (one per PC)      | worker-1  :7100           |   | worker-2  :7100                 |   | worker-N     |
                     |  roles: ingest,index,     |   |  roles: ingest,index,search     |   |              |
                     |         search            |   |                                 |   |              |
                     |  datalake (local disk) <--+---+--> copies of documents (2/doc)  |   |              |
                     |  index: A = SQLite copy   |   |  index: A = SQLite copy         |   |              |
                     |         B = Hazelcast member <=====> Hazelcast member  <=========>|   |              |
                     |  supervisor (restarts)    |   |  supervisor                     |   |              |
                     +---------------------------+   +---------------------------------+   +--------------+
                                         ^
                     Gutenberg stand-in :7900 on the infrastructure machine (same corpus for every run)
```

**Supporting infrastructure** (one machine): the **coordinator** (work queue, service registry with
active health checks, design A's index log) and the **gateway** (public API, routing). They are
not application workers and never ingest, index or search. The Gutenberg stand-in serves the fixed
benchmark corpus.

**Application workers** (one per machine): the same `worker.jar`, started by a small **supervisor**
that restarts it after a controlled stop. Each worker pulls tasks for the roles it holds:

- **Ingestion**: claim a PENDING book, download it, split header and body, store it locally under its
  checksum, copy it to one peer chosen by the coordinator, then report the holders. The book becomes
  INGESTED only when both copies exist.
- **Indexing**: claim an INGESTED book (never earlier), read it locally or from a holder over HTTP,
  check the checksum, build the update, publish it the design's way, report it.
- **Search**: answer `/search`, `/search/filters`, `/books/{id}` from the design's index, only while ready.

**Coordination.** Every claim carries a fresh token and a lease. A completion is accepted only with
the current token, so a worker that lost its claim can never overwrite the worker that took over.
The coordinator checks every worker each second: two failed checks remove it from the search pool;
three declare it dead and **release its claims at once**, so another worker takes its tasks over in
seconds. A restarted worker registers again, catches up, and rejoins when its readiness check passes.

## The two designs

| | **A: complete local index copies** | **B: distributed in-memory index (Hazelcast)** |
|---|---|---|
| Index placement | A full SQLite index on every search replica | One index split by term into 271 partitions over the RAM of all workers |
| Index replication | One copy per search replica (N copies) | Each partition has 1 backup on another member (`HZ_BACKUPS`) |
| Update propagation | Indexer appends a versioned update to the coordinator's **index log**; every replica applies the log in order | Indexer runs entry processors on the partition owners, then writes the book's metadata |
| When a search sees an update | When that replica has applied the update's version | As soon as the metadata write returns (all replicas at once) |
| Readiness | Applied every update older than 5 s (`READY_MAX_AGE_MS`) | Member of the cluster and able to read the shared index |
| Query computation | Entirely local to the replica | Posting lists fetched from their owners (one `getAll`), ranking on the receiving worker |
| Cost | Disk and apply work × N replicas; log at the coordinator | RAM × (1 + backups) spread over the members; network per query |
| Still depends on | Coordinator (new updates, readiness); gateway | Coordinator (tasks); gateway; a majority of the Hazelcast data |

Documents (datalake) are handled the same way in both designs, so the comparison isolates the index.

## Prerequisites and versions

| What | Version | Where |
|---|---|---|
| JDK | **17** or later (tested with Temurin 17.0.20) | every machine |
| Maven | 3.9 (tested 3.9.6) | the machine that builds the jars |
| Python | 3.10+, with `matplotlib` | only to draw the figures and for the one-machine cluster script |
| Libraries | Javalin 6.1.3, Gson 2.11, SQLite JDBC 3.46.1.3, **Hazelcast 5.5.0** (embedded) | inside the jars |

No installation with administrator rights is needed: Hazelcast is a library inside `worker.jar`, and
the coordinator and gateway are plain Java processes. Ports: 7000 (coordinator), 8080 and 8081
(gateway), 7900 (Gutenberg stand-in) on the infrastructure machine; 7100 (worker) and 5701
(Hazelcast, design B) on each worker machine. They must be reachable between the lab machines.

## Build

```bash
mvn clean package            # builds and tests everything (about 1 minute)
mvn clean package -DskipTests
```

Executable jars: `coordinator/target/coordinator.jar`, `gateway/target/gateway.jar`,
`worker/target/worker.jar`, `tools/target/tools.jar`.

## Deploy on the lab machines

Clone the repository **on each machine's local disk** (not a network or synced folder: the
datalake and SQLite need a local file system), build it or copy the four jars, and pick one
machine as the **infrastructure machine**; write down its IP (`INFRA`).

**1. Infrastructure machine** (one terminal each, from the repository folder):

```bash
java -jar tools/target/tools.jar fetch-corpus                       # once: the 80 real books, ~45 MB
java -jar tools/target/tools.jar mock                                # Gutenberg stand-in, :7900
java -DCONFIG=deploy/designA/coordinator.properties -jar coordinator/target/coordinator.jar
java -DCONFIG=deploy/designA/gateway.properties -jar gateway/target/gateway.jar
```

**2. Every worker machine** (one worker per machine):

```bash
java -DCONFIG=deploy/designA/worker.properties -jar worker/target/worker.jar supervise INFRA_HOST=<INFRA>
```

**3. Check** from the infrastructure machine: `java -jar tools/target/tools.jar status`. Every
worker must appear with its machine's IP, `alive=true` and `pool=true`.

**Design B** is the same with `designB` in the three `-DCONFIG` paths. Stop every process
(Ctrl+C) before switching designs. Workers find their Hazelcast peers through the coordinator;
start them a few seconds apart. If the lab network needs it, list the members explicitly with
`HZ_MEMBERS=<ip1>:5701,<ip2>:5701,...` on each worker.

The full procedure, with the order of the experiments, timings and what to film, is in
[docs/GUIA_LABORATORIO.md](docs/GUIA_LABORATORIO.md).

### How the lab session was actually run

In the session of 11 December 2026 a laptop on the lab network (by cable) was the infrastructure
machine and four lab PCs were the workers (hosts and IPs in section 2.1 of the report). To avoid typing
on five machines, each PC ran a small agent, [scripts/lab/agent-template.ps1](scripts/lab/agent-template.ps1),
started once with `irm http://<INFRA>:8000/pcN.txt | iex`. The agent downloads a JDK and the lab
package from the infrastructure machine (`python -m http.server 8000`), then polls
`http://<INFRA>:8000/control/pcN.txt` every 2 s and starts the design-A or design-B worker, or stops it,
when that file says `A`, `B` or `off`. [scripts/lab/run_design.sh](scripts/lab/run_design.sh) then ran
every experiment of one design unattended, changing the number of workers through those control files;
its logs are in `results/lab/driver-logs/`. [scripts/lab/video_A.ps1](scripts/lab/video_A.ps1) and
[video_B.ps1](scripts/lab/video_B.ps1) are the guided demonstrations filmed for the video, and
[build_video.py](scripts/lab/build_video.py) assembled it. Exact steps: [docs/PASOS_LABORATORIO.md](docs/PASOS_LABORATORIO.md).

## Run the experiments

All experiments are commands of `tools.jar`, run on the infrastructure machine. Each one writes
`results/runs/<run_id>/` and appends a line to `results/runs/index.csv`.

```bash
L="java -jar tools/target/tools.jar"
$L status                                              # workers, roles, readiness, routing pool
$L matrix LABEL=4nodes                                 # node-by-task matrix (every worker ingests, indexes, searches)
$L trace LABEL=4nodes                                  # an instance joins, one fails and leaves, it recovers and serves
$L bench LABEL=4nodes                                  # ingestion, indexing, search, mixed load, freshness, resources
$L chaos LABEL=4nodes SCENARIO=one-node                # one worker machine down under load
$L chaos LABEL=4nodes SCENARIO=two-nodes               # two down together
$L chaos LABEL=4nodes SCENARIO=one-node FAULT=manual   # unplug a cable when told (for the video)
$L integrity                                           # reconcile documents and index with what was acknowledged
$L recover-index                                       # design B after a limit test: index the lost books again
$L roles WORKER=<id> ROLES=search                      # change a worker's roles at run time
```

Main parameters (defaults in brackets): `bench`: `BOOKS` [300], `EXTRA_BOOKS` [200],
`CONCURRENCY` [4,16], `REPS` [3], `WARMUP_S` [5], `WINDOW_S` [20], `MARKERS` [5].
`chaos`: `SCENARIO`, `FAULT` [halt], `DOWN_S` [40], `BEFORE_S` [20], `AFTER_S` [30], `RATE` [40 req/s],
`BASE_BOOKS` [150], `INGEST_BOOKS` [300, submitted 2 s before the fault], `VICTIMS` [the last workers by name].

The course's load-testing client also works against the gateway:
`java -jar workload/course-client/load-test.jar http://<INFRA>:8080` (it calls `/documents/<w1>+<w2>`).
The jar distributed in the virtual campus fails on JDK 17 (`NoClassDefFoundError: sun/misc/IOUtils`);
the one in this repository is recompiled from the course's unchanged JDK 9+ source, see
[workload/course-client/README.md](workload/course-client/README.md).

## API: public routes and internal endpoints

| Public route (gateway :8080) | Internal endpoint (worker :7100) | Translation |
|---|---|---|
| `GET /search?q=&author=&language=&year=&offset=&limit=` | `GET /search?...` | none |
| `GET /search/filters` | `GET /search/filters` | none |
| `GET /books/{id}` | `GET /books/{id}` | none |
| `GET /documents/{w1+w2+...}` | `GET /search?q=w1 w2&limit=10` | path to query; `+` becomes a space |

Responses carry `X-Request-Id` (given or generated), `X-Backend` (the worker that answered) and
`X-Index-Version`. The search contract is the Stage 2 one ([stage_2 api/openapi.yaml](https://github.com/Calima-Data/stage_2)).

Not public: worker health (`GET /health`), document transfer (`/internal/docs/...`), administration
(`/internal/admin/roles|halt|reset`, with `X-Admin-Token`), Hazelcast placement (`/internal/hz/...`);
coordinator routes (`/workers`, `/registry/search`, `/tasks/...`, `/index-log`, `/events`,
`/evidence/matrix`, `/admin/reset`); gateway admin port 8081 (`/admin/pool`, `/admin/pool-events`,
`/admin/stats`).

## Configuration

Every setting is a `KEY=value` argument, an environment variable, a `-DKEY=value` property, or a line
of the `-DCONFIG=` file, in that order of precedence. The files in `deploy/designA` and
`deploy/designB` are the configurations used for the report.

| Setting | Process | Default | Meaning |
|---|---|---|---|
| `INFRA_HOST` | worker | localhost | Machine of the coordinator and the Gutenberg stand-in |
| `DESIGN` | coordinator, worker | A | `A` or `B`; a worker of the other design is refused |
| `ROLES` | worker | ingest,index,search | Initial roles; change them with `tools.jar roles` |
| `PORT` | all | 7000 / 8080 / 7100 | HTTP port |
| `INGEST_THREADS`, `INDEX_THREADS`, `HTTP_THREADS` | worker | 2, 2, 64 | Threads per task type |
| `DOC_REPLICAS` | coordinator | 2 | Copies of each document on distinct nodes |
| `CHECK_INTERVAL_MS`, `CHECK_TIMEOUT_MS` | coordinator | 1000, 1500 | Health checks |
| `FAIL_THRESHOLD`, `DEAD_THRESHOLD` | coordinator | 2, 3 | Failed checks to leave the pool / to release a worker's tasks |
| `TASK_LEASE_MS`, `MAX_ATTEMPTS` | coordinator | 120000, 8 | Claim lease; attempts before FAILED |
| `POOL_REFRESH_MS`, `EJECT_MS`, `BACKEND_TIMEOUT_MS`, `MAX_ATTEMPTS` | gateway | 500, 3000, 5000, 3 | Routing table refresh, ejection after a failed request, request deadline, backends tried per request |
| `READY_MAX_AGE_MS`, `LOG_POLL_MS` | worker (A) | 5000, 200 | Readiness rule, log polling |
| `HZ_PORT`, `HZ_BACKUPS`, `HZ_MEMBERS`, `HZ_MAX_NO_HEARTBEAT_SECONDS` | worker (B) | 5701, 1, —, 5 | Hazelcast member settings |
| `SEARCH_CACHE_SIZE` | worker | 0 in `deploy/` | Result cache, off in the benchmarks for both designs |
| `SOURCE`, `GUTENBERG_URL_TEMPLATE` | worker | mock | Where books are downloaded from |
| `DATA_DIR` | all | `data/...` | Local data folder |
| `ADMIN_TOKEN` | all | calima-lab | Token of the administrative endpoints |

## Results and run IDs

```
results/
  runs/index.csv                 one line per run: run_id, kind, design, label, hosts, processes, file
  runs/<run_id>/                 raw files of one run: parameters, environment (hosts, threads, versions),
                                 tasks, events, requests.csv, resources.csv, summary.json / summary.md
  expected/books-1-<N>.json      reference answers of the query set
  figures/                       charts drawn by scripts/plot_results.py, each naming its run IDs
```

A run ID is `<kind>-<design>-<label>-<date>-<time>`, for example `bench-A-4nodes-20261210-101500`.
`python scripts/plot_results.py` draws every figure from `results/runs/` and writes
`results/figures/runs_used.csv`, the map from each figure to the run IDs behind it.

**The report's results are in `results/lab/`**, from the lab session of 11 December 2026 (four lab PCs as
workers): `results/lab/runs/` (22 runs and `index.csv`), `results/lab/figures/` (charts, `tables.md`,
`runs_used.csv`, drawn with `python scripts/plot_results.py --results results/lab`) and
`results/lab/driver-logs/`. The per-request logs of the benchmarks (`search_requests.csv`, 26–48 MB each)
are stored gzipped; no script reads them.

Runs under `results/pilot/` were made on one laptop (several worker processes on one computer). They
validate the tooling and are **process scaling**, not cluster results.

## Development on one machine

```bash
python scripts/local_cluster.py up --design A --workers 3 --base C:/tmp/s3   # gateway on :8090 locally
java -jar tools/target/tools.jar bench GATEWAY_URL=http://localhost:8090 LABEL=local
python scripts/local_cluster.py down --base C:/tmp/s3
mvn test                                                                       # 55 tests
```

## Stage 2 review: corrections

| Review finding | Correction in Stage 3 | Regression test |
|---|---|---|
| A rebuild could erase a book committed after its pre-lock source list | No rebuild from a list exists: A replicas replay an ordered log, B re-indexes by requeuing tasks, and neither deletes what it did not replace | `DesignEquivalenceTest` |
| An expired ingestion owner could overwrite the winner's files | Documents are stored under their checksum, and completions need the current claim token | `DocumentStoreTest`, `TaskStoreTest` |
| The control parser could change numeric IDs or fail on boundaries | Strict parser: exact integers only, range walked with a `long` | `BookIdsTest` |
| Java 17 response bodies could outlast the timeout | One deadline for the whole response, on the future that delivers it | `HttpDeadlineTest` |
| Report: "Search is independent of writes" | The benchmark measures search with and without concurrent indexing in both designs and reports the difference | `bench` phase *mixed* |

## Repository layout

```
common/        configuration, HTTP server and client (with deadlines), SQLite, tokenizer, metrics
core/          parser, metadata, index updates, the shared ranking (SearchLogic) and the reference index
coordinator/   work queue, registry and health checks, index log, evidence
gateway/       public API, routing table, ejection and retry, access log
worker/        pipeline threads, document store, design A (LocalReplica), design B (HazelcastIndex), supervisor
tools/         lab tool: Gutenberg stand-in, corpus, matrix, trace, bench, chaos, integrity
deploy/        designA/ and designB/: the configuration of each process
workload/      corpus_ids.txt, queries.txt, words.txt (from the course client)
scripts/       local_cluster.py, make_queries.py, plot_results.py, build_pdf.py; lab/: agent, driver, video
docs/          REPORT.md, DECISIONS.md, GUIA_LABORATORIO.md, PASOS_LABORATORIO.md, figures/
results/       lab/ (the report's results), pilot/ (one-laptop validation)
```
