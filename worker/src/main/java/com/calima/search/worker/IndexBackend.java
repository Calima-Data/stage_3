package com.calima.search.worker;

import com.calima.search.core.BookIndex;
import com.calima.search.core.SearchLogic;
import java.util.Map;

/**
 * The part of a worker that differs between the two designs: where the index lives, how an
 * indexer publishes an update, and when a search replica is ready.
 *
 * <ul>
 *   <li>Design A ({@link LocalReplica}): every search replica holds a complete copy in a local
 *       SQLite file and applies the versioned updates of the coordinator's index log.</li>
 *   <li>Design B ({@link HazelcastIndex}): one logical index, partitioned by term across the RAM of
 *       all workers, with backups on other members.</li>
 * </ul>
 */
public interface IndexBackend extends AutoCloseable {

    /** The outcome of publishing one update. */
    record Published(boolean changed, long version) {
    }

    /** Starts background work; called once the worker has registered. */
    void start(Map<String, Object> registration) throws Exception;

    /** Publishes one book for a claimed index task and records it with the coordinator. */
    Published publish(BookIndex index, CoordinatorClient.Claim claim) throws Exception;

    /** Query execution over this design's index. */
    SearchLogic search();

    /** Whether this node can serve searches for the required index state now, and if not why. */
    boolean ready();

    String notReadyReason();

    long version();

    /** Called when the search role is assigned or removed. */
    void searchRoleChanged(boolean active);

    /** Storage cost and placement on this node. */
    Map<String, Object> describe();

    /** Clears the index between independent benchmark runs. */
    void reset(boolean wholeCluster) throws Exception;

    @Override
    void close();
}
