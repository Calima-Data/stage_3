package com.calima.search.tools;

import com.calima.search.common.Http;
import java.io.BufferedWriter;
import java.io.IOException;
import java.net.URLEncoder;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** Search workloads against the gateway, and the statistics the report uses. */
final class Load {

    /** One request: when it was sent, how it ended, and who served it. */
    record Sample(long sentAtMs, double latencyMs, int status, String backend, String error, String query) {
        boolean ok() {
            return status == 200;
        }

        String csv(String tag) {
            return tag + "," + sentAtMs + "," + String.format(Locale.ROOT, "%.3f", latencyMs) + "," + status + ","
                    + (backend == null ? "" : backend) + "," + (error == null ? "" : error) + ",\"" + query.replace("\"", "'") + "\"";
        }
    }

    static final String CSV_HEADER = "tag,sent_at_ms,latency_ms,status,backend,error,query";
    static final Duration TIMEOUT = Duration.ofSeconds(5);

    private Load() {
    }

    static List<String> queries(Path file) throws IOException {
        List<String> queries = new ArrayList<>();
        for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            String query = line.replaceAll("#.*", "").trim();
            if (!query.isEmpty()) {
                queries.add(query);
            }
        }
        return queries;
    }

    static Sample request(Http http, String gateway, String query) {
        long sent = System.currentTimeMillis();
        long start = System.nanoTime();
        try {
            Http.Response response = http.get(gateway + "/search?q=" + URLEncoder.encode(query, StandardCharsets.UTF_8), TIMEOUT);
            return new Sample(sent, (System.nanoTime() - start) / 1e6, response.status(), response.header("X-Backend"),
                    response.status() == 200 ? null : "http_" + response.status(), query);
        } catch (HttpTimeoutException e) {
            return new Sample(sent, (System.nanoTime() - start) / 1e6, 0, null, "timeout", query);
        } catch (IOException e) {
            return new Sample(sent, (System.nanoTime() - start) / 1e6, 0, null, "connection", query);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new Sample(sent, 0, 0, null, "interrupted", query);
        }
    }

    /**
     * Closed loop: {@code clients} threads each send the next query as soon as the previous answer
     * arrives. Samples sent during the warm-up are returned separately so they can be discarded.
     */
    static List<Sample> closedLoop(String gateway, List<String> queries, int clients, long warmupMs, long windowMs, long seed)
            throws InterruptedException {
        long start = System.currentTimeMillis();
        long end = start + warmupMs + windowMs;
        ConcurrentLinkedQueue<Sample> samples = new ConcurrentLinkedQueue<>();
        List<Thread> threads = new ArrayList<>();
        for (int c = 0; c < clients; c++) {
            Random random = new Random(seed * 1000 + c);
            Http http = new Http(Duration.ofSeconds(2));
            Thread thread = new Thread(() -> {
                while (System.currentTimeMillis() < end) {
                    Sample sample = request(http, gateway, queries.get(random.nextInt(queries.size())));
                    if (sample.sentAtMs() >= start + warmupMs) {
                        samples.add(sample);
                    }
                }
            }, "client-" + c);
            thread.start();
            threads.add(thread);
        }
        for (Thread thread : threads) {
            thread.join();
        }
        return new ArrayList<>(samples);
    }

    /** Open loop: a fixed number of requests per second, whatever the answers do, until stopped. */
    static final class OpenLoop implements AutoCloseable {
        private final ScheduledExecutorService ticker = Executors.newSingleThreadScheduledExecutor();
        private final ExecutorService senders = Executors.newFixedThreadPool(256);
        final ConcurrentLinkedQueue<Sample> samples = new ConcurrentLinkedQueue<>();
        private final AtomicInteger next = new AtomicInteger();

        OpenLoop(String gateway, List<String> queries, double perSecond, long seed) {
            Random random = new Random(seed);
            List<String> order = new ArrayList<>();
            for (int i = 0; i < 100_000; i++) {
                order.add(queries.get(random.nextInt(queries.size())));
            }
            Http http = new Http(Duration.ofSeconds(2));
            long periodMicros = Math.max(1, (long) (1_000_000 / perSecond));
            ticker.scheduleAtFixedRate(() -> {
                String query = order.get(next.getAndIncrement() % order.size());
                senders.submit(() -> samples.add(request(http, gateway, query)));
            }, 0, periodMicros, TimeUnit.MICROSECONDS);
        }

        @Override
        public void close() throws InterruptedException {
            ticker.shutdownNow();
            senders.shutdown();
            senders.awaitTermination(10, TimeUnit.SECONDS);
        }
    }

    static void write(BufferedWriter writer, String tag, List<Sample> samples) throws IOException {
        for (Sample sample : samples) {
            writer.write(sample.csv(tag));
            writer.write('\n');
        }
        writer.flush();
    }

    /** Successful queries per second, latency mean, p95 and maximum, and the failures by kind. */
    static Map<String, Object> summarize(List<Sample> samples, double windowSeconds) {
        Map<String, Object> s = new LinkedHashMap<>();
        double[] latencies = samples.stream().filter(Sample::ok).mapToDouble(Sample::latencyMs).sorted().toArray();
        long ok = latencies.length;
        s.put("requests", samples.size());
        s.put("successful", ok);
        s.put("errors", samples.stream().filter(x -> !x.ok() && !"timeout".equals(x.error())).count());
        s.put("timeouts", samples.stream().filter(x -> "timeout".equals(x.error())).count());
        s.put("window_s", windowSeconds);
        s.put("qps", round(ok / windowSeconds));
        s.put("mean_ms", round(Arrays.stream(latencies).average().orElse(0)));
        s.put("p50_ms", round(percentile(latencies, 50)));
        s.put("p95_ms", round(percentile(latencies, 95)));
        s.put("p99_ms", round(percentile(latencies, 99)));
        s.put("max_ms", round(latencies.length == 0 ? 0 : latencies[latencies.length - 1]));
        Map<String, Long> byBackend = new LinkedHashMap<>();
        samples.stream().filter(Sample::ok).forEach(x -> byBackend.merge(String.valueOf(x.backend()), 1L, Long::sum));
        s.put("served_by", byBackend);
        return s;
    }

    static double percentile(double[] sorted, double p) {
        if (sorted.length == 0) {
            return 0;
        }
        int index = (int) Math.ceil(p / 100.0 * sorted.length) - 1;
        return sorted[Math.max(0, Math.min(sorted.length - 1, index))];
    }

    static double round(double value) {
        return Math.round(value * 100) / 100.0;
    }
}
