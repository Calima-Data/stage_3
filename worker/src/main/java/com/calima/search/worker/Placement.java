package com.calima.search.worker;

import com.hazelcast.cluster.Member;
import com.hazelcast.core.HazelcastInstance;
import com.hazelcast.instance.impl.HazelcastInstanceImpl;
import com.hazelcast.instance.impl.HazelcastInstanceProxy;
import com.hazelcast.internal.partition.InternalPartition;
import com.hazelcast.internal.partition.PartitionReplica;
import com.hazelcast.partition.Partition;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Which member owns each partition of the design B index and which members hold its backups.
 * Owners come from Hazelcast's public API; backup holders are only exposed by its internal
 * partition table, so this reads that table and reports when it cannot.
 */
final class Placement {

    private Placement() {
    }

    static List<String> backupAddresses(HazelcastInstance hz, int partitionId, int backups) {
        List<String> addresses = new ArrayList<>();
        try {
            InternalPartition partition = internal(hz).node.getPartitionService().getPartition(partitionId);
            for (int replica = 1; replica <= backups; replica++) {
                PartitionReplica holder = partition.getReplica(replica);
                addresses.add(holder == null ? "none" : holder.address().toString());
            }
        } catch (RuntimeException | LinkageError e) {
            addresses.add("unavailable: " + e.getClass().getSimpleName());
        }
        return addresses;
    }

    static Map<String, Object> summary(HazelcastInstance hz, int backups) {
        Map<String, int[]> counts = new TreeMap<>();
        for (Member member : hz.getCluster().getMembers()) {
            counts.put(member.getAddress().toString(), new int[2]);
        }
        for (Partition partition : hz.getPartitionService().getPartitions()) {
            Member owner = partition.getOwner();
            if (owner != null) {
                counts.computeIfAbsent(owner.getAddress().toString(), a -> new int[2])[0]++;
            }
            for (String backup : backupAddresses(hz, partition.getPartitionId(), backups)) {
                counts.computeIfAbsent(backup, a -> new int[2])[1]++;
            }
        }
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("partitions", hz.getPartitionService().getPartitions().size());
        summary.put("backups_per_partition", backups);
        List<Map<String, Object>> members = new ArrayList<>();
        counts.forEach((address, c) -> members.add(Map.of("member", address, "owned", c[0], "backups", c[1])));
        summary.put("members", members);
        return summary;
    }

    private static HazelcastInstanceImpl internal(HazelcastInstance hz) {
        if (hz instanceof HazelcastInstanceProxy proxy) {
            return proxy.getOriginal();
        }
        return (HazelcastInstanceImpl) hz;
    }
}
