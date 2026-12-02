package com.calima.search.coordinator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.calima.search.common.Sqlite;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TaskStoreTest {

    @TempDir
    Path dir;
    private Sqlite db;
    private TaskStore store;

    @BeforeEach
    void open() throws Exception {
        db = Sqlite.writer(dir.resolve("c.db"), 4, 5000, "NORMAL");
        store = new TaskStore(db, 60_000, 3, 10, 50);
    }

    @AfterEach
    void close() {
        db.close();
    }

    private TaskStore.Claim ingest(int book, String worker, long now) throws Exception {
        TaskStore.Claim claim = store.claim("ingest", worker, now);
        assertNotNull(claim);
        assertEquals(book, claim.bookId());
        assertEquals(TaskStore.Outcome.RECORDED, store.ingested(book, worker, claim.token(), "sha", 1, 2, List.of(worker, "w9"), now));
        return claim;
    }

    @Test
    void aBookIsIndexedOnlyAfterItsDocumentIsStored() throws Exception {
        store.enqueue(List.of(1), 0);
        assertNull(store.claim("index", "w1", 1), "no index work before ingestion completes");
        ingest(1, "w1", 2);
        TaskStore.Claim index = store.claim("index", "w2", 3);
        assertEquals("sha", index.sha256());
        assertEquals("w1,w9", index.holders());
        TaskStore.IndexOutcome outcome = store.appendToLog(1, "w2", index.token(), "sha", 10, 20, new byte[] {1}, 4);
        assertEquals(TaskStore.Outcome.RECORDED, outcome.outcome());
        assertEquals(1, outcome.version());
        assertEquals("INDEXED", store.describe(1).get("state"));
    }

    @Test
    void oneTaskHasOneOwnerAtATime() throws Exception {
        store.enqueue(List.of(1), 0);
        assertNotNull(store.claim("ingest", "w1", 1));
        assertNull(store.claim("ingest", "w2", 2), "the lease protects the claim");
        assertNotNull(store.claim("ingest", "w2", 60_002), "an expired lease can be taken over");
    }

    @Test
    void aWorkerThatLostItsClaimCannotOverwriteTheNewOwner() throws Exception {
        store.enqueue(List.of(1), 0);
        TaskStore.Claim first = store.claim("ingest", "w1", 1);
        assertEquals(List.of(1), store.releaseClaimsOf("w1", 2));
        TaskStore.Claim second = store.claim("ingest", "w2", 3);
        assertEquals(TaskStore.Outcome.STALE, store.ingested(1, "w1", first.token(), "old", 1, 1, List.of("w1"), 4));
        assertEquals(TaskStore.Outcome.RECORDED, store.ingested(1, "w2", second.token(), "new", 1, 1, List.of("w2"), 5));
        assertEquals("new", store.describe(1).get("sha256"));
        assertEquals(TaskStore.Outcome.STALE, store.failed(1, "w1", first.token(), "late", true, 6));
    }

    @Test
    void aRepeatedCompletionKeepsItsFirstVersion() throws Exception {
        store.enqueue(List.of(1, 2), 0);
        ingest(1, "w1", 1);
        ingest(2, "w1", 2);
        TaskStore.Claim a = store.claim("index", "w1", 3);
        TaskStore.Claim b = store.claim("index", "w2", 3);
        assertEquals(1, store.appendToLog(a.bookId(), "w1", a.token(), "sha", 1, 1, new byte[] {1}, 4).version());
        assertEquals(2, store.appendToLog(b.bookId(), "w2", b.token(), "sha", 1, 1, new byte[] {2}, 5).version());
        TaskStore.IndexOutcome repeat = store.appendToLog(a.bookId(), "w1", a.token(), "sha", 1, 1, new byte[] {1}, 6);
        assertEquals(TaskStore.Outcome.DUPLICATE, repeat.outcome());
        assertEquals(1, repeat.version());
        assertEquals(2, store.logHead(), "the duplicate added no version");
    }

    @Test
    void theLogIsReadInOrderWithinAByteBudget() throws Exception {
        store.enqueue(List.of(1, 2, 3), 0);
        for (int book = 1; book <= 3; book++) {
            ingest(book, "w1", book);
        }
        for (int i = 0; i < 3; i++) {
            TaskStore.Claim c = store.claim("index", "w1", 10);
            store.appendToLog(c.bookId(), "w1", c.token(), "sha", 1, 1, new byte[100], 10 + i);
        }
        TaskStore.LogBatch first = store.logAfter(0, 150, 100);
        assertEquals(3, first.head());
        assertEquals(1, first.entries().size());
        assertEquals(89, first.nextAgeMs(), "age of the oldest update not returned (version 2, created at 11)");
        TaskStore.LogBatch rest = store.logAfter(1, 10_000, 100);
        assertEquals(List.of(2L, 3L), rest.entries().stream().map(TaskStore.LogEntry::version).toList());
        assertNull(rest.nextAgeMs());
    }

    @Test
    void retriesBackOffAndEndInFailed() throws Exception {
        store.enqueue(List.of(1), 0);
        long now = 1;
        for (int attempt = 1; attempt <= 3; attempt++) {
            TaskStore.Claim claim = store.claim("ingest", "w1", now);
            assertNotNull(claim, "attempt " + attempt);
            store.failed(1, "w1", claim.token(), "boom", true, now);
            now += 1000;
        }
        Map<String, Object> task = store.describe(1);
        assertEquals("FAILED", task.get("state"));
        assertTrue(store.retryFailed(1, now));
        assertEquals("PENDING", store.describe(1).get("state"));
    }

    @Test
    void lostIndexEntriesCanBeRequeued() throws Exception {
        store.enqueue(List.of(1), 0);
        ingest(1, "w1", 1);
        TaskStore.Claim c = store.claim("index", "w1", 2);
        store.indexed(1, "w1", c.token(), 5, 5, 7, 3);
        assertEquals(1, store.requeueIndex(List.of(1), 4));
        assertEquals("INGESTED", store.describe(1).get("state"));
        assertNotNull(store.claim("index", "w2", 5));
    }
}
