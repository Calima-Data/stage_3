package com.calima.search.core;

import com.calima.search.common.Tokenizer;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * One index update: the metadata of a book and its term frequencies. Both designs publish the
 * same BookIndex; they differ only in where it is stored and how search reaches it.
 */
public record BookIndex(BookMeta meta, Map<String, Integer> frequencies) {

    /** Builds the update from the stored document, exactly as every design and the reference do. */
    public static BookIndex build(int bookId, String header, byte[] body, MetadataExtractor extractor, String indexedBy,
                                  long now) {
        MetadataExtractor.Metadata metadata = extractor.extract(bookId, header);
        Map<String, Integer> frequencies = Tokenizer.termFrequencies(new String(body, StandardCharsets.UTF_8));
        int words = frequencies.values().stream().mapToInt(Integer::intValue).sum();
        BookMeta meta = new BookMeta(bookId, metadata.title(), metadata.author(),
                metadata.author() == null ? null : Tokenizer.normalize(metadata.author()), metadata.language(),
                metadata.year(), words, frequencies.size(), Hashes.sha256(body), now, indexedBy);
        return new BookIndex(meta, frequencies);
    }

    public int bookId() {
        return meta.bookId();
    }

    /** Postings this update adds: one per distinct term. */
    public int postings() {
        return frequencies.size();
    }
}
