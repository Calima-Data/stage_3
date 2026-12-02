package com.calima.search.gateway;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.calima.search.common.Config;
import com.calima.search.common.Http;
import com.calima.search.common.Json;
import io.javalin.Javalin;
import java.net.ServerSocket;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The gateway routes to ready backends in turn, skips a dead one without failing the request, and translates paths. */
class GatewayTest {

    @TempDir
    Path dir;
    private Javalin coordinator;
    private Javalin backend1;
    private Javalin backend2;
    private GatewayApp.Running gateway;
    private int gatewayPort;

    private static int freePort() throws Exception {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }

    private static Javalin backend(String id) {
        return Javalin.create(c -> c.showJavalinBanner = false)
                .get("/search", ctx -> Json.respond(ctx, 200, Map.of("worker", id, "q", ctx.queryParam("q"), "limit", String.valueOf(ctx.queryParam("limit")))))
                .start(0);
    }

    @BeforeEach
    void start() throws Exception {
        backend1 = backend("w1");
        backend2 = backend("w2");
        int dead = freePort();
        List<Map<String, Object>> backends = List.of(
                Map.of("worker_id", "w1", "url", "http://127.0.0.1:" + backend1.port()),
                Map.of("worker_id", "w2", "url", "http://127.0.0.1:" + backend2.port()),
                Map.of("worker_id", "dead", "url", "http://127.0.0.1:" + dead));
        coordinator = Javalin.create(c -> c.showJavalinBanner = false)
                .get("/registry/search", ctx -> Json.respond(ctx, 200, Map.of("backends", backends))).start(0);
        gatewayPort = freePort();
        gateway = GatewayApp.create(Config.of(Map.of("COORDINATOR_URL", "http://127.0.0.1:" + coordinator.port(),
                "DATA_DIR", dir.toString(), "POOL_REFRESH_MS", "100", "EJECT_MS", "60000")));
        gateway.publicServer().start(gatewayPort);
        gateway.adminServer().start(freePort());
        Thread.sleep(500);
    }

    @AfterEach
    void stop() {
        gateway.stop();
        coordinator.stop();
        backend1.stop();
        backend2.stop();
    }

    @Test
    void routesAroundADeadBackendWithoutFailingRequests() throws Exception {
        Http http = new Http();
        Set<String> servedBy = new HashSet<>();
        for (int i = 0; i < 12; i++) {
            Http.Response response = http.get("http://127.0.0.1:" + gatewayPort + "/search?q=whale", Duration.ofSeconds(5));
            assertEquals(200, response.status(), "request " + i);
            servedBy.add(response.header("X-Backend"));
            assertTrue(response.header("X-Request-Id") != null);
        }
        assertEquals(Set.of("w1", "w2"), servedBy);
    }

    @Test
    void translatesTheCourseClientRoute() throws Exception {
        Http.Response response = new Http().get("http://127.0.0.1:" + gatewayPort + "/documents/white+whale", Duration.ofSeconds(5));
        assertEquals(200, response.status());
        assertEquals("white whale", response.json().get("q").getAsString());
        assertEquals("10", response.json().get("limit").getAsString());
    }
}
