package io.github.astroryan.commerce.shopify.storefront;

import io.github.astroryan.commerce.http.HttpCall;

import java.util.Objects;

/**
 * How a store's Storefront API is called. Storefront tokens belong to one store (they are created
 * per store, for example with the Admin mutation {@code storefrontAccessTokenCreate}), so the
 * caller supplies the token of the store it asks a client for.
 */
public final class ShopifyStorefrontAccess {

    static final String PUBLIC_TOKEN = "X-Shopify-Storefront-Access-Token";
    static final String PRIVATE_TOKEN = "Shopify-Storefront-Private-Token";
    static final String BUYER_IP = "Shopify-Storefront-Buyer-IP";

    private final String header;
    private final String token;

    private ShopifyStorefrontAccess(String header, String token) {
        this.header = header;
        this.token = token;
    }

    /** A public token, for code that runs in a browser or an app. */
    public static ShopifyStorefrontAccess publicToken(String token) {
        return new ShopifyStorefrontAccess(PUBLIC_TOKEN, Objects.requireNonNull(token, "token"));
    }

    /**
     * A private token, for a server. A request made for a buyer must also name the buyer's IP
     * address: see {@link ShopifyStorefrontClient#withBuyerIp}.
     */
    public static ShopifyStorefrontAccess privateToken(String token) {
        return new ShopifyStorefrontAccess(PRIVATE_TOKEN, Objects.requireNonNull(token, "token"));
    }

    /** No token: Shopify then limits a query to a complexity of 1,000. */
    public static ShopifyStorefrontAccess tokenless() {
        return new ShopifyStorefrontAccess(null, null);
    }

    /** Adds the token header, and the buyer's IP address when one is given. */
    public HttpCall authorize(HttpCall call, String buyerIp) {
        HttpCall authorized = header == null ? call : call.withHeader(header, token);
        return buyerIp == null ? authorized : authorized.withHeader(BUYER_IP, buyerIp);
    }

    /** Never prints the token. */
    @Override
    public String toString() {
        return "ShopifyStorefrontAccess[" + (header == null ? "tokenless" : header) + "]";
    }
}
