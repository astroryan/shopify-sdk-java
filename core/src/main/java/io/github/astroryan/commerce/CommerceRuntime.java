package io.github.astroryan.commerce;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.auth.InMemoryTokenStore;
import io.github.astroryan.commerce.auth.TokenStore;
import io.github.astroryan.commerce.http.HttpTransport;
import io.github.astroryan.commerce.http.ReactorNettyHttpTransport;
import io.github.astroryan.commerce.json.CommerceJson;
import io.github.astroryan.commerce.observe.CommerceListener;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * What all platform modules of one application share: the HTTP transport with its connection
 * pool, the JSON mapper, the token store and the listeners. An application builds one and gives
 * it to every platform entry class.
 */
public final class CommerceRuntime implements AutoCloseable {

    private final TokenStore tokenStore;
    private final HttpTransport transport;
    private final boolean ownsTransport;
    private final ObjectMapper mapper;
    private final List<CommerceListener> listeners;

    private CommerceRuntime(Builder builder) {
        this.tokenStore = builder.tokenStore != null ? builder.tokenStore : new InMemoryTokenStore();
        this.ownsTransport = builder.transport == null;
        this.transport = ownsTransport ? new ReactorNettyHttpTransport() : builder.transport;
        this.mapper = CommerceJson.mapper();
        this.listeners = List.copyOf(builder.listeners);
    }

    public static Builder builder() {
        return new Builder();
    }

    public TokenStore tokenStore() {
        return tokenStore;
    }

    public HttpTransport transport() {
        return transport;
    }

    /** The SDK's own mapper. Do not change its configuration. */
    public ObjectMapper mapper() {
        return mapper;
    }

    public List<CommerceListener> listeners() {
        return listeners;
    }

    /** Closes the connection pool, unless the transport was supplied to the builder. */
    @Override
    public void close() {
        if (ownsTransport) {
            ((ReactorNettyHttpTransport) transport).close();
        }
    }

    public static final class Builder {

        private TokenStore tokenStore;
        private HttpTransport transport;
        private final List<CommerceListener> listeners = new ArrayList<>();

        private Builder() {
        }

        /**
         * Without it tokens are kept in memory, which is right for one application instance only:
         * see {@link TokenStore}.
         */
        public Builder tokenStore(TokenStore tokenStore) {
            this.tokenStore = Objects.requireNonNull(tokenStore, "tokenStore");
            return this;
        }

        /** Replaces the Reactor Netty transport, for tests. The runtime does not close it. */
        public Builder transport(HttpTransport transport) {
            this.transport = Objects.requireNonNull(transport, "transport");
            return this;
        }

        public Builder listener(CommerceListener listener) {
            this.listeners.add(Objects.requireNonNull(listener, "listener"));
            return this;
        }

        public CommerceRuntime build() {
            return new CommerceRuntime(this);
        }
    }
}
