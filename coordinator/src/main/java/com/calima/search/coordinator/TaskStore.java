package com.calima.search.coordinator;

import com.calima.search.common.Sqlite;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The cluster's work queue and its history, in the coordinator's local SQLite database.
 *
 * <p>Each book is one task that moves {@code PENDING -> INGESTED -> INDEXED}, or ends in {@code FAILED}.
 * Workers <b>pull</b> work: a claim gives one worker the next ready task together with a fresh token
 * and a lease. A step is recorded only when the worker reports it with the token of the current
 * claim, so a worker that lost its claim (its lease expired, or it was declared dead and its tasks
 * were released) can never overwrite the result of the worker that took over.
 *
 * <p>An index task is handed out only in state {@code INGESTED}, which is written after the document
 * is stored on all its holders: an indexer never receives work for a document that is not ready.
 *
 * <p>Design A also keeps here the <b>index log</b>: the ordered, versioned list of index updates that
 * every search replica applies to its own copy. Appending an update and marking its task INDEXED is
 * one transaction, so an acknowledged update always has a version and a version always has its task.
 */
public final class TaskStore {

    public static final String PENDING = "PENDING";
    public static final String INGESTED = "INGESTED";
    public static final String INDEXED = "INDEXED";
    public static final String FAILED = "FAILED";

    /** A claimed task, as returned to the worker. */
    public record Claim(int bookId, String token, String state, int attempts, String sha256, String holders,
                        long headerBytes, long bodyBytes) {
    }

    /** One entry of the index log. */
    public record LogEntry(long version, int bookId, String sha256, long createdAt, byte[] payload) {
    }

    public record LogBatch(long head, List<LogEntry> entries, Long nextAgeMs) {
    }

    /** What a completion found. */
    public enum Outcome { RECORDED, DUPLICATE, STALE }

    public record IndexOutcome(Outcome outcome, long version) {
    }

    private final Sqlite db;
    private final long leaseMs;
    private final int maxAttempts;
    private final long retryBaseMs;
    private final long retryMaxMs;

    public TaskStore(Sqlite db, long leaseMs, int maxAttempts, long retryBaseMs, long retryMaxMs) throws SQLException {
        this.db = db;
        this.leaseMs = leaseMs;
        this.maxAttempts = maxAttempts;
        this.retryBaseMs = retryBaseMs;
        this.retryMaxMs = retryMaxMs;
        db.write(c -> {
            Sqlite.execute(c, "CREATE TABLE IF NOT EXISTS tasks ("
                    + "book_id INTEGER PRIMARY KEY, state TEXT NOT NULL, attempts INTEGER NOT NULL DEFAULT 0,"
                    + "total_retries INTEGER NOT NULL DEFAULT 0, claims INTEGER NOT NULL DEFAULT 0,"
                    + "next_attempt_at INTEGER NOT NULL DEFAULT 0, owner TEXT, token TEXT,"
                    + "lease_expires_at INTEGER NOT NULL DEFAULT 0, last_error TEXT, queued_at INTEGER NOT NULL,"
                    + "ingest_claimed_at INTEGER, ingested_at INTEGER, ingest_worker TEXT, ingest_token TEXT,"
                    + "holders TEXT, sha256 TEXT, header_bytes INTEGER, body_bytes INTEGER,"
                    + "index_claimed_at INTEGER, indexed_at INTEGER, index_worker TEXT, index_token TEXT,"
                    + "postings INTEGER, words INTEGER, version INTEGER)");
            Sqlite.execute(c, "CREATE INDEX IF NOT EXISTS tasks_ready ON tasks (state, next_attempt_at)");
            Sqlite.execute(c, "CREATE INDEX IF NOT EXISTS tasks_owner ON tasks (owner)");
            Sqlite.execute(c, "CREATE TABLE IF NOT EXISTS index_log ("
                    + "version INTEGER PRIMARY KEY AUTOINCREMENT, book_id INTEGER NOT NULL, sha256 TEXT NOT NULL,"
                    + "created_at INTEGER NOT NULL, worker_id TEXT NOT NULL, bytes INTEGER NOT NULL, payload BLOB NOT NULL)");
            Sqlite.execute(c, "CREATE TABLE IF NOT EXISTS events ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT, at INTEGER NOT NULL, kind TEXT NOT NULL, worker_id TEXT,"
                    + "book_id INTEGER, token TEXT, detail TEXT)");
            return null;
        });
    }

    // ------------------------------------------------------------------ submission

