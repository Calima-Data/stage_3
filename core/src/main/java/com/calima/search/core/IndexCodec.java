package com.calima.search.core;

import com.calima.search.common.Json;
import com.google.gson.reflect.TypeToken;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/** The wire form of an index update in design A: gzip-compressed JSON. */
public final class IndexCodec {

    private record Wire(BookMeta meta, Map<String, Integer> tf) {
    }

    private static final Type WIRE = new TypeToken<Wire>() { }.getType();

    private IndexCodec() {
    }

    public static byte[] encode(BookIndex index) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (Writer writer = new OutputStreamWriter(new GZIPOutputStream(bytes), StandardCharsets.UTF_8)) {
            Json.GSON.toJson(new Wire(index.meta(), index.frequencies()), writer);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bytes.toByteArray();
    }

    public static BookIndex decode(byte[] encoded) {
        try (Reader reader = new InputStreamReader(new GZIPInputStream(new ByteArrayInputStream(encoded)),
                StandardCharsets.UTF_8)) {
            Wire wire = Json.GSON.fromJson(reader, WIRE);
            return new BookIndex(wire.meta(), wire.tf());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
