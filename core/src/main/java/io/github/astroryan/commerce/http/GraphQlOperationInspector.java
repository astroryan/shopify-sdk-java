package io.github.astroryan.commerce.http;

import java.util.Map;

/**
 * Reads from a raw GraphQL document whether the request may be sent a second time when it is
 * unknown whether the platform processed the first one (an HTTP 5xx, for example).
 *
 * A request is replay-safe when its document contains no mutation, or when the mutation carries
 * an idempotency key: the {@code @idempotent(key:)} directive or an {@code idempotencyKey:}
 * argument, with a value. Both are Shopify's; a platform without idempotency keys decides with
 * {@link #isMutation} alone. A document that cannot be read counts as not safe.
 */
public final class GraphQlOperationInspector {

    private static final String IDEMPOTENCY_KEY = "idempotencyKey";

    private GraphQlOperationInspector() {
    }

    public static ReplaySafety replaySafety(String document, Map<String, Object> variables) {
        if (document == null || document.isBlank()) {
            return ReplaySafety.UNSAFE;
        }
        Scan scan = scan(document);
        if (!scan.mutation) {
            return ReplaySafety.SAFE;
        }
        return scan.idempotencyKey && hasKeyValue(scan, variables) ? ReplaySafety.SAFE : ReplaySafety.UNSAFE;
    }

    /** Whether the document defines a mutation, decided from its operation definitions. */
    public static boolean isMutation(String document) {
        return document != null && scan(document).mutation;
    }

    // A key given as a variable must have a value; a literal key in the document always has one
    private static boolean hasKeyValue(Scan scan, Map<String, Object> variables) {
        if (scan.keyVariable == null) {
            return true;
        }
        Object key = variables != null ? variables.get(scan.keyVariable) : null;
        return key != null && !key.toString().isBlank();
    }

    private static final class Scan {
        boolean mutation;
        boolean idempotencyKey;
        // The name of the variable that holds the key, or null when the key is a literal
        String keyVariable;
    }

    // A scan of the document that skips strings and comments. Operation keywords count at brace depth 0 only,
    // so a field or argument named "mutation" inside a selection is not taken for an operation.
    private static Scan scan(String document) {
        Scan scan = new Scan();
        int depth = 0;
        int length = document.length();
        int i = 0;
        while (i < length) {
            char c = document.charAt(i);
            if (c == '#') {
                while (i < length && document.charAt(i) != '\n') {
                    i++;
                }
            } else if (c == '"') {
                i = skipString(document, i);
            } else if (c == '{') {
                depth++;
                i++;
            } else if (c == '}') {
                depth--;
                i++;
            } else if (c == '@') {
                int end = wordEnd(document, i + 1);
                if (document.regionMatches(i + 1, "idempotent", 0, end - i - 1) && end - i - 1 == "idempotent".length()) {
                    scan.idempotencyKey = true;
                    // @idempotent(key: $idempotencyKey)
                    int open = nextNonSpace(document, end) == '(' ? document.indexOf('(', end) : -1;
                    int colon = open < 0 ? -1 : document.indexOf(':', open);
                    scan.keyVariable = colon < 0 ? null : variableAt(document, colon + 1);
                }
                i = end;
            } else if (Character.isLetter(c) || c == '_') {
                int end = wordEnd(document, i);
                String word = document.substring(i, end);
                boolean variableDefinition = i > 0 && document.charAt(i - 1) == '$';
                if (depth == 0 && !variableDefinition && word.equals("mutation")) {
                    scan.mutation = true;
                } else if (depth > 0 && !variableDefinition && word.equals(IDEMPOTENCY_KEY) && nextNonSpace(document, end) == ':') {
                    // An argument of a field, as in appUsageRecordCreate(idempotencyKey: $idempotencyKey)
                    scan.idempotencyKey = true;
                    scan.keyVariable = variableAt(document, document.indexOf(':', end) + 1);
                }
                i = end;
            } else {
                i++;
            }
        }
        return scan;
    }

    // The name of the variable whose reference ($name) starts at the next non-space character, or null for a literal
    private static String variableAt(String document, int from) {
        int i = from;
        while (i < document.length() && Character.isWhitespace(document.charAt(i))) {
            i++;
        }
        if (i >= document.length() || document.charAt(i) != '$') {
            return null;
        }
        return document.substring(i + 1, wordEnd(document, i + 1));
    }

    private static int wordEnd(String document, int from) {
        int i = from;
        while (i < document.length() && (Character.isLetterOrDigit(document.charAt(i)) || document.charAt(i) == '_')) {
            i++;
        }
        return i;
    }

    private static char nextNonSpace(String document, int from) {
        int i = from;
        while (i < document.length() && Character.isWhitespace(document.charAt(i))) {
            i++;
        }
        return i < document.length() ? document.charAt(i) : '\0';
    }

    // Returns the index after a string ("..." or block string """...""") that starts at the given quote
    private static int skipString(String document, int start) {
        int length = document.length();
        if (document.startsWith("\"\"\"", start)) {
            int end = document.indexOf("\"\"\"", start + 3);
            while (end > 0 && document.charAt(end - 1) == '\\') {
                end = document.indexOf("\"\"\"", end + 3);
            }
            return end < 0 ? length : end + 3;
        }
        int i = start + 1;
        while (i < length && document.charAt(i) != '"' && document.charAt(i) != '\n') {
            i += document.charAt(i) == '\\' ? 2 : 1;
        }
        return Math.min(i + 1, length);
    }
}
