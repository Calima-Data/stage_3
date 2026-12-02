# Design decisions — Stage 3

Each entry states the decision, the alternatives considered and why this one was taken. The rule
throughout was to take the simplest option that meets the assignment and can be demonstrated on
lab machines without administrator rights.

## D1. One worker program with three roles

**Decision.** A single `worker.jar` contains ingestion, indexing and search. `ROLES` sets what a worker
does at start, and `PUT /internal/admin/roles` (through the coordinator, `tools.jar roles`) changes it
while it runs.

**Why.** The assignment requires that any worker can take on any task "using the deployed software
and its assignment or configuration mechanism, without source changes". With one program the
property holds by construction, and the node-by-task matrix (`tools.jar matrix`) demonstrates it by
giving each worker in turn the only ingest and index roles.

**Alternative.** Three service jars as in Stage 2, deployed on every machine. It multiplies processes
and ports per machine and makes "the same worker takes another role" a different process starting.

## D2. Our own coordinator and gateway instead of Consul and Nginx

**Decision.** The coordinator keeps the registry and runs active health checks every second; the
gateway polls the registry's ready pool every 500 ms and routes round-robin. Together they play the
roles of Consul, Consul Template and Nginx in the assignment's example.

**Why.** They are two Java processes, like the rest of the system: nothing to install, no administrator
rights, identical on Windows and Linux lab machines, and every state change is recorded with a
timestamp, which the discovery trace and the fault tests need. The assignment states that other
discovery, checking or routing mechanisms are acceptable.

**Cost.** The coordinator and the gateway are single processes: the cluster still depends on them
(D9). Running two gateways behind DNS or a virtual IP would remove the gateway as a single point of
failure; it was not needed for the comparison and is listed as remaining work.

## D3. Pull-based work queue with tokens and leases

**Decision.** Workers ask the coordinator for work (`POST /tasks/claim`). A claim returns a fresh token
and a lease; every completion must carry the current token. A worker declared dead by the health
checks has its claims released at once; a lease (120 s) is the fallback for a worker that is alive
but stuck.

**Why.** It is the Stage 2 Control Module turned inside out: the state machine and its guarantees
(each step recorded after it is confirmed, idempotent steps) are kept, but no central thread has to
call each worker. Releasing claims on death gives task takeover in about three seconds, and the
token makes a late completion harmless, which is the general fix for correction 2 of the review.

## D4. Documents stored twice, on distinct nodes, under their checksum

**Decision.** The ingesting worker stores the book locally and copies it to one peer chosen by the
coordinator; the task becomes INGESTED with both holders listed. Indexers read the book locally or
from a holder over HTTP and check its SHA-256.

**Why.** It needs no shared or network file system and no manual copying, and one node loss leaves
every document readable. Content-addressed file names mean two attempts can never overwrite each
other.

**Limit.** There is no automatic re-replication: after a permanent node loss, documents on it have one
copy left. The integrity check reports under-replicated documents.

## D5. Design A: a full local index per search replica, fed by an ordered update log

**Decision.** Indexers append each book's update (metadata and term frequencies, gzip-compressed) to
the coordinator's index log, which assigns the next version in the same transaction that marks the
task INDEXED. Each search replica follows the log and applies batches in one SQLite transaction
together with the new version.

**Why.** It reuses the Stage 2 datamart unchanged, keeps queries fully local, and gives a precise
visibility rule (a replica includes exactly the updates up to its version). A new replica needs no
file copy: it replays the log.

**Readiness rule.** Ready when every update published more than `READY_MAX_AGE_MS` (5 s) ago is
applied. A replica that is catching up stays out of the routing pool; one that loses the coordinator
keeps serving its last state (availability before freshness), which its health report shows.

## D6. Design B: a Hazelcast index partitioned by term, embedded in the workers

**Decision.** Three maps (`postings` term→posting list, `books` id→metadata with a near cache,
`index-state` version), each with one synchronous backup. An update runs entry processors on the
owners of the book's term partitions, then writes the metadata, which is the publication point;
search ignores postings of books without metadata.

**Why.** It is the assignment's example B with the least machinery: Hazelcast is a library, members
find each other through the coordinator's registry (TCP-IP join), and partition placement, backups
and rebalancing come from the platform. Entry processors are the distributed computation: the update
of each posting list runs where the data is, and every worker reports how many it executed as owner
and as backup.

**Tuning.** Failure detection is reduced from Hazelcast's default 60 s to 5 s without heartbeats, and
the operation timeout to 4 s, so that a lost member is noticed inside the measurement window.

## D7. One ranking implementation for both designs and for the reference

**Decision.** `core/SearchLogic` contains the query semantics; each design only implements the small
`IndexView` interface (postings of a term, metadata of books, counts). The expected answers are
computed with the same code over an in-memory index.

**Why.** The assignment requires checking query equivalence against the same logical index state
before comparing speed. With one implementation, any difference can only come from the index
contents, which is exactly what the equivalence check is meant to detect.

## D8. Fault injection: a supervised controlled stop

**Decision.** Each worker runs under a supervisor. `POST /internal/admin/halt?down_ms=` makes the worker
halt at once (no cleanup, like a crash) and the supervisor restarts it after the requested time.

**Why.** It is a real loss of the node's application process, repeatable with exact timing, so paired
runs of both designs are comparable and the runner needs nobody at the keyboard. A network
disconnection (unplugging the cable) is also supported (`FAULT=manual`) and is the one shown in the
video, labelled as such.

## D9. What the cluster still depends on

| Component | If it stops | Both designs |
|---|---|---|
| Gateway | Public search unavailable (workers still answer internally) | Yes |
| Coordinator | No new tasks, no routing-table changes, A replicas stop receiving updates; searches continue with the last pool and index | Yes |
| Hazelcast data (B) | Losing more members at once than backups loses the partitions they held, until books are re-indexed | B only |
| Infrastructure machine | Gateway, coordinator and Gutenberg stand-in together | Yes |

## D10. Measurement choices

- Result cache **off** in every benchmark of both designs, so each query reaches the index.
- Fixed corpus (80 real books replayed to any number of IDs) served by the stand-in; fixed query set
  (`workload/queries.txt`, seed 42) mostly drawn from the course client's word list.
- Closed-loop clients for throughput and latency (warm-up, measurement window, three repetitions);
  open-loop fixed rate during fault tests, so that failures appear as failed requests.
- Freshness measured with probe books whose unique term appears in no other book.
- Scaling configurations: 1 (baseline), 2, 3 and 4 worker machines, same parameters; several processes
  on one machine are reported as process scaling.
