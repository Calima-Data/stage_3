package com.calima.search.core;

import java.io.Serializable;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The published description of one book. A book is visible to search exactly when its BookMeta is
 * in the index: postings without it are an update that has not been published yet.
 */
public record BookMeta(int bookId, String title, String author, String authorNorm, String language, Integer year,
                       int wordCount, int uniqueTerms, String sha256, long indexedAt, String indexedBy)
        implements Serializable {

    /** The fields every search result shows. */
    public Map<String, Object> resultFields() {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("book_id", bookId);
        fields.put("title", title);
        fields.put("author", author);
        fields.put("language", language);
        fields.put("year", year);
        return fields;
    }

    /** The fields of {@code GET /books/{id}}. */
    public Map<String, Object> detailFields() {
        Map<String, Object> fields = resultFields();
        fields.put("word_count", (long) wordCount);
        fields.put("unique_terms", (long) uniqueTerms);
        fields.put("indexed_at", Instant.ofEpochMilli(indexedAt).toString());
        fields.put("indexed_by", indexedBy);
        return fields;
    }
}
