package com.calima.search.worker;

import com.calima.search.common.Http;
import com.calima.search.common.Json;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The worker's calls to the coordinator. Every call has a total deadline. */
public final class CoordinatorClient {

    /** A claimed task. For index tasks, {@code holders} lists the nodes that store the document. */
    public record Claim(int bookId, String token, String type, int attempt, String sha256, List<Peer> holders,
                        List<Peer> replicaTargets) {
    }

    public record Peer(String workerId, String url, boolean alive) {
    }

    /** The coordinator refused a completion because the claim is no longer current. */
    public static final class StaleClaimException extends Exception {
        public StaleClaimException(String message) {
            super(message);
        }
    }

    /** The coordinator does not know this worker, for instance after it restarted. */
    public static final class UnknownWorkerException extends Exception {
        public UnknownWorkerException() {
            super("unknown worker");
        }
    }

    private final String baseUrl;
    private final String workerId;
    private final Http http = new Http(Duration.ofSeconds(2));
    private final Duration deadline;

    public CoordinatorClient(String baseUrl, String workerId, Duration deadline) {
        this.baseUrl = baseUrl;
        this.workerId = workerId;
        this.deadline = deadline;
    }

    public String baseUrl() {
        return baseUrl;
    }

    public JsonObject register(Map<String, Object> registration) throws IOException, InterruptedException {
        Http.Response response = http.postJson(baseUrl + "/workers/register", registration, deadline);
        if (response.status() != 200) {
            throw new IOException("Registration refused (" + response.status() + "): " + response.text());
        }
        return response.json();
    }

    /** The next task of this type, or null when there is none. */
    public Claim claim(String type) throws IOException, InterruptedException, UnknownWorkerException {
        Http.Response response = http.postJson(baseUrl + "/tasks/claim", Map.of("worker_id", workerId, "type", type), deadline);
        if (response.status() == 204) {
            return null;
        }
        if (response.status() == 404) {
            throw new UnknownWorkerException();
        }
        if (response.status() != 200) {
            throw new IOException("Claim failed (" + response.status() + "): " + response.text());
        }
        JsonObject body = response.json();
        return new Claim(body.get("book_id").getAsInt(), body.get("token").getAsString(), type, body.get("attempt").getAsInt(),
                text(body, "sha256"), peers(body, "holders"), peers(body, "replica_targets"));
    }

    public void ingested(Claim claim, String sha256, long headerBytes, long bodyBytes, List<String> holders)
            throws IOException, InterruptedException, StaleClaimException {
        complete("/tasks/" + claim.bookId() + "/ingested", Map.of("worker_id", workerId, "token", claim.token(),
                "sha256", sha256, "header_bytes", headerBytes, "body_bytes", bodyBytes, "holders", holders));
    }

    /** Design A: appends the update to the index log. Returns its version. */
    public long appendToLog(Claim claim, String sha256, int postings, int words, String payloadBase64)
            throws IOException, InterruptedException, StaleClaimException {
        return complete("/index-log", Map.of("worker_id", workerId, "token", claim.token(), "book_id", claim.bookId(),
                "sha256", sha256, "postings", postings, "words", words, "payload", payloadBase64)).get("version").getAsLong();
    }

    /** Design B: records an update already published to the shared index. */
    public void indexed(Claim claim, int postings, int words, long version)
            throws IOException, InterruptedException, StaleClaimException {
        complete("/tasks/" + claim.bookId() + "/indexed", Map.of("worker_id", workerId, "token", claim.token(),
                "postings", postings, "words", words, "version", version));
    }

    public void failed(Claim claim, String error, boolean retryable) throws IOException, InterruptedException {
        try {
            complete("/tasks/" + claim.bookId() + "/failed", Map.of("worker_id", workerId, "token", claim.token(),
                    "error", error.length() > 500 ? error.substring(0, 500) : error, "retryable", retryable));
        } catch (StaleClaimException e) {
            // Somebody else owns the task now; nothing to report.
        }
    }

    /** Design A: index updates after a version. */
    public JsonObject indexLog(long after, long maxBytes) throws IOException, InterruptedException {
        Http.Response response = http.get(baseUrl + "/index-log?after=" + after + "&max_bytes=" + maxBytes, Duration.ofSeconds(30));
        if (response.status() != 200 || response.json() == null) {
            throw new IOException("Index log answered " + response.status());
        }
        return response.json();
    }

    public List<String> hazelcastMembers() throws IOException, InterruptedException {
        Http.Response response = http.get(baseUrl + "/registry/hazelcast", deadline);
        List<String> members = new ArrayList<>();
        if (response.status() == 200 && response.json() != null) {
            response.json().getAsJsonArray("members").forEach(m -> members.add(m.getAsString()));
        }
        return members;
    }

    private JsonObject complete(String path, Map<String, Object> body) throws IOException, InterruptedException, StaleClaimException {
        Http.Response response = http.postJson(baseUrl + path, body, deadline);
        if (response.status() == 409) {
            throw new StaleClaimException(response.text());
        }
        if (response.status() != 200) {
            throw new IOException(path + " answered " + response.status() + ": " + response.text());
        }
        return response.json();
    }

    private static List<Peer> peers(JsonObject body, String field) {
        List<Peer> peers = new ArrayList<>();
        JsonElement array = body.get(field);
        if (array != null && array.isJsonArray()) {
            for (JsonElement element : array.getAsJsonArray()) {
                JsonObject peer = element.getAsJsonObject();
                peers.add(new Peer(peer.get("worker_id").getAsString(), text(peer, "url"),
                        !peer.has("alive") || peer.get("alive").getAsBoolean()));
            }
        }
        return peers;
    }

    private static String text(JsonObject object, String name) {
        JsonElement value = object.get(name);
        return value == null || value.isJsonNull() ? null : value.getAsString();
    }

    static String json(Object value) {
        return Json.GSON.toJson(value);
    }
}
