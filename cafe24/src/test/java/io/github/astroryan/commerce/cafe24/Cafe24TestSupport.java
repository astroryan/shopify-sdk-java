package io.github.astroryan.commerce.cafe24;

import io.github.astroryan.commerce.CommerceRuntime;

import java.time.Clock;

/** For tests in other packages: Cafe24 on a mock server with a fixed "now". */
public final class Cafe24TestSupport {

    private Cafe24TestSupport() {
    }

    public static Cafe24 create(Cafe24App app, CommerceRuntime runtime, String baseUrl, Clock clock) {
        return Cafe24.create(app, runtime, baseUrl, clock);
    }
}
