package com.calima.search.worker;

import com.calima.search.core.BookIndex;
import com.calima.search.core.BookMeta;
import com.calima.search.core.IndexView;
import com.calima.search.core.ResultCache;
import com.calima.search.core.SearchLogic;
import com.calima.search.worker.hz.AddPostings;
import com.calima.search.worker.hz.Increment;
import com.calima.search.worker.hz.PostingList;
import com.calima.search.worker.hz.TotalsAggregator;
import com.hazelcast.cluster.Member;
import com.hazelcast.config.Config;
import com.hazelcast.config.InMemoryFormat;
import com.hazelcast.config.JoinConfig;
import com.hazelcast.config.MapConfig;
import com.hazelcast.config.NearCacheConfig;
import com.hazelcast.config.NetworkConfig;
import com.hazelcast.core.Hazelcast;
import com.hazelcast.core.HazelcastInstance;
import com.hazelcast.map.IMap;
import com.hazelcast.map.LocalMapStats;
import com.hazelcast.partition.MigrationListener;
import com.hazelcast.partition.MigrationState;
import com.hazelcast.partition.Partition;
import com.hazelcast.partition.ReplicaMigrationEvent;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Design B: one logical index, held in the RAM of the cluster members through Hazelcast.
 *
 * <p><b>Placement.</b> Three maps, each split into Hazelcast's 271 partitions, which are spread
 * over the members, every partition with {@code HZ_BACKUPS} backup copies on other members:
 * <ul>
 *   <li>{@code postings}: term -&gt; {@link PostingList}. A term's postings live on the owner of the
 *       term's partition, so the index is <b>partitioned by term</b>.</li>
 *   <li>{@code books}: book_id -&gt; {@link BookMeta}, with a near cache on every member.</li>
 *   <li>{@code index-state}: the version counter.</li>
 * </ul>
 * A lookup computes the partition of each query term and fetches its posting list from the member
 * that owns it (one {@code getAll} round trip for all the terms), then reads the candidates' metadata.
 *
 * <p><b>Publication and visibility.</b> An indexer first adds the book's postings with
 * {@link AddPostings} entry processors, which run on the partition owners; then it writes the
 * book's metadata, which is the moment the book becomes visible, because search ignores postings
 * of books without metadata; then it increments the version. A failure before the metadata write
 * leaves only invisible postings, which the retry overwrites with the same values.
 *
 * <p><b>Durability.</b> The index exists only in memory. Losing more members at once than there are
 * backups loses the partitions they held: recovery is to index the affected books again from the
 * datalake, which is on disk on two nodes.
 */
public final class HazelcastIndex implements IndexBackend {

    private static final Logger LOG = LoggerFactory.getLogger(HazelcastIndex.class);
    private static final String VERSION_KEY = "version";

    private final com.calima.search.common.Config config;
    private final CoordinatorClient coordinator;
    private final String advertisedHost;
    private final int port;
    private final int backups;
    private final int minMembers;
    private final int cacheSize;
    private final List<Map<String, Object>> migrations = new CopyOnWriteArrayList<>();
    private volatile HazelcastInstance hz;
    private volatile IMap<String, PostingList> postings;
    private volatile IMap<Integer, BookMeta> books;
    private volatile IMap<String, Long> state;
    private volatile SearchLogic logic;
    private volatile boolean searchRole;
    private volatile long totalsVersion = -1;
    private volatile long[] totals = {0, 0};
    private volatile long totalsComputedAt;
    private volatile long lastVersion;

    public HazelcastIndex(com.calima.search.common.Config config, CoordinatorClient coordinator, String advertisedHost) {
        this.config = config;
        this.coordinator = coordinator;
        this.advertisedHost = advertisedHost;
        this.port = config.getInt("HZ_PORT", 5701);
        this.backups = config.getInt("HZ_BACKUPS", 1);
        this.minMembers = config.getInt("HZ_MIN_MEMBERS", 1);
        this.cacheSize = config.getInt("SEARCH_CACHE_SIZE", 1000);
    }

