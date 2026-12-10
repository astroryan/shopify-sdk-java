/**
 * What a platform module implements to take part in the unified API.
 *
 * {@link io.github.astroryan.commerce.spi.CommerceAdapter} returns the unified
 * {@code CommerceClient} of a store. The interfaces a platform implements for its
 * native calls are in {@code http} ({@code RequestAuthorizer}, {@code Throttle},
 * {@code ErrorDecoder}, {@code RetryPolicy}), {@code auth} ({@code TokenRefresher},
 * {@code OAuthFlow}) and {@code webhook} ({@code WebhookVerifier}).
 */
package io.github.astroryan.commerce.spi;
