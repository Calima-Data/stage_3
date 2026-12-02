package com.calima.search.tools;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

/**
 * The benchmark corpus and the rule that maps a book ID to its text. The local Gutenberg stand-in
 * serves texts with this rule and the reference answers are computed with it, so both always agree.
 *
 * <ul>
 *   <li>An ID with its own file {@code <id>.txt} gets that real Project Gutenberg text.</li>
 *   <li>Any other ID up to {@code MAX_BOOK_ID} replays the corpus file at {@code id % size}: the
 *       workload can grow beyond the real books, though replayed books add no new vocabulary.</li>
 *   <li>IDs from {@link #MARKER_BASE} on are tiny synthetic books, each containing one unique term
 *       {@code zmarker<id>}: the probes the runner uses to time index freshness.</li>
 * </ul>
 */
public final class Corpus {

    public static final int MARKER_BASE = 9_000_000;

    private final Path dir;
    private final List<Path> files;

    public Corpus(Path dir) throws IOException {
        this.dir = dir;
        try (Stream<Path> list = Files.list(dir)) {
            this.files = list.filter(p -> p.getFileName().toString().matches("\\d+\\.txt")).sorted().toList();
        }
        if (files.isEmpty()) {
            throw new IllegalArgumentException("No <id>.txt files in " + dir + "; run 'lab fetch-corpus' first");
        }
    }

    public int size() {
        return files.size();
    }

    /** The raw text served for this ID. */
    public String text(int id) throws IOException {
        if (id >= MARKER_BASE) {
            return marker(id);
        }
        Path own = dir.resolve(id + ".txt");
        Path file = Files.exists(own) ? own : files.get(id % files.size());
        return Files.readString(file, StandardCharsets.UTF_8);
    }

    public static String markerTerm(int id) {
        return "zmarker" + id;
    }

    static String marker(int id) {
        return "Title: Freshness marker " + id + "\nAuthor: Calima Data benchmark\nLanguage: English\n\n"
                + "*** START OF THE PROJECT GUTENBERG EBOOK MARKER " + id + " ***\n"
                + "This synthetic book exists to time how long an index update takes to become searchable. "
                + "Its unique word is " + markerTerm(id) + ".\n"
                + "*** END OF THE PROJECT GUTENBERG EBOOK MARKER " + id + " ***\n";
    }
}
