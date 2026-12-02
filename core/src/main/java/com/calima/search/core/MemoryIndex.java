package com.calima.search.core;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * An index held in one process's memory. It is the reference that the expected query results are
 * computed with, and the oracle that tests compare both designs against.
 */
public final class MemoryIndex implements IndexView, IndexView.Snapshots {

    private final Map<String, Map<Integer, Integer>> postings = new HashMap<>();
    private final Map<Integer, BookMeta> books = new HashMap<>();
    private long version;
    private long totalWords;

    /** Adds or replaces one book. */
    public synchronized void publish(BookIndex index) {
        BookMeta previous = books.get(index.bookId());
        if (previous != null) {
            if (previous.sha256().equals(index.meta().sha256())) {
                return;
            }
            postings.values().forEach(list -> list.remove(index.bookId()));
            totalWords -= previous.wordCount();
        }
        index.frequencies().forEach((term, tf) -> postings.computeIfAbsent(term, t -> new HashMap<>()).put(index.bookId(), tf));
        books.put(index.bookId(), index.meta());
        totalWords += index.meta().wordCount();
        version++;
    }

    @Override
    public synchronized <T> T read(Reader<T> reader) throws Exception {
        return reader.apply(this);
    }

    @Override
    public long version() {
        return version;
    }

    @Override
    public long bookCount() {
        return books.size();
    }

    @Override
    public long totalWords() {
        return totalWords;
    }

    @Override
    public Map<Integer, Integer> postings(String term) {
        return postings.getOrDefault(term, Map.of());
    }

    @Override
    public Map<Integer, BookMeta> books(Collection<Integer> ids) {
        Map<Integer, BookMeta> found = new HashMap<>();
        for (Integer id : ids) {
            BookMeta meta = books.get(id);
            if (meta != null) {
                found.put(id, meta);
            }
        }
        return found;
    }

    @Override
    public Collection<BookMeta> allBooks() {
        return List.copyOf(books.values());
    }
}
