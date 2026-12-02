package com.calima.search.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SearchLogicTest {

    private static BookIndex book(int id, String author, String language, String body) {
        String header = "Title: Book " + id + "\nAuthor: " + author + "\nLanguage: " + language + "\n";
        return BookIndex.build(id, header, body.getBytes(StandardCharsets.UTF_8),
                new MetadataExtractor(Map.of()), "test", 0);
    }

    private static MemoryIndex index() {
        MemoryIndex index = new MemoryIndex();
        index.publish(book(1, "Herman Melville", "English", "the white whale and the sea, the whale"));
        index.publish(book(2, "Jane Austen", "English", "a white dress for the ball"));
        index.publish(book(3, "Miguel de Cervantes", "Spanish", "el caballero y la ballena blanca whale"));
        return index;
    }

    private static Answer search(MemoryIndex index, Map<String, List<String>> params) throws Exception {
        return new SearchLogic(index, new ResultCache(0)).search(SearchRequest.parse(params));
    }

    @Test
    void everyTermMustMatchAndTheBestMatchComesFirst() throws Exception {
        Answer answer = search(index(), Map.of("q", List.of("white whale")));
        assertEquals(1, answer.total());
        assertEquals(1, answer.results().get(0).get("book_id"));
        Answer whale = search(index(), Map.of("q", List.of("whale")));
        assertEquals(2, whale.total());
        assertEquals(1, whale.results().get(0).get("book_id"), "two occurrences rank first");
    }

    @Test
    void filtersNarrowTheCandidates() throws Exception {
        assertEquals(1, search(index(), Map.of("q", List.of("whale"), "language", List.of("es"))).total());
        assertEquals(1, search(index(), Map.of("q", List.of("white"), "author", List.of("AUSTEN"))).total());
        assertEquals(0, search(index(), Map.of("q", List.of("whale"), "year", List.of("1851"))).total());
    }

    @Test
    void pagesAreStableAndTotalsCountEveryMatch() throws Exception {
        MemoryIndex index = index();
        Answer first = search(index, Map.of("q", List.of("the"), "limit", List.of("1")));
        Answer second = search(index, Map.of("q", List.of("the"), "limit", List.of("1"), "offset", List.of("1")));
        assertEquals(2, first.total());
        assertEquals(2, second.total());
        assertTrue(!first.results().get(0).get("book_id").equals(second.results().get(0).get("book_id")));
    }

    @Test
    void postingsWithoutPublishedMetadataAreInvisible() {
        // A view whose postings mention book 9, which has no metadata: an update not yet published.
        MemoryIndex index = index();
        IndexView partial = new IndexView() {
            public long version() {
                return index.version();
            }

            public long bookCount() {
                return index.bookCount();
            }

            public long totalWords() {
                return index.totalWords();
            }

            public Map<Integer, Integer> postings(String term) {
                Map<Integer, Integer> postings = new java.util.HashMap<>(index.postings(term));
                postings.put(9, 50);
                return postings;
            }

            public Map<Integer, BookMeta> books(java.util.Collection<Integer> ids) {
                return index.books(ids);
            }

            public java.util.Collection<BookMeta> allBooks() {
                return index.allBooks();
            }
        };
        List<Integer> ranked = SearchLogic.rankedIds(partial, SearchRequest.parse(Map.of("q", List.of("whale"))));
        assertEquals(List.of(1, 3), ranked);
        assertEquals(ranked, SearchLogic.rankedIds(index, SearchRequest.parse(Map.of("q", List.of("whale")))));
    }

    @Test
    void bookDetailsAndFilterValues() throws Exception {
        SearchLogic logic = new SearchLogic(index(), new ResultCache(10));
        assertEquals("Jane Austen", logic.book(2).get("author"));
        assertNull(logic.book(99));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> languages = (List<Map<String, Object>>) logic.filters().get("languages");
        assertEquals("en", languages.get(0).get("value"));
        assertEquals(2L, languages.get(0).get("books"));
    }

    @Test
    void anIndexUpdateSurvivesItsWireFormat() {
        BookIndex original = book(7, "A", "English", "one two two three three three");
        BookIndex decoded = IndexCodec.decode(IndexCodec.encode(original));
        assertEquals(original.meta(), decoded.meta());
        assertEquals(original.frequencies(), decoded.frequencies());
    }
}