    /** The address other members use to reach this one. */
    public String memberAddress() {
        return advertisedHost + ":" + port;
    }

    @Override
    public void start(Map<String, Object> registration) throws Exception {
        Set<String> members = new LinkedHashSet<>(config.getList("HZ_MEMBERS", ""));
        // Workers that registered at the same moment learn about each other on a second look.
        Thread.sleep(config.getInt("HZ_JOIN_DELAY_MS", 1500));
        try {
            members.addAll(coordinator.hazelcastMembers());
        } catch (Exception e) {
            LOG.warn("Could not ask the coordinator for Hazelcast members ({}); using HZ_MEMBERS only", e.toString());
        }
        members.add(memberAddress());

        Config hzConfig = new Config();
        hzConfig.setClusterName(config.get("HZ_CLUSTER", "calima-stage3"));
        hzConfig.setProperty("hazelcast.phone.home.enabled", "false");
        hzConfig.setProperty("hazelcast.logging.type", "slf4j");
        // Detect a lost member in seconds rather than the default minute, so the index is
        // repartitioned while the failure is being measured.
        hzConfig.setProperty("hazelcast.heartbeat.interval.seconds", "1");
        hzConfig.setProperty("hazelcast.max.no.heartbeat.seconds", config.get("HZ_MAX_NO_HEARTBEAT_SECONDS", "5"));
        hzConfig.setProperty("hazelcast.operation.call.timeout.millis", config.get("HZ_CALL_TIMEOUT_MS", "4000"));
        hzConfig.setProperty("hazelcast.merge.first.run.delay.seconds", "10");
        hzConfig.setProperty("hazelcast.merge.next.run.delay.seconds", "10");
        NetworkConfig network = hzConfig.getNetworkConfig();
        network.setPort(port).setPortAutoIncrement(false);
        network.setPublicAddress(memberAddress());
        JoinConfig join = network.getJoin();
        join.getMulticastConfig().setEnabled(false);
        join.getAutoDetectionConfig().setEnabled(false);
        join.getTcpIpConfig().setEnabled(true).setMembers(new ArrayList<>(members));

        hzConfig.addMapConfig(new MapConfig("postings").setBackupCount(backups).setAsyncBackupCount(0)
                .setInMemoryFormat(InMemoryFormat.BINARY));
        hzConfig.addMapConfig(new MapConfig("books").setBackupCount(backups).setAsyncBackupCount(0)
                .setNearCacheConfig(new NearCacheConfig().setInMemoryFormat(InMemoryFormat.OBJECT)
                        .setInvalidateOnChange(true).setCacheLocalEntries(true)));
        hzConfig.addMapConfig(new MapConfig("index-state").setBackupCount(backups).setAsyncBackupCount(0));

        LOG.info("Starting Hazelcast member {} with known members {}", memberAddress(), members);
        hz = Hazelcast.newHazelcastInstance(hzConfig);
        postings = hz.getMap("postings");
        books = hz.getMap("books");
        state = hz.getMap("index-state");
        hz.getPartitionService().addMigrationListener(new MigrationListener() {
            @Override
            public void migrationStarted(MigrationState s) {
                record("migration_started", s);
            }

            @Override
            public void migrationFinished(MigrationState s) {
                record("migration_finished", s);
            }

            @Override
            public void replicaMigrationCompleted(ReplicaMigrationEvent event) {
            }

            @Override
            public void replicaMigrationFailed(ReplicaMigrationEvent event) {
            }
        });
        logic = new SearchLogic(new IndexView.Snapshots() {
            @Override
            public <T> T read(IndexView.Reader<T> reader) throws Exception {
                return reader.apply(new View());
            }
        }, new ResultCache(cacheSize));
    }

