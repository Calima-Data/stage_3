package com.calima.search.tools;

import com.calima.search.common.Config;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * The folder of one run, {@code results/runs/<run_id>/}. A run ID is
 * {@code <kind>-<design>-<label>-<yyyyMMdd-HHmmss>}, and every figure or table of the report names
 * the run IDs it comes from.
 */
final class RunDir {

    static final Gson PRETTY = new GsonBuilder().setPrettyPrinting().serializeNulls().disableHtmlEscaping().create();

    final String id;
    final Path dir;

    private RunDir(String id, Path dir) {
        this.id = id;
        this.dir = dir;
    }

    static RunDir create(Config config, String kind, String design) throws IOException {
        String label = config.get("LABEL", "unlabelled").replaceAll("[^A-Za-z0-9_.-]", "_");
        String id = config.get("RUN_ID", kind + "-" + design + "-" + label + "-"
                + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")));
        Path dir = Path.of(config.get("RESULTS_DIR", "results/runs")).resolve(id);
        Files.createDirectories(dir);
        System.out.println("Run " + id + " -> " + dir);
        return new RunDir(id, dir);
    }

    void json(String name, Object value) throws IOException {
        Files.writeString(dir.resolve(name), PRETTY.toJson(value), StandardCharsets.UTF_8);
    }

    void text(String name, String value) throws IOException {
        Files.writeString(dir.resolve(name), value, StandardCharsets.UTF_8);
    }

    BufferedWriter csv(String name, String header) throws IOException {
        BufferedWriter writer = Files.newBufferedWriter(dir.resolve(name), StandardCharsets.UTF_8);
        writer.write(header);
        writer.write('\n');
        return writer;
    }

    /** Appends one line per run to results/runs/index.csv, the map from run IDs to configurations. */
    static void index(Config config, List<String> values) throws IOException {
        Path file = Path.of(config.get("RESULTS_DIR", "results/runs")).resolve("index.csv");
        boolean fresh = !Files.exists(file);
        try (BufferedWriter writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8, StandardOpenOption.CREATE,
                StandardOpenOption.APPEND)) {
            if (fresh) {
                writer.write("run_id,kind,design,label,physical_hosts,worker_processes,started_at,summary_file\n");
            }
            writer.write(String.join(",", values));
            writer.write('\n');
        }
    }
}
