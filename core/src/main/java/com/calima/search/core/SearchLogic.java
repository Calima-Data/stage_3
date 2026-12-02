package com.calima.search.core;

import com.calima.search.common.Tokenizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;

/**
 * Query semantics, shared by both designs: a book must contain every query term (AND), the
 * {@code author}, {@code language} and {@code year} filters narrow the candidates, and BM25 ranks
 * them, with {@code book_id} as the tie-breaker so that pages are stable. These are the Stage 2
 * rules unchanged; only the storage behind {@link IndexView} differs between designs.
 */
public final class SearchLogic {

    public static final double BM25_K1 = 1.2;
    public static final double BM25_B = 0.75;
    private static final int MAX_FILTER_VALUES = 200;

    private record Scored(int bookId, double score) {
    }

    private final IndexView.Snapshots snapshots;
    private final ResultCache cache;
    private volatile Map<String, Object> filtersCache;
    private volatile long filtersVersion = -1;

    public SearchLogic(IndexView.Snapshots snapshots, ResultCache cache) {
        this.snapshots = snapshots;
        this.cache = cache;
    }

    public Answer search(SearchRequest request) throws Exception {
        return snapshots.read(view -> {
            long version = view.version();
            Answer cached = cache.get(request, version);
            if (cached != null) {
                return cached;
            }
            List<Scored> ranked = rank(view, request);
            int from = Math.min(request.offset(), ranked.size());
            int to = Math.min(from + request.limit(), ranked.size());
            List<Scored> page = ranked.subList(from, to);
            Map<Integer, BookMeta> metas = view.books(page.stream().map(Scored::bookId).toList());
            List<Map<String, Object>> results = new ArrayList<>(page.size());
            for (Scored scored : page) {
                Map<String, Object> result = metas.get(scored.bookId()).resultFields();
                result.put("score", Math.round(scored.score() * 10_000) / 10_000.0);
                results.add(result);
            }
            Answer answer = new Answer(version, ranked.size(), results);
            cache.put(request, answer);
            return answer;
        });
    }

    /** Book details, or null if the book is not published. */
    public Map<String, Object> book(int bookId) throws Exception {
        return snapshots.read(view -> {
            BookMeta meta = view.books(List.of(bookId)).get(bookId);
            return meta == null ? null : meta.detailFields();
        });
    }

    /** The values a front-end can offer as filters, with how many books each one would match. */
    public Map<String, Object> filters() throws Exception {
        return snapshots.read(view -> {
            long version = view.version();
            Map<String, Object> cached = filtersCache;
            if (cached != null && filtersVersion == version) {
                return cached;
            }
            List<BookMeta> books = new ArrayList<>(view.allBooks());
            Map<String, Object> filters = new LinkedHashMap<>();
            filters.put("languages", counted(books, BookMeta::language, false));
            filters.put("years", counted(books, BookMeta::year, false));
            filters.put("authors", counted(books, BookMeta::author, true));
            filtersCache = filters;
            filtersVersion = version;
            return filters;
        });
    }

    /** The ranking, on its own, for tests and for the reference answers. */
    public static List<Integer> rankedIds(IndexView view, SearchRequest request) {
        return rank(view, request).stream().map(Scored::bookId).toList();
    }

    private static List<Scored> rank(IndexView view, SearchRequest request) {
        long bookCount = view.bookCount();
        if (bookCount == 0) {
            return List.of();
        }
        double averageLength = (double) view.totalWords() / bookCount;

        List<String> terms = request.terms();
        List<Map<Integer, Integer>> postings = new ArrayList<>(terms.size());
        Set<Integer> mentioned = new HashSet<>();
        Map<String, Map<Integer, Integer>> fetched = view.postingsAll(terms);
        for (String term : terms) {
            Map<Integer, Integer> list = fetched.getOrDefault(term, Map.of());
            postings.add(list);
            mentioned.addAll(list.keySet());
        }
        // Only published books count, for the document frequencies as well as for the results.
        Map<Integer, BookMeta> published = view.books(mentioned);

        double[] idf = new double[terms.size()];
        Map<Integer, Integer> smallest = postings.get(0);
        for (int t = 0; t < terms.size(); t++) {
            long documentFrequency = postings.get(t).keySet().stream().filter(published::containsKey).count();
            idf[t] = Math.log(1 + (bookCount - documentFrequency + 0.5) / (documentFrequency + 0.5));
            if (postings.get(t).size() < smallest.size()) {
                smallest = postings.get(t);
            }
        }

        String author = request.author() == null ? null : Tokenizer.normalize(request.author());
        List<Scored> ranked = new ArrayList<>();
        for (Integer bookId : smallest.keySet()) {
            BookMeta meta = published.get(bookId);
            if (meta == null || !matchesFilters(meta, author, request)) {
                continue;
            }
            double score = 0;
            boolean all = true;
            for (int t = 0; t < terms.size() && all; t++) {
                Integer tf = postings.get(t).get(bookId);
                if (tf == null) {
                    all = false;
                } else {
                    score += bm25(idf[t], tf, meta.wordCount(), averageLength);
                }
            }
            if (all) {
                ranked.add(new Scored(bookId, score));
            }
        }
        ranked.sort(Comparator.comparingDouble(Scored::score).reversed().thenComparingInt(Scored::bookId));
        return ranked;
    }

    private static boolean matchesFilters(BookMeta meta, String author, SearchRequest request) {
        if (author != null && (meta.authorNorm() == null || !meta.authorNorm().contains(author))) {
            return false;
        }
        if (request.language() != null && !request.language().equals(meta.language())) {
            return false;
        }
        return request.year() == null || request.year().equals(meta.year());
    }

    static double bm25(double idf, int termFrequency, int bookLength, double averageLength) {
        double lengthNorm = 1 - BM25_B + BM25_B * bookLength / averageLength;
        return idf * termFrequency * (BM25_K1 + 1) / (termFrequency + BM25_K1 * lengthNorm);
    }

    private static <V extends Comparable<V>> List<Map<String, Object>> counted(List<BookMeta> books,
                                                                             Function<BookMeta, V> field,
                                                                             boolean byCount) {
        Map<V, Long> counts = new TreeMap<>();
        for (BookMeta book : books) {
            V value = field.apply(book);
            if (value != null) {
                counts.merge(value, 1L, Long::sum);
            }
        }
        List<Map.Entry<V, Long>> entries = new ArrayList<>(counts.entrySet());
        if (byCount) {
            entries.sort(Map.Entry.<V, Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()));
        }
        List<Map<String, Object>> values = new ArrayList<>();
        for (Map.Entry<V, Long> entry : entries.subList(0, Math.min(MAX_FILTER_VALUES, entries.size()))) {
            Map<String, Object> value = new LinkedHashMap<>();
            value.put("value", entry.getKey());
            value.put("books", entry.getValue());
            values.add(value);
        }
        return values;
    }
}
