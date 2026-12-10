package io.github.astroryan.commerce.http;

import java.util.Set;

/**
 * Which mutations of a platform's schema take an idempotency key, and in which form. A raw mutation
 * may be sent again only for a root field named here that carries its key
 * ({@link GraphQlOperationInspector}); the platform module supplies the names from its schema.
 *
 * @param directive         the name of the field directive whose argument {@code key} holds the key
 *                          ({@code idempotent} for {@code @idempotent(key: ..)}); null for none
 * @param directiveFields   the mutation fields that support the directive
 * @param keyArgument       the name of an argument of the root field that holds the key; null for none
 * @param keyArgumentFields the mutation fields that have this argument
 */
public record GraphQlIdempotency(String directive, Set<String> directiveFields,
                                 String keyArgument, Set<String> keyArgumentFields) {

    /** A platform without idempotency keys: no mutation may be sent again. */
    public static final GraphQlIdempotency NONE = new GraphQlIdempotency(null, Set.of(), null, Set.of());

    public GraphQlIdempotency {
        directiveFields = directiveFields == null ? Set.of() : Set.copyOf(directiveFields);
        keyArgumentFields = keyArgumentFields == null ? Set.of() : Set.copyOf(keyArgumentFields);
    }
}
