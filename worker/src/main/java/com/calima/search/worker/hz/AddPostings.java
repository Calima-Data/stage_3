package com.calima.search.worker.hz;

import com.hazelcast.map.EntryProcessor;
import com.hazelcast.nio.ObjectDataInput;
import com.hazelcast.nio.ObjectDataOutput;
import com.hazelcast.nio.serialization.DataSerializable;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Distributed computation of an index update in design B. The indexer groups a book's terms by
 * partition and sends one AddPostings per partition; Hazelcast runs it <b>on the member that owns
 * that partition</b>, which updates the posting lists in place, and then on the backup member. Only
 * the book's own frequencies travel, never a whole posting list.
 *
 * <p>Setting a frequency is idempotent, so a retried or duplicated update cannot double a posting.
 * The static counters record how much of this work ran on each member: the evidence that index
 * updates execute across the cluster, not on the indexer.
 */
public final class AddPostings implements EntryProcessor<String, PostingList, Boolean>, DataSerializable {

    public static final AtomicLong APPLIED_AS_OWNER = new AtomicLong();
    public static final AtomicLong APPLIED_AS_BACKUP = new AtomicLong();

    private int bookId;
    private Map<String, Integer> frequencies;
    private boolean backup;

    public AddPostings() {
    }

    public AddPostings(int bookId, Map<String, Integer> frequencies) {
        this.bookId = bookId;
        this.frequencies = frequencies;
    }

    @Override
    public Boolean process(Map.Entry<String, PostingList> entry) {
        Integer frequency = frequencies.get(entry.getKey());
        if (frequency == null) {
            return false;
        }
        PostingList list = entry.getValue() == null ? new PostingList() : entry.getValue();
        entry.setValue(list.with(bookId, frequency));
        (backup ? APPLIED_AS_BACKUP : APPLIED_AS_OWNER).incrementAndGet();
        return true;
    }

    @Override
    public EntryProcessor<String, PostingList, Boolean> getBackupProcessor() {
        AddPostings copy = new AddPostings(bookId, frequencies);
        copy.backup = true;
        return copy;
    }

    @Override
    public void writeData(ObjectDataOutput out) throws IOException {
        out.writeInt(bookId);
        out.writeBoolean(backup);
        out.writeInt(frequencies.size());
        for (Map.Entry<String, Integer> entry : frequencies.entrySet()) {
            out.writeString(entry.getKey());
            out.writeInt(entry.getValue());
        }
    }

    @Override
    public void readData(ObjectDataInput in) throws IOException {
        bookId = in.readInt();
        backup = in.readBoolean();
        int size = in.readInt();
        frequencies = new HashMap<>(size * 2);
        for (int i = 0; i < size; i++) {
            frequencies.put(in.readString(), in.readInt());
        }
    }
}
