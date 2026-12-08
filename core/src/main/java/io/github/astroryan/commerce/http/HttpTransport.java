package io.github.astroryan.commerce.http;

import reactor.core.publisher.Mono;

/**
 * Sends one HTTP request and returns the response, whatever its status. It adds no credentials,
 * waits for no throttle and sends nothing twice: that is the work of {@link ApiCallExecutor}.
 */
public interface HttpTransport {

    /** Fails only when there is no response: a connection failure or a timeout. */
    Mono<HttpResult> exchange(HttpCall call);
}
