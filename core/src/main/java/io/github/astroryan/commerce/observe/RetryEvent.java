package io.github.astroryan.commerce.observe;

import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.error.ErrorKind;

import java.time.Duration;

/**
 * A call will be sent again.
 *
 * @param retry  1 for the first resend
 * @param reason the kind of the failure that causes the resend
 * @param delay  the time waited before the resend
 */
public record RetryEvent(StoreRef store, String operation, int retry, ErrorKind reason, Duration delay) {
}
