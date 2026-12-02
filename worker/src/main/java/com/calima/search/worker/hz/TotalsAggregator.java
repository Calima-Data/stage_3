package com.calima.search.worker.hz;

import com.calima.search.core.BookMeta;
import com.hazelcast.aggregation.Aggregator;
import java.util.Map;

/**
 * Counts the published books and their words. Each member aggregates the partitions it owns and
 * the caller combines the partial results: BM25's collection statistics computed where the data is.
 */
public final class TotalsAggregator implements Aggregator<Map.Entry<Integer, BookMeta>, long[]> {

    private long books;
    private long words;

    @Override
    public void accumulate(Map.Entry<Integer, BookMeta> entry) {
        books++;
        words += entry.getValue().wordCount();
    }

    @Override
    public void combine(Aggregator aggregator) {
        TotalsAggregator other = (TotalsAggregator) aggregator;
        books += other.books;
        words += other.words;
    }

    @Override
    public long[] aggregate() {
        return new long[] {books, words};
    }
}
