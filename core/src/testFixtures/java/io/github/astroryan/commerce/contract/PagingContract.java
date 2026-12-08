package io.github.astroryan.commerce.contract;

import io.github.astroryan.commerce.api.CommerceClient;
import io.github.astroryan.commerce.model.Product;
import io.github.astroryan.commerce.model.ProductQuery;
import io.github.astroryan.commerce.paging.Page;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Paging, shown on the product list, which every platform has. The store holds 3 to 200 products. */
public abstract class PagingContract extends AbstractContract {

    private static final int PAGE_SIZE = 2;
    private static final int MOST_PAGES = 100;

    @Test
    void pagesFollowTheCursorToTheLastPageAndListAllReturnsTheSameItems() {
        String scenario = "paging-pages-and-list-all";
        CommerceClient client = backend().client(scenario);
        ProductQuery query = ProductQuery.builder().pageSize(PAGE_SIZE).build();

        List<String> paged = new ArrayList<>();
        String cursor = null;
        int pages = 0;
        do {
            Page<Product> page = await(client.products().list(query.withCursor(cursor)));
            assertThat(page.items()).hasSizeLessThanOrEqualTo(PAGE_SIZE);
            assertThat(page.hasNext()).isEqualTo(page.nextCursor() != null);
            page.items().forEach(product -> paged.add(product.id()));
            cursor = page.nextCursor();
            pages++;
        } while (cursor != null && pages < MOST_PAGES);

        assertThat(cursor).as("the cursor of the last page").isNull();
        assertThat(pages).isGreaterThan(1);
        assertThat(paged).hasSizeGreaterThanOrEqualTo(3).doesNotHaveDuplicates();

        List<String> streamed = awaitAll(client.products().listAll(query).map(Product::id));
        assertThat(streamed).isEqualTo(paged);
        backend().verifyRecordedRequests(scenario);
    }

    @Test
    void listAllFetchesNoPageTheSubscriberDoesNotAskFor() {
        String scenario = "paging-list-all-first-item";
        CommerceClient client = backend().client(scenario);

        Product first = await(client.products().listAll(ProductQuery.builder().pageSize(PAGE_SIZE).build()).next());

        assertThat(first).isNotNull();
        // In mock mode the expected requests of this scenario hold the first page only.
        backend().verifyRecordedRequests(scenario);
    }

    @Test
    void aPageSizeAboveTheMaximumIsReducedAndNotRefused() {
        String scenario = "paging-oversized-page";
        CommerceClient client = backend().client(scenario);

        Page<Product> page = await(client.products().list(ProductQuery.builder().pageSize(Integer.MAX_VALUE).build()));

        assertThat(page.items()).isNotEmpty();
        backend().verifyRecordedRequests(scenario);
    }
}
