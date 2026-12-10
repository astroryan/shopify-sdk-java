package io.github.astroryan.commerce.starter.shoplineglobal;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/**
 * The credentials of the application's SHOPLINE global app, from the Partner Portal (Apps, the app, "App
 * credentials"):
 *
 * <pre>
 * commerce.shopline-global.app-key=…
 * commerce.shopline-global.app-secret=…
 * commerce.shopline-global.scopes=read_products,write_products,read_orders
 * commerce.shopline-global.redirect-uri=https://app.example/shopline/callback
 * </pre>
 */
@ConfigurationProperties(prefix = ShoplineGlobalProperties.PREFIX)
public class ShoplineGlobalProperties {

    static final String PREFIX = "commerce.shopline-global";

    /**
     * Switches the SHOPLINE global beans on or off. Not set: they are registered when the app key or
     * the app secret has a value.
     */
    private Boolean enabled;

    /** The app key. */
    private String appKey;

    /** The app secret: it signs the token calls and verifies install requests, callbacks and webhooks. */
    private String appSecret;

    /** The access scopes the app asks for, in the order of the authorization URL. */
    private List<String> scopes = new ArrayList<>();

    /** One of the app's callback URLs; needed only by an application that starts authorizations. */
    private String redirectUri;

    public Boolean getEnabled() {
        return enabled;
    }

    public void setEnabled(Boolean enabled) {
        this.enabled = enabled;
    }

    public String getAppKey() {
        return appKey;
    }

    public void setAppKey(String appKey) {
        this.appKey = appKey;
    }

    public String getAppSecret() {
        return appSecret;
    }

    public void setAppSecret(String appSecret) {
        this.appSecret = appSecret;
    }

    public List<String> getScopes() {
        return scopes;
    }

    public void setScopes(List<String> scopes) {
        this.scopes = scopes;
    }

    public String getRedirectUri() {
        return redirectUri;
    }

    public void setRedirectUri(String redirectUri) {
        this.redirectUri = redirectUri;
    }
}
