package io.github.astroryan.commerce.error;

/**
 * The store's grant no longer works and cannot be renewed by the SDK: there is no token, the
 * refresh token expired or was rejected, or the app was uninstalled. The merchant must authorize
 * the app again.
 */
public class ReauthorizationRequiredException extends CommerceException {

    protected ReauthorizationRequiredException(Builder builder) {
        super(builder);
    }
}
