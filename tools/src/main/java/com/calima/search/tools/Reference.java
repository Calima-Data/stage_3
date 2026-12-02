package com.calima.search.tools;

import com.calima.search.common.Config;
import com.calima.search.core.BookIndex;
import com.calima.search.core.GutenbergParser;
import com.calima.search.core.MemoryIndex;
import com.calima.search.core.MetadataExtractor;
import com.calima.search.core.SearchLogic;
import com.calima.search.core.SearchRequest;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

/**
 * Expected query results. The reference builds the index of a set of books in memory, with the
 * same parser, tokenizer, metadata rules and ranking code as the workers, and answers the query set.
 * Both designs must return exactly these answers for the same logical index state before any speed
 * is compared.
 */
final class Reference {

    /** The expected answer of one query: how many books match and the first ten, in order. */
    record Expected(long total, List<Integer> top) {
    }

    private Reference() {
    }

    static MemoryIndex build(Corpus corpus, Collection<Integer> ids) throws Exception {
        MetadataExtractor extractor = new MetadataExtractor(MetadataExtractor.loadYearOverrides(null));
        MemoryIndex index = new MemoryIndex();
        for (int id : ids) {
            GutenbergParser.Book book;
            try {
                book = GutenbergParser.split(corpus.text(id));
            } catch (GutenbergParser.InvalidBookException e) {
                continue;
            }
            index.publish(BookIndex.build(id, book.header(), book.body().getBytes(StandardCharsets.UTF_8), extractor, "reference", 0));
        }
        return index;
    }

    static Map<String, Expected> answers(MemoryIndex index, List<String> queries) {
        Map<String, Expected> answers = new LinkedHashMap<>();
        for (String query : queries) {
            SearchRequest request = SearchRequest.parse(Map.of("q", List.of(query)));
            List<Integer> ranked = SearchLogic.rankedIds(index, request);
            answers.put(query, new Expected(ranked.size(), new ArrayList<>(ranked.subList(0, Math.min(10, ranked.size())))));
        }
        return answers;
    }

    static Map<String, Expected> forBooks(Config config, Collection<Integer> ids) throws Exception {
        Corpus corpus = new Corpus(Path.of(config.get("CORPUS_DIR", "workload/corpus")));
        List<String> queries = Load.queries(Path.of(config.get("QUERIES", "workload/queries.txt")));
        long start = System.currentTimeMillis();
        Map<String, Expected> answers = answers(build(corpus, ids), queries);
        System.out.printf("Reference answers for %d queries over %d books computed in %.1f s%n", queries.size(), ids.size(),
                (System.currentTimeMillis() - start) / 1000.0);
        return answers;
    }

    static void command(Config config) throws Exception {
        int books = config.getInt("BOOKS", 400);
        Map<String, Expected> answers = forBooks(config, IntStream.rangeClosed(1, books).boxed().toList());
        Path out = Path.of(config.get("RESULTS_DIR", "results/runs")).toAbsolutePath().getParent().resolve("expected");
        Files.createDirectories(out);
        Path file = out.resolve("books-1-" + books + ".json");
        Files.writeString(file, RunDir.PRETTY.toJson(answers), StandardCharsets.UTF_8);
        System.out.println("Expected results written to " + file);
    }
}
