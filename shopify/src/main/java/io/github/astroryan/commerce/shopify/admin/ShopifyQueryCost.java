package io.github.astroryan.commerce.shopify.admin;

import io.github.astroryan.commerce.shopify.graphql.Operation;
import io.github.astroryan.commerce.shopify.graphql.Selection;

import java.util.List;

/**
 * Estimates the requested cost of an Admin GraphQL operation by the rules Shopify publishes
 * (https://shopify.dev/docs/apps/build/apis/graphql-admin/rate-limits): a scalar or enum 0, an
 * object 1, an interface or union the largest of its fragments, a connection sized by
 * {@code first} or {@code last}, a mutation 10. A single query may not cost more than
 * {@link #LIMIT}.
 *
 * It is an estimate: Shopify sets some field costs by hand and publishes no formula for a
 * connection. The constants below are the only place to correct once real costs are known.
 */
public final class ShopifyQueryCost {

    /** The highest requested cost of one query, on every plan. */
    public static final int LIMIT = 1000;

    static final int OBJECT = 1;
    static final int MUTATION = 10;
    /** What a connection costs besides its nodes. */
    static final int CONNECTION = 2;

    private ShopifyQueryCost() {
    }

    /**
     * @param pageSize the page size the request is sent with when it is not an argument of the operation; may be null
     * @throws IllegalArgumentException when a connection is asked for without a page size
     */
    public static int estimate(Operation<?> operation, Integer pageSize) {
        int cost = operation.mutation() ? MUTATION : 0;
        Selection<?> selection = operation.selection();
        if (selection == null) {
            return cost;
        }
        Integer size = pageSize != null ? pageSize : size(operation.arguments());
        if (size == null && operation.pageable()) {
            throw new IllegalArgumentException(operation.operationName() + " is a connection: set first(..), or use paginate");
        }
        return cost + field(size, selection) + operation.userErrorFields().size() * OBJECT;
    }

    private static int selection(Selection<?> selection) {
        int fields = 0;
        int largestFragment = 0;
        for (Selection.Field field : selection.selectedFields()) {
            if (field.onType() != null) {
                largestFragment = Math.max(largestFragment, selection(field.selection()));
            } else if (field.selection() != null) {
                fields += field(size(field.arguments()), field.selection());
            }
        }
        return fields + largestFragment;
    }

    // A field that returns objects: one object, or a page of them
    private static int field(Integer size, Selection<?> selection) {
        int each = OBJECT + selection(selection);
        return size == null ? each : CONNECTION + size * each;
    }

    private static Integer size(List<Selection.Argument> arguments) {
        for (Selection.Argument argument : arguments) {
            if ((argument.name().equals("first") || argument.name().equals("last")) && argument.value() instanceof Integer size) {
                return size;
            }
        }
        return null;
    }
}
