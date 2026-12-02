package com.calima.search.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Regression for correction 4 of the Stage 2 review: in Java 17 the request timeout stops at the
 * headers, so a server that sends them and then trickles the body kept the caller far beyond the
 * declared timeout. The deadline must cover the whole response.
 */
class HttpDeadlineTest {

    private HttpServer server;
    private String url;

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/slow-body", exchange -> {
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream out = exchange.getResponseBody()) {
                for (int i = 0; i < 30; i++) {
                    out.write('x');
                    out.flush();
                    Thread.sleep(100);
                }
            } catch (Exception ignored) {
                // the client gave up
            }
        });
        server.createContext("/fast", exchange -> {
            byte[] body = "{\"ok\":true}".getBytes();
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.setExecutor(java.util.concurrent.Executors.newCachedThreadPool());
        server.start();
        url = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void aSlowBodyFailsAtTheDeadline() {
        long start = System.nanoTime();
        assertThrows(HttpTimeoutException.class, () -> new Http().get(url + "/slow-body", Duration.ofMillis(500)));
        long elapsedMs = (System.nanoTime() - start) / 1_000_000;
        // The body would take 3 s; the call must give up close to its 500 ms deadline.
        assertTrue(elapsedMs < 1500, "returned after " + elapsedMs + " ms");
    }

    @Test
    void aCompleteResponseWithinTheDeadlineIsReturned() throws Exception {
        Http.Response response = new Http().get(url + "/fast", Duration.ofSeconds(2));
        assertEquals(200, response.status());
        assertTrue(response.json().get("ok").getAsBoolean());
    }
}