    /** Adds books as PENDING; books already known keep their state. Returns how many were new. */
    public int enqueue(List<Integer> bookIds, long now) throws SQLException {
        return db.write(c -> {
            int added = 0;
            try (PreparedStatement ps = c.prepareStatement("INSERT OR IGNORE INTO tasks (book_id, state, queued_at) VALUES (?, ?, ?)")) {
                for (int bookId : bookIds) {
                    ps.setInt(1, bookId);
                    ps.setString(2, PENDING);
                    ps.setLong(3, now);
                    added += ps.executeUpdate();
                }
            }
            return added;
        });
    }

    // ------------------------------------------------------------------ claims

    /**
     * Gives the next ready task of this type to the worker, or null. Ingestion takes PENDING tasks,
     * indexing takes INGESTED ones. A task is ready when its backoff has passed and nobody holds a
     * valid lease on it.
     */
    public Claim claim(String type, String workerId, long now) throws SQLException {
        String state = "ingest".equals(type) ? PENDING : INGESTED;
        String claimedColumn = "ingest".equals(type) ? "ingest_claimed_at" : "index_claimed_at";
        return db.write(c -> {
            Claim found = null;
            try (PreparedStatement ps = c.prepareStatement("SELECT book_id, attempts, sha256, holders, header_bytes, body_bytes "
                    + "FROM tasks WHERE state = ? AND next_attempt_at <= ? AND (owner IS NULL OR lease_expires_at <= ?) "
                    + "ORDER BY next_attempt_at, book_id LIMIT 1")) {
                ps.setString(1, state);
                ps.setLong(2, now);
                ps.setLong(3, now);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        found = new Claim(rs.getInt(1), UUID.randomUUID().toString(), state, rs.getInt(2), rs.getString(3),
                                rs.getString(4), rs.getLong(5), rs.getLong(6));
                    }
                }
            }
            if (found == null) {
                return null;
            }
            try (PreparedStatement ps = c.prepareStatement("UPDATE tasks SET owner = ?, token = ?, lease_expires_at = ?, "
                    + "claims = claims + 1, " + claimedColumn + " = COALESCE(" + claimedColumn + ", ?) WHERE book_id = ?")) {
                ps.setString(1, workerId);
                ps.setString(2, found.token());
                ps.setLong(3, now + leaseMs);
                ps.setLong(4, now);
                ps.setInt(5, found.bookId());
                ps.executeUpdate();
            }
            event(c, now, "claim_" + type, workerId, found.bookId(), found.token(), "attempt " + (found.attempts() + 1));
            return found;
        });
    }

    /** Records a stored document: the task becomes INGESTED and indexers may take it. */
    public Outcome ingested(int bookId, String workerId, String token, String sha256, long headerBytes, long bodyBytes,
                            List<String> holders, long now) throws SQLException {
        return db.write(c -> {
            try (PreparedStatement ps = c.prepareStatement("UPDATE tasks SET state = ?, attempts = 0, next_attempt_at = 0, "
                    + "owner = NULL, lease_expires_at = 0, last_error = NULL, ingested_at = ?, ingest_worker = ?, "
                    + "ingest_token = ?, holders = ?, sha256 = ?, header_bytes = ?, body_bytes = ? "
                    + "WHERE book_id = ? AND state = ? AND token = ?")) {
                ps.setString(1, INGESTED);
                ps.setLong(2, now);
                ps.setString(3, workerId);
                ps.setString(4, token);
                ps.setString(5, String.join(",", holders));
                ps.setString(6, sha256);
                ps.setLong(7, headerBytes);
                ps.setLong(8, bodyBytes);
                ps.setInt(9, bookId);
                ps.setString(10, PENDING);
                ps.setString(11, token);
                if (ps.executeUpdate() == 1) {
                    event(c, now, "ingested", workerId, bookId, token, "holders " + String.join(",", holders));
                    return Outcome.RECORDED;
                }
            }
            if (token.equals(column(c, bookId, "ingest_token"))) {
                return Outcome.DUPLICATE;
            }
            event(c, now, "stale_completion", workerId, bookId, token, "ingest");
            return Outcome.STALE;
        });
    }

    /**
     * Design A: appends the update to the index log and marks the task INDEXED, in one transaction.
     * A repeat with the same token (its first response was lost) returns the version it already got.
     */
    public IndexOutcome appendToLog(int bookId, String workerId, String token, String sha256, int postings, int words,
                                    byte[] payload, long now) throws SQLException {
        return db.write(c -> {
            String state = column(c, bookId, "state");
            if (INDEXED.equals(state) && token.equals(column(c, bookId, "index_token"))) {
                return new IndexOutcome(Outcome.DUPLICATE, Long.parseLong(column(c, bookId, "version")));
            }
            if (!INGESTED.equals(state) || !token.equals(column(c, bookId, "token"))
                    || !sha256.equals(column(c, bookId, "sha256"))) {
                event(c, now, "stale_completion", workerId, bookId, token, "index");
                return new IndexOutcome(Outcome.STALE, -1);
            }
            long version;
            try (PreparedStatement ps = c.prepareStatement("INSERT INTO index_log (book_id, sha256, created_at, worker_id, bytes, payload) "
                    + "VALUES (?, ?, ?, ?, ?, ?)", Statement.RETURN_GENERATED_KEYS)) {
                ps.setInt(1, bookId);
                ps.setString(2, sha256);
                ps.setLong(3, now);
                ps.setString(4, workerId);
                ps.setInt(5, payload.length);
                ps.setBytes(6, payload);
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    keys.next();
                    version = keys.getLong(1);
                }
            }
            markIndexed(c, bookId, workerId, token, postings, words, version, now);
            return new IndexOutcome(Outcome.RECORDED, version);
        });
    }

    /** Design B: the worker already published the update to the shared index; record it. */
    public IndexOutcome indexed(int bookId, String workerId, String token, int postings, int words, long version, long now)
            throws SQLException {
        return db.write(c -> {
            String state = column(c, bookId, "state");
            if (INDEXED.equals(state) && token.equals(column(c, bookId, "index_token"))) {
                return new IndexOutcome(Outcome.DUPLICATE, version);
            }
            if (!INGESTED.equals(state) || !token.equals(column(c, bookId, "token"))) {
                event(c, now, "stale_completion", workerId, bookId, token, "index");
                return new IndexOutcome(Outcome.STALE, -1);
            }
            markIndexed(c, bookId, workerId, token, postings, words, version, now);
            return new IndexOutcome(Outcome.RECORDED, version);
        });
    }

    private void markIndexed(Connection c, int bookId, String workerId, String token, int postings, int words, long version,
                             long now) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("UPDATE tasks SET state = ?, attempts = 0, next_attempt_at = 0, owner = NULL, "
                + "lease_expires_at = 0, last_error = NULL, indexed_at = ?, index_worker = ?, index_token = ?, postings = ?, "
                + "words = ?, version = ? WHERE book_id = ?")) {
            ps.setString(1, INDEXED);
            ps.setLong(2, now);
            ps.setString(3, workerId);
            ps.setString(4, token);
            ps.setInt(5, postings);
            ps.setInt(6, words);
            ps.setLong(7, version);
            ps.setInt(8, bookId);
            ps.executeUpdate();
        }
        event(c, now, "indexed", workerId, bookId, token, "version " + version + ", postings " + postings);
    }

    /**
     * A failed attempt. A retryable failure returns the task to its state after an exponential
     * backoff; a permanent one, or too many attempts, makes it FAILED. Stale tokens change nothing.
     */
    public Outcome failed(int bookId, String workerId, String token, String error, boolean retryable, long now)
            throws SQLException {
        return db.write(c -> {
            if (!token.equals(column(c, bookId, "token")) || column(c, bookId, "owner") == null) {
                return Outcome.STALE;
            }
            int attempts = Integer.parseInt(column(c, bookId, "attempts")) + 1;
            boolean giveUp = !retryable || attempts >= maxAttempts;
            try (PreparedStatement ps = c.prepareStatement("UPDATE tasks SET state = CASE WHEN ? THEN 'FAILED' ELSE state END, "
                    + "attempts = ?, total_retries = total_retries + 1, next_attempt_at = ?, owner = NULL, lease_expires_at = 0, "
                    + "last_error = ? WHERE book_id = ?")) {
                ps.setBoolean(1, giveUp);
                ps.setInt(2, attempts);
                ps.setLong(3, now + backoff(attempts));
                ps.setString(4, error);
                ps.setInt(5, bookId);
                ps.executeUpdate();
            }
            event(c, now, giveUp ? "failed" : "retry", workerId, bookId, token, error);
            return Outcome.RECORDED;
        });
    }

    private long backoff(int attempts) {
        long delay = Math.min(retryMaxMs, retryBaseMs << Math.min(attempts, 20));
        return delay / 2 + java.util.concurrent.ThreadLocalRandom.current().nextLong(delay / 2 + 1);
    }

    /**
     * Frees every claim of a worker that the health checks declared dead, so that another worker can
     * take its tasks over at once instead of waiting for the leases. Its tokens become stale.
     */
    public List<Integer> releaseClaimsOf(String workerId, long now) throws SQLException {
        return db.write(c -> {
            List<Integer> released = new ArrayList<>();
            try (PreparedStatement ps = c.prepareStatement("SELECT book_id, token FROM tasks WHERE owner = ?")) {
                ps.setString(1, workerId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        released.add(rs.getInt(1));
                        event(c, now, "released", workerId, rs.getInt(1), rs.getString(2), "worker declared dead");
                    }
                }
            }
            try (PreparedStatement ps = c.prepareStatement("UPDATE tasks SET owner = NULL, token = NULL, lease_expires_at = 0, "
                    + "total_retries = total_retries + 1, last_error = 'claim released: worker dead' WHERE owner = ?")) {
                ps.setString(1, workerId);
                ps.executeUpdate();
            }
            return released;
        });
    }

    /** Returns INDEXED tasks to INGESTED so they are indexed again; used after an index is lost. */
    public int requeueIndex(List<Integer> bookIds, long now) throws SQLException {
        return db.write(c -> {
            int changed = 0;
            String sql = "UPDATE tasks SET state = 'INGESTED', attempts = 0, next_attempt_at = 0, owner = NULL, token = NULL, "
                    + "lease_expires_at = 0 WHERE state = 'INDEXED'" + (bookIds == null ? "" : " AND book_id = ?");
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                if (bookIds == null) {
                    changed = ps.executeUpdate();
                } else {
                    for (int id : bookIds) {
                        ps.setInt(1, id);
                        changed += ps.executeUpdate();
                    }
                }
            }
            event(c, now, "requeue_index", null, null, null, changed + " tasks");
            return changed;
        });
    }

    /** Puts a FAILED book back in the queue at the step it failed. */
    public boolean retryFailed(int bookId, long now) throws SQLException {
        return db.write(c -> {
            try (PreparedStatement ps = c.prepareStatement("UPDATE tasks SET state = CASE WHEN ingested_at IS NULL THEN 'PENDING' "
                    + "ELSE 'INGESTED' END, attempts = 0, next_attempt_at = 0, last_error = NULL WHERE book_id = ? AND state = 'FAILED'")) {
                ps.setInt(1, bookId);
                boolean changed = ps.executeUpdate() == 1;
                if (changed) {
                    event(c, now, "retry_failed", null, bookId, null, "operator");
                }
                return changed;
            }
        });
    }

    /** Empties the queue, the index log and the events, between independent benchmark runs. */
    public void reset() throws SQLException {
        db.write(c -> {
            Sqlite.execute(c, "DELETE FROM tasks");
            Sqlite.execute(c, "DELETE FROM index_log");
            Sqlite.execute(c, "DELETE FROM events");
            Sqlite.execute(c, "DELETE FROM sqlite_sequence WHERE name IN ('index_log', 'events')");
            return null;
        });
    }

    // ------------------------------------------------------------------ index log (design A)

    /**
     * Updates after a version, up to a byte budget (always at least one), with the head version and
     * the age of the first update not returned, which replicas use for their readiness.
     */
    public LogBatch logAfter(long after, long maxBytes, long now) throws SQLException {
        return db.read(c -> {
            long head = 0;
            try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery("SELECT COALESCE(MAX(version), 0) FROM index_log")) {
                head = rs.getLong(1);
            }
            List<LogEntry> entries = new ArrayList<>();
            long bytes = 0;
            Long nextAge = null;
            try (PreparedStatement ps = c.prepareStatement("SELECT version, book_id, sha256, created_at, bytes, payload "
                    + "FROM index_log WHERE version > ? ORDER BY version LIMIT 500")) {
                ps.setLong(1, after);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        long size = rs.getLong(5);
                        if (!entries.isEmpty() && bytes + size > maxBytes) {
                            nextAge = now - rs.getLong(4);
                            break;
                        }
                        entries.add(new LogEntry(rs.getLong(1), rs.getInt(2), rs.getString(3), rs.getLong(4), rs.getBytes(6)));
                        bytes += size;
                    }
                }
            }
            if (nextAge == null && !entries.isEmpty() && entries.get(entries.size() - 1).version() < head) {
                long next = entries.get(entries.size() - 1).version() + 1;
                try (PreparedStatement ps = c.prepareStatement("SELECT created_at FROM index_log WHERE version >= ? ORDER BY version LIMIT 1")) {
                    ps.setLong(1, next);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            nextAge = now - rs.getLong(1);
                        }
                    }
                }
            }
            return new LogBatch(head, entries, nextAge);
        });
    }

    public long logHead() throws SQLException {
        return db.withConnection(c -> {
            try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery("SELECT COALESCE(MAX(version), 0) FROM index_log")) {
                return rs.getLong(1);
            }
        });
    }

    // ------------------------------------------------------------------ reading

    public Map<String, Object> describe(int bookId) throws SQLException {
        List<Map<String, Object>> rows = query("SELECT * FROM tasks WHERE book_id = " + bookId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    /** Every task row, for the benchmark runner's raw records. */
    public List<Map<String, Object>> export() throws SQLException {
        return query("SELECT book_id, state, attempts, total_retries, claims, last_error, queued_at, ingest_claimed_at, "
                + "ingested_at, ingest_worker, holders, sha256, header_bytes, body_bytes, index_claimed_at, indexed_at, "
                + "index_worker, postings, words, version FROM tasks ORDER BY book_id");
    }

    public List<Map<String, Object>> events(long afterId, int limit) throws SQLException {
        return query("SELECT * FROM events WHERE id > " + afterId + " ORDER BY id LIMIT " + Math.max(1, Math.min(limit, 10_000)));
    }

    /** The latest ingest and index operation of each worker, for the node-by-task matrix. */
    public Map<String, Map<String, Object>> lastOperationByWorker(String kind) throws SQLException {
        Map<String, Map<String, Object>> latest = new LinkedHashMap<>();
        for (Map<String, Object> row : query("SELECT e.* FROM events e JOIN (SELECT worker_id, MAX(id) AS id FROM events "
                + "WHERE kind = '" + kind + "' GROUP BY worker_id) last ON e.id = last.id ORDER BY e.worker_id")) {
            latest.put((String) row.get("worker_id"), row);
        }
        return latest;
    }

    public Map<String, Object> summary() throws SQLException {
        Map<String, Object> summary = new LinkedHashMap<>();
        Map<String, Object> states = new LinkedHashMap<>();
        for (String state : List.of(PENDING, INGESTED, INDEXED, FAILED)) {
            states.put(state, 0L);
        }
        for (Map<String, Object> row : query("SELECT state, COUNT(*) AS n FROM tasks GROUP BY state")) {
            states.put((String) row.get("state"), row.get("n"));
        }
        summary.put("states", states);
        summary.putAll(query("SELECT COUNT(*) AS tasks, MIN(queued_at) AS first_queued_at, MAX(ingested_at) AS last_ingested_at, "
                + "MAX(indexed_at) AS last_indexed_at, COALESCE(SUM(postings), 0) AS postings, COALESCE(SUM(words), 0) AS words, "
                + "COALESCE(SUM(total_retries), 0) AS retries FROM tasks").get(0));
        summary.put("index_log_head", logHead());
        return summary;
    }

    private List<Map<String, Object>> query(String sql) throws SQLException {
        return db.withConnection(c -> {
            List<Map<String, Object>> rows = new ArrayList<>();
            try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
                ResultSetMetaData meta = rs.getMetaData();
                while (rs.next()) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    for (int i = 1; i <= meta.getColumnCount(); i++) {
                        row.put(meta.getColumnLabel(i), rs.getObject(i));
                    }
                    rows.add(row);
                }
            }
            return rows;
        });
    }

    private static String column(Connection c, int bookId, String column) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT " + column + " FROM tasks WHERE book_id = ?")) {
            ps.setInt(1, bookId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                Object value = rs.getObject(1);
                return value == null ? null : value.toString();
            }
        }
    }

    static void event(Connection c, long now, String kind, String workerId, Integer bookId, String token, String detail)
            throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("INSERT INTO events (at, kind, worker_id, book_id, token, detail) VALUES (?, ?, ?, ?, ?, ?)")) {
            ps.setLong(1, now);
            ps.setString(2, kind);
            ps.setString(3, workerId);
            if (bookId == null) {
                ps.setNull(4, java.sql.Types.INTEGER);
            } else {
                ps.setInt(4, bookId);
            }
            ps.setString(5, token);
            ps.setString(6, detail);
            ps.executeUpdate();
        }
    }

    /** Records an event that is not tied to a task transition, such as a health change. */
    public void event(long now, String kind, String workerId, String detail) throws SQLException {
        db.write(c -> {
            event(c, now, kind, workerId, null, null, detail);
            return null;
        });
    }
}
