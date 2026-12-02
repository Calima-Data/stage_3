package com.calima.search.worker;

import com.calima.search.core.Hashes;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * This node's part of the datalake: {@code <DATA_DIR>/datalake/<book_id>/<sha256>.header.txt} and
 * {@code .body.txt}, where the sha256 is that of the body.
 *
 * <p><b>Content addressing</b> is the fix for correction 2 of the Stage 2 review, where an ingestion
 * request whose lease had expired could overwrite the files of the request that took over. Here two
 * attempts with different content write different files, and the coordinator records which checksum
 * was acknowledged; readers always ask for that checksum. Two attempts with the same content write
 * the same bytes, each through its own temporary file and an atomic rename.
 *
 * <p>Every document is kept on {@code DOC_REPLICAS} nodes (two by default): the ingesting worker and
 * the peers the coordinator chose. Indexers on other nodes read it over HTTP from any holder.
 */
public final class DocumentStore {

    public record Document(int bookId, String sha256, String header, byte[] body) {
    }

    public record Stored(int bookId, String sha256, long bytes) {
    }

    private final Path root;

    public DocumentStore(Path root) throws IOException {
        this.root = root;
        Files.createDirectories(root);
    }

    /** Stores a document and returns the checksum of its body. Repeating it changes nothing. */
    public String write(int bookId, String header, byte[] body) throws IOException {
        String sha = Hashes.sha256(body);
        Path dir = root.resolve(Integer.toString(bookId));
        Files.createDirectories(dir);
        Path bodyFile = dir.resolve(sha + ".body.txt");
        Path headerFile = dir.resolve(sha + ".header.txt");
        if (Files.exists(bodyFile)) {
            return sha;
        }
        // The body last: a document is complete exactly when its body file exists.
        writeAtomically(headerFile, header.getBytes(StandardCharsets.UTF_8));
        writeAtomically(bodyFile, body);
        return sha;
    }

    public boolean has(int bookId, String sha) {
        return Files.exists(root.resolve(Integer.toString(bookId)).resolve(sha + ".body.txt"));
    }

    /** Reads a document and checks that its body still has the expected checksum, or returns null. */
    public Document read(int bookId, String sha) throws IOException {
        Path dir = root.resolve(Integer.toString(bookId));
        Path bodyFile = dir.resolve(sha + ".body.txt");
        if (!Files.exists(bodyFile)) {
            return null;
        }
        byte[] body = Files.readAllBytes(bodyFile);
        if (!Hashes.sha256(body).equals(sha)) {
            throw new IOException("Book " + bookId + " on disk does not match its checksum " + sha);
        }
        String header = Files.readString(dir.resolve(sha + ".header.txt"), StandardCharsets.UTF_8);
        return new Document(bookId, sha, header, body);
    }

    /** Every complete document on this node, for the integrity checks. */
    public List<Stored> list() throws IOException {
        List<Stored> stored = new ArrayList<>();
        if (!Files.exists(root)) {
            return stored;
        }
        try (DirectoryStream<Path> books = Files.newDirectoryStream(root)) {
            for (Path book : books) {
                if (!Files.isDirectory(book) || !book.getFileName().toString().matches("\\d+")) {
                    continue;
                }
                try (DirectoryStream<Path> files = Files.newDirectoryStream(book, "*.body.txt")) {
                    for (Path file : files) {
                        String name = file.getFileName().toString();
                        stored.add(new Stored(Integer.parseInt(book.getFileName().toString()),
                                name.substring(0, name.length() - ".body.txt".length()), Files.size(file)));
                    }
                }
            }
        }
        return stored;
    }

    public long bytes() throws IOException {
        if (!Files.exists(root)) {
            return 0;
        }
        try (Stream<Path> files = Files.walk(root)) {
            return files.filter(Files::isRegularFile).mapToLong(p -> p.toFile().length()).sum();
        }
    }

    /** Deletes every document on this node, between independent benchmark runs. */
    public void clear() throws IOException {
        if (Files.exists(root)) {
            try (Stream<Path> files = Files.walk(root)) {
                for (Path path : files.sorted(Comparator.reverseOrder()).toList()) {
                    if (!path.equals(root)) {
                        Files.deleteIfExists(path);
                    }
                }
            }
        }
    }

    private static void writeAtomically(Path target, byte[] content) throws IOException {
        Path temporary = target.resolveSibling(target.getFileName() + ".tmp-" + UUID.randomUUID());
        try {
            try (FileChannel channel = FileChannel.open(temporary, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
                ByteBuffer buffer = ByteBuffer.wrap(content);
                while (buffer.hasRemaining()) {
                    channel.write(buffer);
                }
                channel.force(true);
            }
            Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
