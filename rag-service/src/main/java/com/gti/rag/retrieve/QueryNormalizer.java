package com.gti.rag.retrieve;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.gti.rag.config.RagProperties;
import org.springframework.stereotype.Component;

/**
 * Query clean-up and acronym expansion. Every pattern is compiled once, rules run in a fixed order, only
 * simple anchored or word-bounded expressions are used (no nested quantifiers, so no catastrophic
 * backtracking), and applying the normalizer twice gives the same result.
 */
@Component
public class QueryNormalizer {

    private static final int MAX_QUERY_CHARS = 500;
    private static final Pattern POLITE_PREFIX = Pattern.compile(
            "^(?:please|kindly|can you|could you|would you|tell me|i would like to know|i want to know)\\b[\\s,:-]*",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern TRAILING_QMARK = Pattern.compile("[\\s?]+$");
    private static final Pattern SPACES = Pattern.compile("\\s+");

    private final Map<Pattern, String> acronymRules = new LinkedHashMap<>();

    public QueryNormalizer(RagProperties props) {
        Map<String, String> acronyms = props.acronyms() == null ? Map.of() : props.acronyms();
        acronyms.forEach((acronym, full) -> {
            // Exact-case match on word boundaries: "HS" expands, "this" and "hs" inside words do not.
            Pattern p = Pattern.compile("(?<![\\p{L}\\p{N}])" + Pattern.quote(acronym) + "(?![\\p{L}\\p{N}])");
            acronymRules.put(p, acronym + " (" + full + ")");
        });
    }

    /** Polite prefixes, trailing question marks, repeated spaces and over-long input. */
    public String clean(String query) {
        if (query == null) {
            return "";
        }
        String q = query.length() > MAX_QUERY_CHARS ? query.substring(0, MAX_QUERY_CHARS) : query;
        q = SPACES.matcher(q.strip()).replaceAll(" ");
        for (int i = 0; i < 3; i++) {
            Matcher m = POLITE_PREFIX.matcher(q);
            if (!m.find()) {
                break;
            }
            q = q.substring(m.end());
        }
        return TRAILING_QMARK.matcher(q).replaceAll("").strip();
    }

    /** Appends the full form after each known acronym. Zero matches returns the input unchanged. */
    public String expandAcronyms(String query) {
        String q = query;
        for (Map.Entry<Pattern, String> rule : acronymRules.entrySet()) {
            if (q.contains("(" + rule.getValue().substring(rule.getValue().indexOf('(') + 1))) {
                continue; // already expanded: keeps the operation idempotent
            }
            q = rule.getKey().matcher(q).replaceAll(Matcher.quoteReplacement(rule.getValue()));
        }
        return q;
    }

    public String normalize(String query) {
        return expandAcronyms(clean(query));
    }
}
