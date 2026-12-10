package io.github.astroryan.commerce.model;

import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The text form of a record of the unified model for a log line: what a record prints by default,
 * with every address in it cut down to what identifies it. A signed file address carries its
 * credential in the query ({@code ?X-Amz-Signature=..}, {@code ?token=..}), a webhook address can
 * carry a key there, and an address can carry a user and a password before its host; none of that
 * belongs in a log.
 *
 * Every record of this package prints itself with {@link #of} (a test walks the package and fails
 * for one that does not), and a platform's extension record that holds an address does the same.
 */
public final class DiagnosticText {

    /** Stands where the query or the fragment of an address was. */
    public static final String REMOVED = "?***";

    // "scheme://" and, before the first slash, question mark or hash, anything that ends with "@"
    private static final Pattern USER_INFO = Pattern.compile("([A-Za-z][A-Za-z0-9+.\\-]*://)[^/?#\\s\"'<>]*@");
    // An address up to its query or fragment, then the rest of it. An address has no white space, so it
    // ends there, at a quote or an angle bracket, or at the end of the text; punctuation right before
    // that end (", " between two members, "]" after the last) is not part of it
    private static final Pattern QUERY = Pattern.compile(
        "([A-Za-z][A-Za-z0-9+.\\-]*://[^\\s?#\"'<>]*)[?#][^\\s\"'<>]*?(?=[,;\\]})]*(?:[\\s\"'<>]|$))");

    private DiagnosticText() {
    }

    /**
     * The record as {@code Name[component=value, ..]}, like the text a record has by default, with
     * {@link #withoutUrlSecrets} applied to every value. For the {@code toString} of a record.
     */
    public static String of(Record record) {
        StringBuilder text = new StringBuilder(record.getClass().getSimpleName()).append('[');
        RecordComponent[] components = record.getClass().getRecordComponents();
        for (int i = 0; i < components.length; i++) {
            Object value;
            try {
                Method accessor = components[i].getAccessor();
                // A record that is not public can print itself too
                accessor.trySetAccessible();
                value = accessor.invoke(record);
            } catch (ReflectiveOperationException | RuntimeException e) {
                // No value rather than a failure in a log statement
                value = "?";
            }
            text.append(i == 0 ? "" : ", ").append(components[i].getName()).append('=')
                .append(withoutUrlSecrets(String.valueOf(value)));
        }
        return text.append(']').toString();
    }

    /**
     * The text with every address in it ({@code scheme://..}) reduced to scheme, host, port and path:
     * the user information is removed, and the query and the fragment are replaced by
     * {@value #REMOVED}. Text without an address is returned as it is.
     */
    public static String withoutUrlSecrets(String text) {
        if (text == null || !text.contains("://")) {
            return text;
        }
        String withoutUser = USER_INFO.matcher(text).replaceAll("$1");
        return QUERY.matcher(withoutUser).replaceAll("$1" + Matcher.quoteReplacement(REMOVED));
    }
}
