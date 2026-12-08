package io.github.astroryan.commerce.error;

import io.github.astroryan.commerce.Platform;

/**
 * A webhook delivery could not be verified: the signature or key is missing or wrong, or the
 * delivery does not say which store it belongs to. Nothing of the body may be trusted.
 */
public class WebhookVerificationException extends CommerceException {

    public WebhookVerificationException(Platform platform, String message) {
        super(CommerceException.builder(ErrorKind.AUTHENTICATION, message).platform(platform));
    }
}
