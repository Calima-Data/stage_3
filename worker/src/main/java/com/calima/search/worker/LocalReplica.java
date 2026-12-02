package com.calima.search.worker;

import com.calima.search.common.Sqlite;
import com.calima.search.core.BookIndex;
import com.calima.search.core.BookMeta;
import com.calima.search.core.IndexCodec;
import com.calima.search.core.IndexView;
import com.calima.search.core.ResultCache;
import com.calima.search.core.SearchLogic;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Design A: a complete local copy of the index on every search replica.
 *
 * <p><b>Publication.</b> An indexer does not write any index itself: it appends its update to the
 * coordinator's index log, which gives it the next version. Each search replica runs a follower
 * that fetches the updates after its own version, in order, and applies each batch in one SQLite
 * transaction that also stores the new version. A search reads one SQLite snapshot, so it sees a
 * book completely or not at all, and the version it reports is the last update it includes.
 *
 * <p><b>Readiness.</b> A replica is ready when it has applied every update published more than
 * {@code READY_MAX_AGE_MS} ago (5 s by default). A new or restarted replica therefore stays out of
 * the routing pool until it has caught up, and one that falls behind leaves it. If the coordinator
 * cannot be reached the replica keeps serving the last state it has: availability is preferred, and
 * the staleness is visible in its health report.
 *
 * <p><b>Cost.</b> Every search replica stores the whole index and applies every update; a node that
 * does not have the search role does not follow the log.
 */
public final class LocalReplica implements IndexBackend {

    private static final Logger LOG = LoggerFactory.getLogger(LocalReplica.class);
    private static final long BATCH_BYTES = 8_000_000;

    private final Path file;
    private final Sqlite db;
    private final CoordinatorClient coordinator;
    private final SearchLogic logic;
    private final long readyMaxAgeMs;
    private final long pollMs;
    private final String workerId;
    private final AtomicLong appliedUpdates = new AtomicLong();
    private volatile long version;
    private volatile Long behindAgeMs = -1L;
    private volatile long lastPollOkAt;
    private volatile String lastPollError;
    private volatile boolean following;
    private volatile boolean searchRole;
    private Thread follower;

