package com.calima.search.common;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

/**
 * Configuration lookup, from the highest priority to the lowest: explicit overrides (used by
 * tests and by {@code KEY=value} command-line arguments), environment variables, system
 * properties, the file named by {@code CONFIG}, the module's bundled {@code application.properties},
 * and finally the default given by the caller.
 *
 * <p>The {@code CONFIG} file is how one deployment configuration is shared by every machine of a
 * design: {@code java -DCONFIG=deploy/designA/worker.properties -jar worker.jar}.
 */
public final class Config {

    private final Map<String, String> overrides = new HashMap<>();
    private final Properties file = new Properties();
    private final Properties defaults = new Properties();

    private Config() {
    }

    /** Loads the bundled defaults, the optional CONFIG file and the {@code KEY=value} arguments. */
    public static Config load(String... args) {
        Config config = new Config();
        try (InputStream in = Config.class.getClassLoader().getResourceAsStream("application.properties")) {
            if (in != null) {
                config.defaults.load(in);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        for (String arg : args) {
            int equals = arg.indexOf('=');
            if (equals > 0) {
                config.overrides.put(arg.substring(0, equals).trim(), arg.substring(equals + 1).trim());
            }
        }
        String configFile = config.get("CONFIG", null);
        if (configFile != null) {
            try (Reader reader = Files.newBufferedReader(Path.of(configFile), StandardCharsets.UTF_8)) {
                config.file.load(reader);
            } catch (IOException e) {
                throw new UncheckedIOException("Cannot read CONFIG file " + configFile, e);
            }
        }
        return config;
    }

    /** A configuration with only these values and the bundled defaults, for tests. */
    public static Config of(Map<String, String> values) {
        Config config = load();
        config.overrides.putAll(values);
        return config;
    }

    /** Returns a copy with one more override, so a component can be started with a variant. */
    public Config with(String name, String value) {
        Config copy = new Config();
        copy.overrides.putAll(overrides);
        copy.overrides.put(name, value);
        copy.file.putAll(file);
        copy.defaults.putAll(defaults);
        return copy;
    }

    public String get(String name, String fallback) {
        String value = overrides.get(name);
        if (blank(value)) {
            value = System.getenv(name);
        }
        if (blank(value)) {
            value = System.getProperty(name);
        }
        if (blank(value)) {
            value = file.getProperty(name);
        }
        if (blank(value)) {
            value = defaults.getProperty(name);
        }
        return blank(value) ? fallback : value.trim();
    }

    public int getInt(String name, int fallback) {
        String value = get(name, null);
        if (value == null) {
            return fallback;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Configuration " + name + " must be an integer, got: " + value);
        }
    }

    public boolean getBoolean(String name, boolean fallback) {
        String value = get(name, null);
        return value == null ? fallback : Boolean.parseBoolean(value);
    }

    /** A comma-separated value, such as a list of roles or endpoints. */
    public List<String> getList(String name, String fallback) {
        List<String> values = new ArrayList<>();
        String raw = get(name, fallback);
        if (raw == null) {
            return values;
        }
        for (String part : raw.split(",")) {
            if (!part.isBlank()) {
                values.add(part.trim());
            }
        }
        return values;
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