    private void record(String kind, MigrationState s) {
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("at_ms", System.currentTimeMillis());
        event.put("event", kind);
        event.put("start_time", s.getStartTime());
        event.put("planned", s.getPlannedMigrations());
        event.put("completed", s.getCompletedMigrations());
        event.put("remaining", s.getRemainingMigrations());
        event.put("elapsed_ms", s.getTotalElapsedTime());
        migrations.add(event);
        while (migrations.size() > 50) {
            migrations.remove(0);
        }
        LOG.info("Hazelcast {}: {}/{} migrations in {} ms", kind, s.getCompletedMigrations(), s.getPlannedMigrations(),
                s.getTotalElapsedTime());
    }

    @Override
    public Published publish(BookIndex index, CoordinatorClient.Claim claim) throws Exception {
        Published published = publishToCluster(index);
        coordinator.indexed(claim, index.postings(), index.meta().wordCount(), published.version());
        return published;
    }

    /**
     * Writes one update to the shared index and returns the version that includes it. The postings are
     * written even when the book's metadata is already there: after losing more members than backups,
     * a book can keep its metadata and lose postings, and re-indexing must restore them. Setting a
     * frequency is idempotent, so rewriting identical postings changes nothing.
     */
    Published publishToCluster(BookIndex index) throws Exception {
        BookMeta current = books.get(index.bookId());
        boolean changed = current == null || !current.sha256().equals(index.meta().sha256());
        // One entry processor per partition, run by the member that owns it.
        Map<Integer, Map<String, Integer>> byPartition = new HashMap<>();
        var partitionService = hz.getPartitionService();
        for (Map.Entry<String, Integer> posting : index.frequencies().entrySet()) {
            int partition = partitionService.getPartition(posting.getKey()).getPartitionId();
            byPartition.computeIfAbsent(partition, p -> new HashMap<>()).put(posting.getKey(), posting.getValue());
        }
        List<CompletableFuture<?>> pending = new ArrayList<>(byPartition.size());
        for (Map<String, Integer> group : byPartition.values()) {
            pending.add(postings.submitToKeys(new HashSet<>(group.keySet()), new AddPostings(index.bookId(), group))
                    .toCompletableFuture());
        }
        CompletableFuture.allOf(pending.toArray(new CompletableFuture[0])).get(60, TimeUnit.SECONDS);
        if (!changed) {
            return new Published(false, versionNow());
        }
        books.set(index.bookId(), index.meta());
        return new Published(true, state.executeOnKey(VERSION_KEY, new Increment()));
    }

    private long versionNow() {
        Long version = state.get(VERSION_KEY);
        return version == null ? 0 : version;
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
        HazelcastInstance instance = hz;
        if (instance == null || !instance.getLifecycleService().isRunning()) {
            return "not a running member of the Hazelcast cluster";
        }
        int size = instance.getCluster().getMembers().size();
        if (size < minMembers) {
            return "cluster has " + size + " members, fewer than HZ_MIN_MEMBERS=" + minMembers;
        }
        try {
            Long version = state.getAsync(VERSION_KEY).toCompletableFuture().get(400, TimeUnit.MILLISECONDS);
            lastVersion = version == null ? 0 : version;
        } catch (Exception e) {
            return "cannot read the shared index: " + e.getClass().getSimpleName();
        }
        return null;
    }

    /** The version seen by the last readiness probe; never blocks, so health reports stay fast. */
    @Override
    public long version() {
        return lastVersion;
    }

    @Override
    public void searchRoleChanged(boolean active) {
        searchRole = active;
    }

