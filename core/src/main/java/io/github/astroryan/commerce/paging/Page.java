package io.github.astroryan.commerce.paging;

import java.util.List;

/**
 * One page of a list.
 *
 * @param nextCursor the cursor of the next page, or null on the last page. It is an opaque string
 *                   made by the adapter and is valid only for the same store and the same query.
 */
public record Page<T>(List<T> items, String nextCursor) {

    public Page {
        items = List.copyOf(items);
    }

    public boolean hasNext() {
        return nextCursor != null;
    }
}
