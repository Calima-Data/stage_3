package com.calima.search.worker;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Regression for correction 2 of the Stage 2 review: a late attempt cannot replace the acknowledged files. */
class DocumentStoreTest {

    @TempDir
    Path dir;

    @Test
    void aLateAttemptWithOtherContentDoesNotTouchTheAcknowledgedDocument() throws IOException {
        DocumentStore store = new DocumentStore(dir);
        byte[] winner = "the text the coordinator acknowledged".getBytes(StandardCharsets.UTF_8);
        String acknowledged = store.write(7, "header", winner);
        // The worker whose lease had expired finishes later with a different download.
        String late = store.write(7, "header", "a different text".getBytes(StandardCharsets.UTF_8));
        assertNotEquals(acknowledged, late);
        assertArrayEquals(winner, store.read(7, acknowledged).body());
        assertEquals(2, store.list().size());
    }

    @Test
    void repeatingAWriteChangesNothing() throws IOException {
        DocumentStore store = new DocumentStore(dir);
        String sha = store.write(1, "h", "body".getBytes(StandardCharsets.UTF_8));
        assertEquals(sha, store.write(1, "h", "body".getBytes(StandardCharsets.UTF_8)));
        assertEquals(1, store.list().size());
    }

    @Test
    void aCorruptedFileIsDetectedOnRead() throws IOException {
        DocumentStore store = new DocumentStore(dir);
        String sha = store.write(1, "h", "body".getBytes(StandardCharsets.UTF_8));
        Files.writeString(dir.resolve("1").resolve(sha + ".body.txt"), "tampered");
        assertThrows(IOException.class, () -> store.read(1, sha));
        assertNull(store.read(2, sha));
    }
}
