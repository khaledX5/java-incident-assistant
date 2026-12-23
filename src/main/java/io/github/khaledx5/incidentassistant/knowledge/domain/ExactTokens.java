package io.github.khaledx5.incidentassistant.knowledge.domain;

import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Picks the parts of a text that only make sense letter by letter: error codes, setting names,
 * exception classes.
 *
 * <p>A search by words is precise for these and noisy for ordinary language, where a question shares
 * words such as "service" with many documents that do not answer it.
 */
final class ExactTokens {

    /** A digit, an underscore, a capital inside a word or two capitals in a row. */
    private static final Pattern MARK = Pattern.compile("[0-9_]|\\p{Ll}\\p{Lu}|\\p{Lu}{2}");

    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private ExactTokens() {}

    /** The exact tokens of the text separated by spaces, or an empty string when it has none. */
    static String in(String text) {
        return WHITESPACE
                .splitAsStream(text)
                .filter(word -> MARK.matcher(word).find())
                .collect(Collectors.joining(" "));
    }
}
