package io.github.astroryan.commerce.http;

import reactor.core.publisher.Mono;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * A transport without a network: it answers each call with the next scripted outcome, at once,
 * and keeps the calls it was given. An outcome is an {@link HttpResult} or a {@link Throwable}.
 */
final class StubTransport implements HttpTransport {

    private final Queue<Object> outcomes = new ArrayDeque<>();
    final List<HttpCall> calls = new CopyOnWriteArrayList<>();

    StubTransport(Object... outcomes) {
        this.outcomes.addAll(List.of(outcomes));
    }

    /** The outcome repeated {@code failures} times, then a 200 response with the body "ok". */
    static StubTransport failing(int failures, Object outcome) {
        StubTransport transport = new StubTransport();
        for (int i = 0; i < failures; i++) {
            transport.outcomes.add(outcome);
        }
        transport.outcomes.add(response(200, Map.of(), "ok"));
        return transport;
    }

    static HttpResult response(int status, Map<String, String> headers, String body) {
        Map<String, List<String>> multi = new java.util.LinkedHashMap<>();
        headers.forEach((name, value) -> multi.put(name, List.of(value)));
        return new HttpResult(status, multi, body.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    static HttpResult response(int status) {
        return response(status, Map.of(), "");
    }

    @Override
    public Mono<HttpResult> exchange(HttpCall call) {
        return Mono.defer(() -> {
            calls.add(call);
            Object outcome;
            synchronized (outcomes) {
                outcome = outcomes.poll();
            }
            if (outcome == null) {
                return Mono.error(new AssertionError("No outcome is scripted for call " + calls.size()));
            }
            return outcome instanceof Throwable failure ? Mono.error(failure) : Mono.just((HttpResult) outcome);
        });
    }
}
