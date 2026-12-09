package io.github.astroryan.commerce.shoplineglobal.webhook;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.astroryan.commerce.model.WebhookTopic;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * The unified webhook topics and SHOPLINE global's names for them. Each name is the "Event
 * Identification" of the topic's reference page for {@code v20260901}.
 */
public final class ShoplineGlobalWebhookTopics {

    /**
     * One topic for installing and uninstalling an app; the body's {@code operate} is {@code INSTALL} or
     * {@code UNINSTALL}.
     */
    public static final String APP_INSTALL_STATUS = "apps/installed_uninstalled";

    private static final Map<WebhookTopic, String> NAMES = new EnumMap<>(WebhookTopic.class);

    static {
        NAMES.put(WebhookTopic.ORDER_CREATED, "orders/create");
        NAMES.put(WebhookTopic.ORDER_UPDATED, "orders/updated");
        NAMES.put(WebhookTopic.ORDER_PAID, "orders/paid");
        NAMES.put(WebhookTopic.ORDER_CANCELLED, "orders/cancelled");
        NAMES.put(WebhookTopic.ORDER_FULFILLED, "orders/fulfilled");
        NAMES.put(WebhookTopic.PRODUCT_CREATED, "products/create");
        NAMES.put(WebhookTopic.PRODUCT_UPDATED, "products/update");
        NAMES.put(WebhookTopic.PRODUCT_DELETED, "products/delete");
        NAMES.put(WebhookTopic.CUSTOMER_CREATED, "customers/create");
        NAMES.put(WebhookTopic.CUSTOMER_UPDATED, "customers/update");
        NAMES.put(WebhookTopic.CUSTOMER_DELETED, "customers/delete");
        NAMES.put(WebhookTopic.INVENTORY_UPDATED, "inventory_levels/update");
        NAMES.put(WebhookTopic.APP_UNINSTALLED, APP_INSTALL_STATUS);
    }

    private ShoplineGlobalWebhookTopics() {
    }

    /** The topic to subscribe to for a unified topic; null when SHOPLINE global has none for it. */
    public static String platformTopic(WebhookTopic topic) {
        return NAMES.get(topic);
    }

    /**
     * The unified topic of a delivery.
     *
     * @param body the parsed body; read only for {@link #APP_INSTALL_STATUS}, where an install is
     *             {@link WebhookTopic#UNKNOWN}
     */
    public static WebhookTopic unified(String platformTopic, Supplier<JsonNode> body) {
        if (APP_INSTALL_STATUS.equals(platformTopic)) {
            return "UNINSTALL".equals(body.get().path("operate").asText()) ? WebhookTopic.APP_UNINSTALLED : WebhookTopic.UNKNOWN;
        }
        // The webhook overview gives "orders/update" as its header example; the topic's own page says "orders/updated"
        if ("orders/update".equals(platformTopic)) {
            return WebhookTopic.ORDER_UPDATED;
        }
        for (Map.Entry<WebhookTopic, String> name : NAMES.entrySet()) {
            if (name.getValue().equals(platformTopic)) {
                return name.getKey();
            }
        }
        return WebhookTopic.UNKNOWN;
    }
}
