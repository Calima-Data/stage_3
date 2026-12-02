package com.calima.search.worker;

import com.calima.search.common.Config;
import java.util.Arrays;

/**
 * Entry point of {@code worker.jar}.
 *
 * <pre>
 *   java -DCONFIG=deploy/designA/worker.properties -jar worker.jar [KEY=value ...]
 *   java -DCONFIG=deploy/designA/worker.properties -jar worker.jar supervise [KEY=value ...]
 * </pre>
 * The second form runs the worker under a {@link Supervisor}, which restarts it after a controlled
 * stop; it is how every worker runs in the lab so that fault injection can be automated.
 */
public final class WorkerMain {

    private WorkerMain() {
    }

    public static void main(String[] args) throws Exception {
        // Hazelcast and Jetty are verbose at INFO; their warnings are kept.
        setDefault("org.slf4j.simpleLogger.log.com.hazelcast", "warn");
        setDefault("org.slf4j.simpleLogger.log.org.eclipse.jetty", "warn");
        setDefault("org.slf4j.simpleLogger.showDateTime", "true");
        setDefault("org.slf4j.simpleLogger.dateTimeFormat", "HH:mm:ss.SSS");
        if (args.length > 0 && args[0].equals("supervise")) {
            Supervisor.run(Arrays.copyOfRange(args, 1, args.length));
            return;
        }
        WorkerApp.start(Config.load(args));
    }

    private static void setDefault(String name, String value) {
        if (System.getProperty(name) == null) {
            System.setProperty(name, value);
        }
    }
}
