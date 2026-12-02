package com.calima.search.tools;

import com.calima.search.common.Config;
import io.javalin.Javalin;
import java.nio.file.Path;

/**
 * Local stand-in for Project Gutenberg, so that benchmarks measure the cluster rather than the
 * Internet, give both designs exactly the same documents, and do not load a public service.
 * It serves {@code GET /{id}} with the rule in {@link Corpus}.
 *
 * <p>Configuration: {@code PORT} (7900), {@code CORPUS_DIR} (workload/corpus), {@code MAX_BOOK_ID}
 * (higher IDs get 404, except freshness markers) and {@code LATENCY_MS} (simulated download delay).
 */
public final class MockGutenberg {

    private MockGutenberg() {
    }

    public static void main(String[] args) throws Exception {
        start(Config.load(args));
    }

    public static Javalin start(Config config) throws Exception {
        Corpus corpus = new Corpus(Path.of(config.get("CORPUS_DIR", "workload/corpus")));
        int maxBookId = config.getInt("MAX_BOOK_ID", 100_000);
        int latencyMs = config.getInt("LATENCY_MS", 0);
        Javalin app = Javalin.create(c -> c.showJavalinBanner = false);
        app.get("/{id}", ctx -> {
            int id;
            try {
                id = Integer.parseInt(ctx.pathParam("id"));
            } catch (NumberFormatException e) {
                ctx.status(404);
                return;
            }
            if (id <= 0 || (id > maxBookId && id < Corpus.MARKER_BASE)) {
                ctx.status(404);
                return;
            }
            if (latencyMs > 0) {
                Thread.sleep(latencyMs);
            }
            ctx.contentType("text/plain; charset=utf-8").result(corpus.text(id));
        });
        app.start(config.getInt("PORT", 7900));
        System.out.println("Mock Gutenberg serving " + corpus.size() + " real books, IDs up to " + maxBookId
                + ", on port " + config.getInt("PORT", 7900));
        return app;
    }
}
