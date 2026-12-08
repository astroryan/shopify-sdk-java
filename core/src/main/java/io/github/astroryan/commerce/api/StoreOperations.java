package io.github.astroryan.commerce.api;

import io.github.astroryan.commerce.model.StoreInfo;
import reactor.core.publisher.Mono;

public interface StoreOperations {

    Mono<StoreInfo> get();
}
