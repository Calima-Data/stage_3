package com.calima.search.common;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Strict parser of the book submission body: {@code {"book_ids":[1,2]}} or {@code {"from":1,"to":100}}.
 *
 * <p>Correction 3 of the Stage 2 review: the old parser used {@code getAsInt}, which turns 1.5 into
 * 1 and the string "12" into 12, and it looped with an {@code int} that overflowed when {@code to}
 * was {@link Integer#MAX_VALUE}. Here an ID must be a JSON number with an exact integer value in
 * [1, 2147483647]; anything else is a 400, never a different ID; and ranges are walked with a long.
 */
public final class BookIds {

    public static final int MAX_BOOKS_PER_REQUEST = 100_000;

    private BookIds() {
    }

    public static List<Integer> parse(String raw) {
        JsonObject body;
        try {
            JsonElement element = JsonParser.parseString(raw == null ? "" : raw);
            if (!element.isJsonObject()) {
                throw invalid("the body must be a JSON object");
            }
            body = element.getAsJsonObject();
        } catch (ApiException e) {
            throw e;
        } catch (RuntimeException e) {
            throw invalid("the body is not valid JSON");
        }
        boolean list = body.has("book_ids");
        boolean range = body.has("from") || body.has("to");
        if (list == range) {
            throw invalid("give either book_ids or from and to");
        }
        Set<Integer> ids = new LinkedHashSet<>();
        if (list) {
            JsonElement array = body.get("book_ids");
            if (!array.isJsonArray()) {
                throw invalid("book_ids must be an array");
            }
            JsonArray values = array.getAsJsonArray();
            if (values.size() > MAX_BOOKS_PER_REQUEST) {
                throw invalid("at most " + MAX_BOOKS_PER_REQUEST + " books per request");
            }
            for (JsonElement value : values) {
                ids.add(id(value, "book_ids"));
            }
        } else {
            if (!body.has("from") || !body.has("to")) {
                throw invalid("a range needs both from and to");
            }
            long from = id(body.get("from"), "from");
            long to = id(body.get("to"), "to");
            if (to < from || to - from + 1 > MAX_BOOKS_PER_REQUEST) {
                throw invalid("the range must satisfy from <= to and hold at most " + MAX_BOOKS_PER_REQUEST + " books");
            }
            for (long id = from; id <= to; id++) {
                ids.add((int) id);
            }
        }
        if (ids.isEmpty()) {
            throw invalid("no book IDs given");
        }
        return new ArrayList<>(ids);
    }

    private static int id(JsonElement value, String field) {
        if (value == null || !value.isJsonPrimitive() || !((JsonPrimitive) value).isNumber()) {
            throw invalid(field + " must contain JSON numbers, got: " + value);
        }
        BigDecimal number;
        try {
            number = value.getAsBigDecimal();
        } catch (NumberFormatException e) {
            throw invalid(field + " contains a malformed number: " + value);
        }
        BigDecimal integral;
        try {
            integral = new BigDecimal(number.toBigIntegerExact());
        } catch (ArithmeticException e) {
            throw invalid(field + " must contain whole numbers, got: " + value);
        }
        if (integral.signum() <= 0 || integral.compareTo(BigDecimal.valueOf(Integer.MAX_VALUE)) > 0) {
            throw invalid(field + " must be between 1 and " + Integer.MAX_VALUE + ", got: " + value);
        }
        return integral.intValueExact();
    }

    private static ApiException invalid(String detail) {
        return new ApiException(400, "invalid_body",
                "Expected {\"book_ids\":[1,2,...]} or {\"from\":1,\"to\":100} with whole positive IDs: " + detail);
    }
}
