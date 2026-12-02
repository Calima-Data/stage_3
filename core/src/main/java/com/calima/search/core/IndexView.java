package com.calima.search.core;

import java.util.Collection;
import java.util.Map;

/**
 * What search needs from an index, whatever stores it. Design A implements it over a local SQLite
 * copy, design B over Hazelcast maps spread across the cluster, and the reference over memory.
 * Because ranking is written once, against this interface, equal index contents give equal answers.
 */
public interface IndexView {

    /** The version of the published state this view reads. */
    long version();

    /** Published books and the sum of their lengths, for BM25's average length. */
    long bookCount();

    long totalWords();

    /** Term frequency by book for one term. It may include books whose update is not published yet. */
    Map<Integer, Integer> postings(String term);

    /** The postings of several terms; a distributed index fetches them in one round trip. */
    default Map<String, Map<Integer, Integer>> postingsAll(java.util.List<String> terms) {
        Map<String, Map<Integer, Integer>> all = new java.util.HashMap<>();
        for (String term : terms) {
            all.put(term, postings(term));
        }
        return all;
    }

    /** The published books among these IDs; unpublished ones are absent. */
    Map<Integer, BookMeta> books(Collection<Integer> ids);

    /** All published books, used for the filter values. */
    Collection<BookMeta> allBooks();

    /** Reads several statements against one state of the index. */
    interface Snapshots {
        <T> T read(Reader<T> reader) throws Exception;
    }

    @FunctionalInterface
    interface Reader<T> {
        T apply(IndexView view) throws Exception;
    }
}
