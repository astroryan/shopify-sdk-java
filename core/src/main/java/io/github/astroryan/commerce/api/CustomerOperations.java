package io.github.astroryan.commerce.api;

import io.github.astroryan.commerce.model.CreateCustomer;
import io.github.astroryan.commerce.model.Customer;
import io.github.astroryan.commerce.model.CustomerQuery;
import io.github.astroryan.commerce.model.UpdateCustomer;
import io.github.astroryan.commerce.paging.Page;
import io.github.astroryan.commerce.paging.Pages;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface CustomerOperations {

    /** Empty when the customer does not exist. */
    Mono<Customer> get(String customerId);

    Mono<Page<Customer>> list(CustomerQuery query);

    /** Every customer from the query's cursor on; pages are fetched as the subscriber asks for more. */
    default Flux<Customer> listAll(CustomerQuery query) {
        return Pages.all(query.cursor(), cursor -> list(query.withCursor(cursor)));
    }

    Mono<Customer> create(CreateCustomer request);

    Mono<Customer> update(String customerId, UpdateCustomer request);

    Mono<Void> delete(String customerId);
}
