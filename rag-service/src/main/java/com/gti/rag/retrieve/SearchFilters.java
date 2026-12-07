package com.gti.rag.retrieve;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;

/**
 * Validated filter object. Only these four whitelisted fields exist, so raw strings coming from the client
 * never reach the vector database as filter syntax: the expression is built from typed values.
 */
public record SearchFilters(String commodity, String category, String country, Integer yearFrom) {

    public static final List<String> ALLOWED_FIELDS = List.of("commodity", "category", "country", "yearFrom");
    private static final Pattern SAFE = Pattern.compile("[\\p{L}\\p{N} .,&()'\\-_/]{1,120}");

    public static SearchFilters none() {
        return new SearchFilters(null, null, null, null);
    }

    public SearchFilters {
        commodity = clean("commodity", commodity);
        category = clean("category", category);
        country = clean("country", country);
        if (yearFrom != null && (yearFrom < 1900 || yearFrom > 2100)) {
            throw new IllegalArgumentException("Invalid filter 'yearFrom': must be between 1900 and 2100. "
                    + "Valid fields: " + ALLOWED_FIELDS);
        }
    }

    private static String clean(String field, String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        if (!SAFE.matcher(value).matches()) {
            throw new IllegalArgumentException("Invalid filter value for '" + field
                    + "': letters, digits and basic punctuation only. Valid fields: " + ALLOWED_FIELDS);
        }
        return value.strip().toLowerCase(Locale.ROOT);
    }

    /** Null when no filter is set, so the standard unfiltered flow applies. */
    public Filter.Expression toExpression() {
        FilterExpressionBuilder b = new FilterExpressionBuilder();
        List<FilterExpressionBuilder.Op> ops = new ArrayList<>();
        if (commodity != null) {
            ops.add(b.eq("commodity", commodity));
        }
        if (category != null) {
            ops.add(b.eq("category", category));
        }
        if (country != null) {
            ops.add(b.eq("country", country));
        }
        if (yearFrom != null) {
            ops.add(b.gte("publication_year", yearFrom));
        }
        if (ops.isEmpty()) {
            return null;
        }
        FilterExpressionBuilder.Op combined = ops.get(0);
        for (int i = 1; i < ops.size(); i++) {
            combined = b.and(combined, ops.get(i));
        }
        return combined.build();
    }
}
