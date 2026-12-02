package com.calima.search.tools;

import com.calima.search.common.Config;
import com.calima.search.common.Http;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Downloads the benchmark corpus once, politely: one book per second, skipping books already
 * present. The result is the dataset the README describes as the reproducible acquisition.
 */
final class FetchCorpus {

    private FetchCorpus() {
    }

    static List<Integer> ids(Path list) throws Exception {
        List<Integer> ids = new ArrayList<>();
        for (String line : Files.readAllLines(list, StandardCharsets.UTF_8)) {
            String value = line.replaceAll("#.*", "").trim();
            if (!value.isEmpty()) {
                ids.add(Integer.parseInt(value));
            }
        }
        return ids;
    }

    static void run(Config config) throws Exception {
        Path dir = Path.of(config.get("CORPUS_DIR", "workload/corpus"));
        Files.createDirectories(dir);
        String template = config.get("GUTENBERG_URL_TEMPLATE", "https://gutenberg.pglaf.org/cache/epub/{id}/pg{id}.txt");
        Http http = new Http(Duration.ofSeconds(10));
        int fetched = 0;
        int present = 0;
        List<Integer> failed = new ArrayList<>();
        for (int id : ids(Path.of(config.get("CORPUS_IDS", "workload/corpus_ids.txt")))) {
            Path file = dir.resolve(id + ".txt");
            if (Files.exists(file) && Files.size(file) > 0) {
                present++;
                continue;
            }
            try {
                Http.Response response = http.get(template.replace("{id}", Integer.toString(id)), Duration.ofSeconds(60),
                        "User-Agent", "calima-search-engine/3.0 (university course project)");
                if (response.status() == 200 && response.text().contains("*** START OF")) {
                    Files.write(file, response.body());
                    fetched++;
                    System.out.printf("  %6d  %,9d bytes%n", id, response.body().length);
                } else {
                    failed.add(id);
                    System.out.printf("  %6d  skipped (status %d)%n", id, response.status());
                }
            } catch (Exception e) {
                failed.add(id);
                System.out.printf("  %6d  skipped (%s)%n", id, e.getMessage());
            }
            Thread.sleep(1000);
        }
        System.out.printf("Corpus in %s: %d downloaded, %d already present, %d skipped %s%n", dir, fetched, present,
                failed.size(), failed.isEmpty() ? "" : failed);
    }
}
