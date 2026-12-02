package com.calima.search.common;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * The HTTP client every process uses to call another one.
 *
 * <p><b>Deadline.</b> In Java 17, {@link HttpRequest.Builder#timeout} only bounds the wait for the
 * response headers: a server that sends its headers and then the body slowly can keep the caller
 * far beyond the declared timeout (correction 4 of the Stage 2 review). Here every call has one
 * deadline that covers connection, headers and the whole body, enforced on the future that
 * delivers the complete response; when it passes, the exchange is cancelled and the caller gets
 * an {@link HttpTimeoutException}.
 */
public final class Http {

    /** A complete response. */
    public record Response(int status, byte[] body, Map<String, java.util.List<String>> headers) {

        public String text() {
            return new String(body, StandardCharsets.UTF_8);
        }

        /** The body as a JSON object, or null when it is not one. */
        public JsonObject json() {
            try {
                JsonElement element = JsonParser.parseString(text());
                return element.isJsonObject() ? element.getAsJsonObject() : null;
            } catch (RuntimeException e) {
                return null;
            }
        }

        public String header(String name) {
            for (Map.Entry<String, java.util.List<String>> entry : headers.entrySet()) {
                if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(name) && !entry.getValue().isEmpty()) {
                    return entry.getValue().get(0);
                }
            }
            return null;
        }

        public String errorCode() {
            JsonObject json = json();
            return json != null && json.has("error") ? json.get("error").getAsString() : null;
        }
    }

    private final HttpClient client;

    public Http(Duration connectTimeout) {
        this.client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
                .followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(connectTimeout).build();
    }

    public Http() {
        this(Duration.ofSeconds(2));
    }

    public Response get(String url, Duration deadline, String... headers) throws IOException, InterruptedException {
        return send(builder(url, headers).GET(), deadline);
    }

    public Response post(String url, Duration deadline, String... headers) throws IOException, InterruptedException {
        return send(builder(url, headers).POST(HttpRequest.BodyPublishers.noBody()), deadline);
    }

    /** POSTs a JSON document. */
    public Response postJson(String url, Object body, Duration deadline, String... headers) throws IOException, InterruptedException {
        String[] all = new String[headers.length + 2];
        all[0] = "Content-Type";
        all[1] = "application/json";
        System.arraycopy(headers, 0, all, 2, headers.length);
        return send(builder(url, all)
                .POST(HttpRequest.BodyPublishers.ofString(Json.GSON.toJson(body), StandardCharsets.UTF_8)), deadline);
    }

    /** PUTs raw bytes. */
    public Response put(String url, byte[] body, Duration deadline, String... headers) throws IOException, InterruptedException {
        return send(builder(url, headers).PUT(HttpRequest.BodyPublishers.ofByteArray(body)), deadline);
    }

    private static HttpRequest.Builder builder(String url, String... headers) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url));
        for (int i = 0; i + 1 < headers.length; i += 2) {
            builder.header(headers[i], headers[i + 1]);
        }
        return builder;
    }

    private Response send(HttpRequest.Builder builder, Duration deadline) throws IOException, InterruptedException {
        // The header timeout is kept as well, so a silent server fails as early as before.
        HttpRequest request = builder.timeout(deadline).build();
        CompletableFuture<HttpResponse<byte[]>> future = client.sendAsync(request, HttpResponse.BodyHandlers.ofByteArray());
        try {
            HttpResponse<byte[]> response = future.get(deadline.toMillis(), TimeUnit.MILLISECONDS);
            return new Response(response.statusCode(), response.body(), response.headers().map());
        } catch (TimeoutException e) {
            future.cancel(true);
            throw new HttpTimeoutException("No complete response from " + request.uri() + " within " + deadline.toMillis() + " ms");
        } catch (InterruptedException e) {
            future.cancel(true);
            throw e;
        } catch (CancellationException e) {
            throw new IOException("Request to " + request.uri() + " was cancelled", e);
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof IOException io) {
                throw io;
            }
            throw new IOException("Request to " + request.uri() + " failed: " + cause, cause);
        }
    }
}
