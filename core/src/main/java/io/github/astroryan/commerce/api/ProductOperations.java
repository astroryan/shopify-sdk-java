package io.github.astroryan.commerce.api;

import io.github.astroryan.commerce.model.CreateProduct;
import io.github.astroryan.commerce.model.Product;
import io.github.astroryan.commerce.model.ProductQuery;
import io.github.astroryan.commerce.model.UpdateProduct;
import io.github.astroryan.commerce.paging.Page;
import io.github.astroryan.commerce.paging.Pages;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface ProductOperations {

    /** Empty when the product does not exist. */
    Mono<Product> get(String productId);

    Mono<Page<Product>> list(ProductQuery query);

    /** Every product from the query's cursor on; pages are fetched as the subscriber asks for more. */
    default Flux<Product> listAll(ProductQuery query) {
        return Pages.all(query.cursor(), cursor -> list(query.withCursor(cursor)));
    }

    /**
     * A product created without variants gets the platform's default variant or none; reading it
     * back always shows at least one variant.
     */
    Mono<Product> create(CreateProduct request);

    Mono<Product> update(String productId, UpdateProduct request);

    Mono<Void> delete(String productId);
}
