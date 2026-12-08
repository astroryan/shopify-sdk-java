/**
 * What a platform module implements to take part in the unified API.
 *
 * The adapter interface ({@code CommerceAdapter}) returns the unified {@code CommerceClient} and
 * is added once the unified API is in this module. The interfaces a platform implements for its
 * native calls are in {@code http} ({@code RequestAuthorizer}, {@code Throttle},
 * {@code ErrorDecoder}, {@code RetryPolicy}), {@code auth} ({@code TokenRefresher},
 * {@code OAuthFlow}) and {@code webhook} ({@code WebhookVerifier}).
 */
package io.github.astroryan.commerce.spi;
