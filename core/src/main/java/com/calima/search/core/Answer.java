package com.calima.search.core;

import java.util.List;
import java.util.Map;

/** A search response and the index version it was computed from. */
public record Answer(long version, long total, List<Map<String, Object>> results) {
}