    @Override
    public Map<String, Object> describe() {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("design", "B: distributed in-memory index (Hazelcast)");
        HazelcastInstance instance = hz;
        if (instance == null) {
            d.put("member", "not started");
            return d;
        }
        d.put("member", memberAddress());
        d.put("cluster_members", instance.getCluster().getMembers().stream().map(m -> m.getAddress().toString()).toList());
        d.put("backups", backups);
        d.put("cluster_safe", safely(() -> instance.getPartitionService().isClusterSafe()));
        d.put("owned_partitions", ownedPartitions(instance));
        d.put("postings_map", stats(postings.getLocalMapStats()));
        d.put("books_map", stats(books.getLocalMapStats()));
        d.put("postings_updates_run_here_as_owner", AddPostings.APPLIED_AS_OWNER.get());
        d.put("postings_updates_run_here_as_backup", AddPostings.APPLIED_AS_BACKUP.get());
        // A copy: a live view of a list that migration events keep changing breaks the JSON writer.
        List<Map<String, Object>> snapshot = List.copyOf(migrations);
        d.put("recent_migrations", snapshot.subList(Math.max(0, snapshot.size() - 10), snapshot.size()));
        return d;
    }

    /** Where one term's postings are: its partition, the owner and the backup holders. */
    public Map<String, Object> locate(String term) {
        Map<String, Object> d = new LinkedHashMap<>();
        Partition partition = hz.getPartitionService().getPartition(term);
        d.put("term", term);
        d.put("partition", partition.getPartitionId());
        Member owner = partition.getOwner();
        d.put("owner", owner == null ? null : owner.getAddress().toString());
        d.put("backups", Placement.backupAddresses(hz, partition.getPartitionId(), backups));
        PostingList list = postings.get(term);
        d.put("books_with_term", list == null ? 0 : list.size());
        return d;
    }

    /** Owned and backup partitions per member, for the placement figures. */
    public Map<String, Object> placement() {
        return Placement.summary(hz, backups);
    }

    private static Object safely(java.util.function.Supplier<Object> supplier) {
        try {
            return supplier.get();
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static long ownedPartitions(HazelcastInstance instance) {
        Member local = instance.getCluster().getLocalMember();
        return instance.getPartitionService().getPartitions().stream().filter(p -> local.equals(p.getOwner())).count();
    }

    private static Map<String, Object> stats(LocalMapStats stats) {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("owned_entries", stats.getOwnedEntryCount());
        s.put("backup_entries", stats.getBackupEntryCount());
        s.put("owned_bytes", stats.getOwnedEntryMemoryCost());
        s.put("backup_bytes", stats.getBackupEntryMemoryCost());
        return s;
    }

    @Override
    public void reset(boolean wholeCluster) {
        if (wholeCluster && hz != null) {
            postings.clear();
            books.clear();
            state.clear();
        }
        totalsVersion = -1;
    }

    @Override
    public void close() {
        if (hz != null) {
            hz.shutdown();
        }
    }

    /** The shared index as seen by one query. Hazelcast gives no snapshot across maps; see the class comment. */
    private final class View implements IndexView {
        private final long version = versionNow();

        @Override
        public long version() {
            return version;
        }

        @Override
        public long bookCount() {
            return totals()[0];
        }

        @Override
        public long totalWords() {
            return totals()[1];
        }

        /** Collection statistics, aggregated on the members and recomputed at most twice a second while indexing. */
        private long[] totals() {
            long now = System.currentTimeMillis();
            if (totalsVersion != version && (totalsVersion < 0 || now - totalsComputedAt > 500)) {
                totals = books.aggregate(new TotalsAggregator());
                totalsVersion = version;
                totalsComputedAt = now;
            }
            return totals;
        }

        @Override
        public Map<Integer, Integer> postings(String term) {
            PostingList list = postings.get(term);
            return list == null ? Map.of() : list.asMap();
        }

        @Override
        public Map<String, Map<Integer, Integer>> postingsAll(List<String> terms) {
            Map<String, Map<Integer, Integer>> all = new HashMap<>();
            postings.getAll(new HashSet<>(terms)).forEach((term, list) -> all.put(term, list.asMap()));
            return all;
        }

        @Override
        public Map<Integer, BookMeta> books(Collection<Integer> ids) {
            return ids.isEmpty() ? Map.of() : books.getAll(new HashSet<>(ids));
        }

        @Override
        public Collection<BookMeta> allBooks() {
            return books.values();
        }
    }
}
