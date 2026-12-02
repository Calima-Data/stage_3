package com.calima.search.tools;

import com.calima.search.common.Http;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Checks that every ready search backend answers the query set exactly as the reference does: the
 * same number of matches and the same first ten books in the same order. Each backend is queried
 * directly, not through the gateway, so that one wrong replica cannot hide behind the others.
 */
final class Equivalence {

    private Equivalence() {
    }

    static Map<String, Object> check(Cluster cluster, Map<String, Reference.Expected> expected) throws Exception {
        Http http = new Http(Duration.ofSeconds(2));
        List<Map<String, Object>> mismatches = new ArrayList<>();
        Map<String, Object> perBackend = new LinkedHashMap<>();
        for (JsonObject backend : cluster.searchPool()) {
            String id = backend.get("worker_id").getAsString();
            String url = backend.get("url").getAsString();
            int matched = 0;
            for (Map.Entry<String, Reference.Expected> entry : expected.entrySet()) {
                Http.Response response = http.get(url + "/search?limit=10&q=" + URLEncoder.encode(entry.getKey(), StandardCharsets.UTF_8),
                        Duration.ofSeconds(30));
                JsonObject body = response.json();
                List<Integer> top = new ArrayList<>();
                long total = -1;
                if (response.status() == 200 && body != null) {
                    total = body.get("total").getAsLong();
                    for (JsonElement result : body.getAsJsonArray("results")) {
                        top.add(result.getAsJsonObject().get("book_id").getAsInt());
                    }
                }
                if (total == entry.getValue().total() && top.equals(entry.getValue().top())) {
                    matched++;
                } else if (mismatches.size() < 50) {
                    Map<String, Object> mismatch = new LinkedHashMap<>();
                    mismatch.put("backend", id);
                    mismatch.put("query", entry.getKey());
                    mismatch.put("status", response.status());
                    mismatch.put("expected_total", entry.getValue().total());
                    mismatch.put("got_total", total);
                    mismatch.put("expected_top", entry.getValue().top());
                    mismatch.put("got_top", top);
                    mismatches.add(mismatch);
                }
            }
            perBackend.put(id, matched + "/" + expected.size());
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("queries", expected.size());
        result.put("matching_per_backend", perBackend);
        result.put("all_equal", mismatches.isEmpty() && !perBackend.isEmpty());
        result.put("mismatches", mismatches);
        return result;
    }
}
