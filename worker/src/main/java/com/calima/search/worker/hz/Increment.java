package com.calima.search.worker.hz;

import com.hazelcast.map.EntryProcessor;
import java.util.Map;

/** Increments the index version of design B on the member that owns it, and on its backup. */
public final class Increment implements EntryProcessor<String, Long, Long> {

    @Override
    public Long process(Map.Entry<String, Long> entry) {
        long next = (entry.getValue() == null ? 0 : entry.getValue()) + 1;
        entry.setValue(next);
        return next;
    }
}
