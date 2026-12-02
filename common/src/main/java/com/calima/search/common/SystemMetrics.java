package com.calima.search.common;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryUsage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Resource use of this process and of its host, reported by every process so that the benchmark
 * runner can record CPU, memory and network per node.
 *
 * <p>Everything slow is sampled by a background thread once a second, and {@link #snapshot()} only
 * reads the last sample: on Windows a CPU-load query alone takes about 100 ms, which must never
 * delay a health check.
 *
 * <p>Network counters are the host's totals over all non-loopback interfaces, read from
 * {@code /proc/net/dev} on Linux and from {@code netstat -e} on Windows, which need no
 * administrator rights. They include every process on the host, which is what "network use per
 * node" means; the runner reports differences between two samples.
 */
public final class SystemMetrics {

    private static final String OS = System.getProperty("os.name", "").toLowerCase();
    private static volatile long rxBytes = -1;
    private static volatile long txBytes = -1;
    private static volatile double processCpu = -1;
    private static volatile double hostCpu = -1;
    private static volatile long memoryTotalMb = -1;
    private static volatile long memoryFreeMb = -1;
    private static ScheduledExecutorService sampler;

    private SystemMetrics() {
    }

    /** Starts the background sampling, once per process. */
    public static synchronized void start() {
        if (sampler == null) {
            sampler = Executors.newScheduledThreadPool(2, r -> {
                Thread thread = new Thread(r, "metrics-sampler");
                thread.setDaemon(true);
                return thread;
            });
            sampler.scheduleWithFixedDelay(SystemMetrics::sampleCpu, 0, 1, TimeUnit.SECONDS);
            sampler.scheduleWithFixedDelay(SystemMetrics::sampleNetwork, 0, 2, TimeUnit.SECONDS);
        }
    }

    public static Map<String, Object> snapshot() {
        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("process_cpu", processCpu);
        metrics.put("host_cpu", hostCpu);
        metrics.put("host_memory_total_mb", memoryTotalMb);
        metrics.put("host_memory_free_mb", memoryFreeMb);
        metrics.put("cores", Runtime.getRuntime().availableProcessors());
        MemoryUsage heap = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage();
        metrics.put("heap_used_mb", heap.getUsed() / (1024 * 1024));
        metrics.put("heap_committed_mb", heap.getCommitted() / (1024 * 1024));
        metrics.put("heap_max_mb", heap.getMax() / (1024 * 1024));
        metrics.put("jvm_threads", ManagementFactory.getThreadMXBean().getThreadCount());
        metrics.put("net_rx_bytes", rxBytes);
        metrics.put("net_tx_bytes", txBytes);
        metrics.put("sampled_at_ms", System.currentTimeMillis());
        return metrics;
    }

    private static double round(double value) {
        return value < 0 ? -1 : Math.round(value * 1000) / 1000.0;
    }

    private static void sampleCpu() {
        try {
            java.lang.management.OperatingSystemMXBean os = ManagementFactory.getOperatingSystemMXBean();
            if (os instanceof com.sun.management.OperatingSystemMXBean sun) {
                processCpu = round(sun.getProcessCpuLoad());
                hostCpu = round(sun.getCpuLoad());
                memoryTotalMb = sun.getTotalMemorySize() / (1024 * 1024);
                memoryFreeMb = sun.getFreeMemorySize() / (1024 * 1024);
            }
        } catch (RuntimeException e) {
            processCpu = -1;
            hostCpu = -1;
        }
    }

    private static void sampleNetwork() {
        try {
            if (OS.contains("linux")) {
                sampleLinux();
            } else if (OS.contains("win")) {
                sampleWindows();
            }
        } catch (IOException | RuntimeException e) {
            rxBytes = -1;
            txBytes = -1;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static void sampleLinux() throws IOException {
        long rx = 0;
        long tx = 0;
        List<String> lines = Files.readAllLines(Path.of("/proc/net/dev"));
        for (String line : lines.subList(Math.min(2, lines.size()), lines.size())) {
            String[] parts = line.trim().split("[:\\s]+");
            if (parts.length > 9 && !parts[0].equals("lo")) {
                rx += Long.parseLong(parts[1]);
                tx += Long.parseLong(parts[9]);
            }
        }
        rxBytes = rx;
        txBytes = tx;
    }

    /** {@code netstat -e} prints a line "Bytes <received> <sent>" in every Windows language tested. */
    private static void sampleWindows() throws IOException, InterruptedException {
        Process process = new ProcessBuilder("netstat", "-e").redirectErrorStream(true).start();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String[] parts = line.trim().split("\\s+");
                if (parts.length == 3 && parts[0].equalsIgnoreCase("Bytes")) {
                    rxBytes = Long.parseLong(parts[1]);
                    txBytes = Long.parseLong(parts[2]);
                }
            }
        }
        process.waitFor(5, TimeUnit.SECONDS);
    }
}
