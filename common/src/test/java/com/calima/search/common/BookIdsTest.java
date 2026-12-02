package com.calima.search.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Regression for correction 3 of the Stage 2 review: no ID is silently changed, and bounds hold. */
class BookIdsTest {

    private static void rejects(String body) {
        ApiException e = assertThrows(ApiException.class, () -> BookIds.parse(body));
        assertEquals(400, e.status());
        assertEquals("invalid_body", e.code());
    }

    @Test
    void acceptsAListAndARange() {
        assertEquals(List.of(3, 1, 2), BookIds.parse("{\"book_ids\":[3,1,2,1]}"));
        assertEquals(List.of(5, 6, 7), BookIds.parse("{\"from\":5,\"to\":7}"));
    }

    @Test
    void neverTruncatesOrConvertsAnId() {
        rejects("{\"book_ids\":[1.5]}");
        rejects("{\"book_ids\":[\"12\"]}");
        rejects("{\"book_ids\":[true]}");
        rejects("{\"from\":1.9,\"to\":3}");
        // Exactly integral values are the same number, so they are accepted as that number.
        assertEquals(List.of(1000), BookIds.parse("{\"book_ids\":[1e3]}"));
        assertEquals(List.of(2), BookIds.parse("{\"book_ids\":[2.0]}"));
    }

    @Test
    void rejectsValuesOutsideThePositiveIntRange() {
        rejects("{\"book_ids\":[0]}");
        rejects("{\"book_ids\":[-4]}");
        rejects("{\"book_ids\":[2147483648]}");
        rejects("{\"book_ids\":[99999999999999999999999]}");
        rejects("{\"from\":2147483647,\"to\":2147483648}");
    }

    @Test
    void aRangeEndingAtTheLargestIntTerminates() {
        // The Stage 2 loop used an int and never ended here.
        List<Integer> ids = assertTimeoutPreemptively(Duration.ofSeconds(2),
                () -> BookIds.parse("{\"from\":2147483646,\"to\":2147483647}"));
        assertEquals(List.of(2147483646, 2147483647), ids);
    }

    @Test
    void rejectsMalformedBodies() {
        rejects("");
        rejects("[1,2]");
        rejects("{\"book_ids\":[1],\"from\":1,\"to\":2}");
        rejects("{\"from\":1}");
        rejects("{\"book_ids\":[]}");
        rejects("{\"from\":10,\"to\":1}");
        rejects("{\"from\":1,\"to\":100001}");
        rejects("{\"book_ids\":5}");
    }
}
