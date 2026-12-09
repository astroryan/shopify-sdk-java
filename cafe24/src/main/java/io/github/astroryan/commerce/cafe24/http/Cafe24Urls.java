package io.github.astroryan.commerce.cafe24.http;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;

import java.util.regex.Pattern;

/**
 * Where the APIs of a mall are. Cafe24 has no shared host: every request, authorization included,
 * goes to the mall's own host, so the mall ID must be known before anything is called.
 */
public final class Cafe24Urls {

    // Letters, digits and hyphens only: the mall ID becomes a part of the host name
    private static final Pattern MALL_ID = Pattern.compile("[A-Za-z0-9][A-Za-z0-9-]*");

    private final String baseUrl;

    /**
     * @param baseUrl replaces {@code https://{mall_id}.cafe24api.com} for every mall, for a mock
     *                server; null for the real hosts
     */
    public Cafe24Urls(String baseUrl) {
        this.baseUrl = baseUrl == null ? null : baseUrl.replaceFirst("/+$", "");
    }

    /** The mall's host, without a path. */
    public String root(StoreRef store) {
        if (store.platform() != Platform.CAFE24 || !MALL_ID.matcher(store.storeId()).matches()) {
            throw new IllegalArgumentException("Not a Cafe24 mall ID: " + store);
        }
        return baseUrl != null ? baseUrl : "https://" + store.storeId() + ".cafe24api.com";
    }

    /** The base of the Admin API. */
    public String admin(StoreRef store) {
        return root(store) + "/api/v2/admin";
    }

    /** The base of the Front API and of the Customer API, whose paths start with {@code /customers}. */
    public String front(StoreRef store) {
        return root(store) + "/api/v2";
    }

    /** An endpoint of the mall's authorization server: {@code authorize}, {@code token}. */
    public String oauth(StoreRef store, String endpoint) {
        return root(store) + "/api/v2/oauth/" + endpoint;
    }
}