    public LocalReplica(Path dataDir, CoordinatorClient coordinator, String workerId, int cacheSize, long readyMaxAgeMs,
                        long pollMs, int readConnections) throws SQLException {
        this.file = dataDir.resolve("index").resolve("search.db");
        this.db = Sqlite.writer(file, readConnections, 10_000, "NORMAL");
        this.coordinator = coordinator;
        this.workerId = workerId;
        this.readyMaxAgeMs = readyMaxAgeMs;
        this.pollMs = pollMs;
        createSchema();
        this.version = readVersion();
        this.logic = new SearchLogic(new IndexView.Snapshots() {
            @Override
            public <T> T read(IndexView.Reader<T> reader) throws Exception {
                return db.read(c -> {
                    try {
                        return reader.apply(new View(c));
                    } catch (SQLException | RuntimeException e) {
                        throw e;
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                });
            }
        }, new ResultCache(cacheSize));
    }

    private void createSchema() throws SQLException {
        db.write(c -> {
            Sqlite.execute(c, "CREATE TABLE IF NOT EXISTS books (book_id INTEGER PRIMARY KEY, title TEXT, author TEXT, "
                    + "author_norm TEXT, language TEXT NOT NULL, year INTEGER, word_count INTEGER NOT NULL, "
                    + "unique_terms INTEGER NOT NULL, sha256 TEXT NOT NULL, indexed_at INTEGER NOT NULL, indexed_by TEXT)");
            Sqlite.execute(c, "CREATE TABLE IF NOT EXISTS postings (term TEXT NOT NULL, book_id INTEGER NOT NULL, "
                    + "tf INTEGER NOT NULL, PRIMARY KEY (term, book_id)) WITHOUT ROWID");
            Sqlite.execute(c, "CREATE TABLE IF NOT EXISTS index_state (id INTEGER PRIMARY KEY CHECK (id = 1), version INTEGER NOT NULL)");
            Sqlite.execute(c, "INSERT OR IGNORE INTO index_state (id, version) VALUES (1, 0)");
            return null;
        });
    }

    private long readVersion() throws SQLException {
        return db.withConnection(c -> {
            try (PreparedStatement ps = c.prepareStatement("SELECT version FROM index_state WHERE id = 1"); ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0;
            }
        });
    }

    @Override
    public void start(Map<String, Object> registration) {
        following = true;
        follower = new Thread(this::follow, "index-log-follower");
        follower.setDaemon(true);
        follower.start();
    }

    /** Applies the coordinator's index log to the local copy, while this node has the search role. */
    private void follow() {
        while (following) {
            try {
                if (!searchRole) {
                    Thread.sleep(pollMs);
                    continue;
                }
                JsonObject batch = coordinator.indexLog(version, BATCH_BYTES);
                lastPollOkAt = System.currentTimeMillis();
                lastPollError = null;
                List<LogEntry> entries = new ArrayList<>();
                Base64.Decoder decoder = Base64.getDecoder();
                for (JsonElement element : batch.getAsJsonArray("entries")) {
                    JsonObject entry = element.getAsJsonObject();
                    entries.add(new LogEntry(entry.get("version").getAsLong(), decoder.decode(entry.get("payload").getAsString())));
                }
                if (!entries.isEmpty()) {
                    apply(entries);
                }
                long head = batch.get("head").getAsLong();
                JsonElement nextAge = batch.get("next_age_ms");
                // Caught up when everything up to the head is applied; otherwise remember how old the
                // oldest missing update is, which is what readiness compares with READY_MAX_AGE_MS.
                behindAgeMs = version >= head ? null : (nextAge == null || nextAge.isJsonNull() ? 0L : nextAge.getAsLong());
                if (entries.isEmpty()) {
                    Thread.sleep(pollMs);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception e) {
                lastPollError = e.toString();
                try {
                    Thread.sleep(Math.max(pollMs, 500));
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }
    }

    private record LogEntry(long version, byte[] payload) {
    }

    /** Applies updates as if they came from the log with consecutive versions; used by tests. */
    void applyUpdates(List<BookIndex> updates) throws SQLException {
        List<LogEntry> entries = new ArrayList<>();
        long next = version;
        for (BookIndex update : updates) {
            entries.add(new LogEntry(++next, IndexCodec.encode(update)));
        }
        apply(entries);
    }

    /** Applies consecutive updates in one transaction, which also stores the new version. */
    private void apply(List<LogEntry> entries) throws SQLException {
        long applied = db.write(c -> {
            long last = version;
            for (LogEntry entry : entries) {
                if (entry.version() <= last) {
                    continue;
                }
                BookIndex index = IndexCodec.decode(entry.payload());
                String current = currentSha(c, index.bookId());
                if (!index.meta().sha256().equals(current)) {
                    if (current != null) {
                        try (PreparedStatement delete = c.prepareStatement("DELETE FROM postings WHERE book_id = ?")) {
                            delete.setInt(1, index.bookId());
                            delete.executeUpdate();
                        }
                    }
                    insertBook(c, index);
                }
                last = entry.version();
            }
            try (PreparedStatement ps = c.prepareStatement("UPDATE index_state SET version = ? WHERE id = 1")) {
                ps.setLong(1, last);
                ps.executeUpdate();
            }
            return last;
        });
        appliedUpdates.addAndGet(entries.size());
        version = applied;
    }

    @Override
    public Published publish(BookIndex index, CoordinatorClient.Claim claim) throws Exception {
        String payload = Base64.getEncoder().encodeToString(IndexCodec.encode(index));
        long logVersion = coordinator.appendToLog(claim, index.meta().sha256(), index.postings(), index.meta().wordCount(), payload);
        return new Published(true, logVersion);
    }

    @Override
    public SearchLogic search() {
        return logic;
    }

    @Override
    public boolean ready() {
        return notReadyReason() == null;
    }

    @Override
    public String notReadyReason() {
        if (!searchRole) {
            return "search role not assigned";
        }
        if (lastPollOkAt == 0) {
            return "has not reached the index log yet" + (lastPollError == null ? "" : ": " + lastPollError);
        }
        Long behind = behindAgeMs;
        if (behind != null && (behind < 0 || behind > readyMaxAgeMs)) {
            return "catching up: oldest missing update is " + behind + " ms old (limit " + readyMaxAgeMs + " ms)";
        }
        return null;
    }

    @Override
    public long version() {
        return version;
    }

    @Override
    public void searchRoleChanged(boolean active) {
        searchRole = active;
        if (!active) {
            behindAgeMs = -1L;
            lastPollOkAt = 0;
        }
    }

    @Override
    public Map<String, Object> describe() {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("design", "A: complete local copy");
        d.put("index_file", file.toString());
        d.put("index_bytes", size(file) + size(file.resolveSibling(file.getFileName() + "-wal")));
        d.put("version", version);
        d.put("behind_age_ms", behindAgeMs);
        d.put("applied_updates", appliedUpdates.get());
        d.put("last_log_poll_at", lastPollOkAt);
        d.put("last_log_error", lastPollError);
        d.put("coordinator_reachable", lastPollError == null);
        return d;
    }

    @Override
    public void reset(boolean wholeCluster) throws SQLException {
        db.write(c -> {
            Sqlite.execute(c, "DELETE FROM postings");
            Sqlite.execute(c, "DELETE FROM books");
            Sqlite.execute(c, "UPDATE index_state SET version = 0 WHERE id = 1");
            return null;
        });
        version = 0;
        behindAgeMs = -1L;
        lastPollOkAt = 0;
    }

    @Override
    public void close() {
        following = false;
        if (follower != null) {
            follower.interrupt();
        }
        db.close();
    }

    private static long size(Path path) {
        try {
            return Files.exists(path) ? Files.size(path) : 0;
        } catch (IOException e) {
            return 0;
        }
    }

    private static String currentSha(Connection c, int bookId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT sha256 FROM books WHERE book_id = ?")) {
            ps.setInt(1, bookId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getString(1) : null;
            }
        }
    }

    private static void insertBook(Connection c, BookIndex index) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("INSERT OR REPLACE INTO postings (term, book_id, tf) VALUES (?, ?, ?)")) {
            // In the order of the clustered key, each B-tree leaf is visited once.
            for (Map.Entry<String, Integer> posting : new TreeMap<>(index.frequencies()).entrySet()) {
                ps.setString(1, posting.getKey());
                ps.setInt(2, index.bookId());
                ps.setInt(3, posting.getValue());
                ps.addBatch();
            }
            ps.executeBatch();
        }
        BookMeta m = index.meta();
        try (PreparedStatement ps = c.prepareStatement("INSERT OR REPLACE INTO books (book_id, title, author, author_norm, language, "
                + "year, word_count, unique_terms, sha256, indexed_at, indexed_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
            ps.setInt(1, m.bookId());
            ps.setString(2, m.title());
            ps.setString(3, m.author());
            ps.setString(4, m.authorNorm());
            ps.setString(5, m.language());
            if (m.year() == null) {
                ps.setNull(6, java.sql.Types.INTEGER);
            } else {
                ps.setInt(6, m.year());
            }
            ps.setInt(7, m.wordCount());
            ps.setInt(8, m.uniqueTerms());
            ps.setString(9, m.sha256());
            ps.setLong(10, m.indexedAt());
            ps.setString(11, m.indexedBy());
            ps.executeUpdate();
        }
    }

    /** The index as one SQLite read transaction sees it. */
    private static final class View implements IndexView {
        private final Connection c;

        View(Connection c) {
            this.c = c;
        }

        @Override
        public long version() {
            return longQuery("SELECT version FROM index_state WHERE id = 1");
        }

        @Override
        public long bookCount() {
            return longQuery("SELECT COUNT(*) FROM books");
        }

        @Override
        public long totalWords() {
            return longQuery("SELECT COALESCE(SUM(word_count), 0) FROM books");
        }

        @Override
        public Map<Integer, Integer> postings(String term) {
            Map<Integer, Integer> postings = new HashMap<>();
            try (PreparedStatement ps = c.prepareStatement("SELECT book_id, tf FROM postings WHERE term = ?")) {
                ps.setString(1, term);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        postings.put(rs.getInt(1), rs.getInt(2));
                    }
                }
            } catch (SQLException e) {
                throw new IllegalStateException(e);
            }
            return postings;
        }

        @Override
        public Map<Integer, BookMeta> books(Collection<Integer> ids) {
            Map<Integer, BookMeta> found = new HashMap<>();
            List<Integer> list = new ArrayList<>(ids);
            for (int from = 0; from < list.size(); from += 500) {
                List<Integer> chunk = list.subList(from, Math.min(from + 500, list.size()));
                String sql = "SELECT * FROM books WHERE book_id IN (" + "?,".repeat(chunk.size() - 1) + "?)";
                try (PreparedStatement ps = c.prepareStatement(sql)) {
                    for (int i = 0; i < chunk.size(); i++) {
                        ps.setInt(i + 1, chunk.get(i));
                    }
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            BookMeta meta = meta(rs);
                            found.put(meta.bookId(), meta);
                        }
                    }
                } catch (SQLException e) {
                    throw new IllegalStateException(e);
                }
            }
            return found;
        }

        @Override
        public Collection<BookMeta> allBooks() {
            List<BookMeta> all = new ArrayList<>();
            try (PreparedStatement ps = c.prepareStatement("SELECT * FROM books"); ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    all.add(meta(rs));
                }
            } catch (SQLException e) {
                throw new IllegalStateException(e);
            }
            return all;
        }

        private long longQuery(String sql) {
            try (PreparedStatement ps = c.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0;
            } catch (SQLException e) {
                throw new IllegalStateException(e);
            }
        }

        private static BookMeta meta(ResultSet rs) throws SQLException {
            int year = rs.getInt("year");
            Integer boxedYear = rs.wasNull() ? null : year;
            return new BookMeta(rs.getInt("book_id"), rs.getString("title"), rs.getString("author"), rs.getString("author_norm"),
                    rs.getString("language"), boxedYear, rs.getInt("word_count"), rs.getInt("unique_terms"),
                    rs.getString("sha256"), rs.getLong("indexed_at"), rs.getString("indexed_by"));
        }
    }

    String workerId() {
        return workerId;
    }
}
