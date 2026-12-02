package com.calima.search.worker;

import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Keeps one worker process running on a machine, the way a service manager would.
 *
 * <p>The worker is a separate JVM. When it exits with {@link WorkerApp#HALT_EXIT_CODE} after a
 * controlled stop ({@code POST /internal/admin/halt?down_ms=...}), the supervisor waits until the
 * requested restart time and starts it again; that is a real loss of the node's application
 * process for a known duration, which makes fault experiments repeatable without anyone at the
 * keyboard. After any other non-zero exit (a crash) it restarts the worker after two seconds. A
 * zero exit, or stopping the supervisor with Ctrl+C, ends both.
 *
 * <p>The supervisor is node infrastructure: it holds no data and serves no requests.
 */
final class Supervisor {

    /** Flags that let Hazelcast use its fast paths on Java 17, as its documentation recommends. */
    private static final List<String> HAZELCAST_FLAGS = List.of(
            "--add-modules", "java.se",
            "--add-exports", "java.base/jdk.internal.ref=ALL-UNNAMED",
            "--add-opens", "java.base/java.lang=ALL-UNNAMED",
            "--add-opens", "java.base/sun.nio.ch=ALL-UNNAMED",
            "--add-opens", "java.management/sun.management=ALL-UNNAMED",
            "--add-opens", "jdk.management/com.sun.management.internal=ALL-UNNAMED");

    private Supervisor() {
    }

    static void run(String[] workerArgs) throws Exception {
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        List<String> command = new ArrayList<>();
        command.add(java);
        String heap = System.getenv().getOrDefault("WORKER_HEAP", System.getProperty("WORKER_HEAP", "1g"));
        command.add("-Xmx" + heap);
        command.addAll(HAZELCAST_FLAGS);
        // The supervisor's own -D options (such as -DCONFIG=...) are passed on to the worker.
        for (String argument : ManagementFactory.getRuntimeMXBean().getInputArguments()) {
            if (argument.startsWith("-D")) {
                command.add(argument);
            }
        }
        command.add("-cp");
        command.add(System.getProperty("java.class.path"));
        command.add(WorkerMain.class.getName());
        command.addAll(List.of(workerArgs));

        Path marker = Files.createTempFile("worker-restart-at-", ".txt");
        marker.toFile().deleteOnExit();
        Process[] current = new Process[1];
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            if (current[0] != null) {
                current[0].destroyForcibly();
            }
        }));

        int restarts = 0;
        while (true) {
            Files.writeString(marker, "0");
            ProcessBuilder builder = new ProcessBuilder(command).inheritIO();
            builder.environment().put("SUPERVISOR_MARKER", marker.toString());
            log("starting worker" + (restarts > 0 ? " (restart " + restarts + ")" : "") + ": " + String.join(" ", workerArgs));
            current[0] = builder.start();
            int code = current[0].waitFor();
            if (code == 0) {
                log("worker exited normally; supervisor stops");
                return;
            }
            restarts++;
            if (code == WorkerApp.HALT_EXIT_CODE) {
                long restartAt = Long.parseLong(Files.readString(marker).trim());
                long wait = restartAt - System.currentTimeMillis();
                log("worker stopped on purpose (controlled fault); restarting in " + Math.max(0, wait) + " ms");
                if (wait > 0) {
                    Thread.sleep(wait);
                }
            } else {
                log("worker exited with status " + code + "; restarting in 2 s");
                Thread.sleep(2000);
            }
        }
    }

    private static void log(String message) {
        System.out.println(Instant.now() + " [supervisor] " + message);
        System.out.flush();
    }
}
