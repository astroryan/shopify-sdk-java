package io.github.astroryan.commerce.http;

import java.util.List;
import java.util.Map;

/** Stand-in for the core type. Generated code calls {@code body()} only; the rest is for the caller. */
public record RestResponse<T>(int status, Map<String, List<String>> headers, T body) {
}
