package io.github.astroryan.commerce.observe;

import io.github.astroryan.commerce.Platform;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * The SDK's one hook for metrics, tracing and audit logs. Every method has an empty default, so
 * a listener overrides only what it needs. A listener is called on the thread that does the work
 * and must not block; what it throws is logged and otherwise ignored.
 */
public interface CommerceListener {

    /** One HTTP exchange has ended, with a response or without one. */
    default void onCall(CallEvent event) {
    }

    /** A call is about to be sent again. */
    default void onRetry(RetryEvent event) {
    }

    /** A token was refreshed, or the store has to be authorized again. */
    default void onTokenRefresh(TokenEvent event) {
    }

    /** An adapter ignored a request extension that belongs to another platform. */
    default void onExtensionIgnored(Platform target, Class<?> extensionType) {
    }

    /**
     * What an adapter passes to {@code Extensions.select} and {@code Extensions.reportIgnored}: it
     * tells every listener of the runtime about an ignored extension.
     */
    static BiConsumer<Platform, Class<?>> extensionIgnored(List<CommerceListener> listeners) {
        return (target, extensionType) -> each(listeners, listener -> listener.onExtensionIgnored(target, extensionType));
    }

    /** Calls every listener; a listener that throws does not stop the others or the caller. */
    static void each(List<CommerceListener> listeners, Consumer<CommerceListener> action) {
        for (CommerceListener listener : listeners) {
            try {
                action.accept(listener);
            } catch (RuntimeException e) {
                Logger log = LoggerFactory.getLogger(CommerceListener.class);
                log.warn("Listener {} failed", listener.getClass().getName(), e);
            }
        }
    }
}
