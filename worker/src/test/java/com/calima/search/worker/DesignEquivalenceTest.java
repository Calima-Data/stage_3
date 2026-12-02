package com.calima.search.worker;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.calima.search.common.Config;
import com.calima.search.core.Answer;
import com.calima.search.core.BookIndex;
import com.calima.search.core.MemoryIndex;
import com.calima.search.core.MetadataExtractor;
import com.calima.search.core.ResultCache;
import com.calima.search.core.SearchLogic;
import com.calima.search.core.SearchRequest;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Both designs must answer exactly like the reference for the same logical index: design A from a
 * local SQLite copy fed by the update log, design B from a Hazelcast index spread over two members.
 */
class DesignEquivalenceTest {

    private static final List<String> WORDS = List.of("whale", "sea", "ship", "love", "letter", "king", "queen", "war",
            "peace", "garden", "night", "day", "river", "storm", "gold", "silver", "the", "of", "and", "a");

    @TempDir
    static Path dir;
    private static final List<BookIndex> BOOKS = new ArrayList<>();
    private static final MemoryIndex REFERENCE = new MemoryIndex();
    private static LocalReplica designA;
    private static HazelcastIndex designB1;
    private static HazelcastIndex designB2;

    @BeforeAll
    static void build() throws Exception {
        Random random = new Random(1);
        MetadataExtractor extractor = new MetadataExtractor(Map.of());
        for (int id = 1; id <= 40; id++) {
            StringBuilder body = new StringBuilder();
            for (int w = 0; w < 200 + random.nextInt(800); w++) {
                body.append(WORDS.get(random.nextInt(WORDS.size()))).append(' ');
            }
            String header = "Title: Book " + id + "\nAuthor: Author " + (id % 5) + "\nLanguage: " + (id % 3 == 0 ? "Spanish" : "English") + "\n";
            BookIndex book = BookIndex.build(id, header, body.toString().getBytes(StandardCharsets.UTF_8), extractor, "test", id);
            BOOKS.add(book);
            REFERENCE.publish(book);
        }
        CoordinatorClient unreachable = new CoordinatorClient("http://127.0.0.1:1", "test", Duration.ofMillis(200));
        designA = new LocalReplica(dir.resolve("a"), unreachable, "test", 0, 5000, 200, 4);
        designA.applyUpdates(BOOKS.subList(0, 25));
        designA.applyUpdates(BOOKS.subList(25, 40));
        Config b = Config.of(Map.of("HZ_JOIN_DELAY_MS", "0", "HZ_MEMBERS", "127.0.0.1:5811,127.0.0.1:5812",
                "HZ_CLUSTER", "equivalence-test", "SEARCH_CACHE_SIZE", "0"));
        designB1 = new HazelcastIndex(b.with("HZ_PORT", "5811"), unreachable, "127.0.0.1");
        designB2 = new HazelcastIndex(b.with("HZ_PORT", "5812"), unreachable, "127.0.0.1");
        designB1.start(Map.of());
        designB2.start(Map.of());
        for (BookIndex book : BOOKS) {
            designB1.publishToCluster(book);
        }
    }

    @AfterAll
    static void stop() {
        designA.close();
        designB1.close();
        designB2.close();
    }

    @Test
    void bothDesignsGiveTheReferenceAnswers() throws Exception {
        SearchLogic reference = new SearchLogic(REFERENCE, new ResultCache(0));
        List<Map<String, List<String>>> queries = new ArrayList<>();
        for (String w : WORDS) {
            queries.add(Map.of("q", List.of(w)));
        }
        queries.add(Map.of("q", List.of("whale sea")));
        queries.add(Map.of("q", List.of("king queen war")));
        queries.add(Map.of("q", List.of("the"), "language", List.of("es")));
        queries.add(Map.of("q", List.of("gold"), "author", List.of("author 3")));
        queries.add(Map.of("q", List.of("river"), "limit", List.of("5"), "offset", List.of("5")));
        for (Map<String, List<String>> params : queries) {
            SearchRequest request = SearchRequest.parse(params);
            Answer expected = reference.search(request);
            assertEquals(expected.total(), designA.search().search(request).total(), "A total for " + params);
            assertEquals(expected.results(), designA.search().search(request).results(), "A results for " + params);
            assertEquals(expected.results(), designB2.search().search(request).results(), "B results for " + params);
            assertEquals(expected.total(), designB2.search().search(request).total(), "B total for " + params);
        }
    }

    @Test
    void republishingTheSameUpdateChangesNothing() throws Exception {
        long before = designB1.version();
        IndexBackend.Published again = designB1.publishToCluster(BOOKS.get(3));
        assertFalse(again.changed());
        long versionA = designA.version();
        designA.applyUpdates(List.of(BOOKS.get(3)));
        assertEquals(versionA + 1, designA.version(), "the log version advances");
        assertEquals(REFERENCE.bookCount(), designA.search().search(SearchRequest.parse(Map.of("q", List.of("the")))).total());
        assertTrue(before >= 0);
    }

    @Test
    void designBReportsWhereATermLives() {
        Map<String, Object> placement = designB1.locate("whale");
        assertNotNull(placement.get("owner"));
        assertEquals(1, ((List<?>) placement.get("backups")).size());
    }
}
