package io.github.astroryan.commerce.http;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.StoreRef;
import reactor.core.publisher.Mono;

/**
 * What generated REST clients call. An invoker belongs to one API of one store: the entry class
 * of a platform module makes it for the store and gives it to the generated client, so generated
 * code never names a store.
 */
public interface RestInvoker {

    /**
     * Sends the call and reads the response into the given type. A failed response is the error
     * signal of the {@code Mono} (a {@code CommerceException}), never a {@link RestResponse}. With
     * {@code TypeReference<Void>} no body is read.
     */
    <T> Mono<RestResponse<T>> invoke(RestCall call, TypeReference<T> type);

    /**
     * The invoker that runs every call of one store through the {@link ApiCallExecutor}: JSON
     * body, percent-encoded path and query values, the response read with the same mapper.
     *
     * @param executor shared by all stores of the API; it holds the throttle of each store
     * @param baseUrl  the URL every path of this store is appended to, without a trailing slash.
     *                 Where the paths of the specification start after the host it is the host,
     *                 for example {@code https://acme.myshopline.com}; where they start after a
     *                 prefix all operations share, it includes that prefix
     */
    static RestInvoker create(ApiCallExecutor executor, ObjectMapper mapper, StoreRef store, String baseUrl) {
        return new PipelineRestInvoker(executor, mapper, store, baseUrl);
    }
}
