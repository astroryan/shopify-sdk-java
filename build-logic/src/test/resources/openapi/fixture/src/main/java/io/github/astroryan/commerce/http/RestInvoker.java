package io.github.astroryan.commerce.http;

import com.fasterxml.jackson.core.type.TypeReference;
import reactor.core.publisher.Mono;

/**
 * Stand-in for the core type that T1a writes (design section 3.3). It holds exactly what generated code
 * uses; the real type must offer the same members.
 */
public interface RestInvoker {

    <T> Mono<RestResponse<T>> invoke(RestCall call, TypeReference<T> type);
}
