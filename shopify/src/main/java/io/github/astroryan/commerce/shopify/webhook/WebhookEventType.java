package io.github.astroryan.commerce.shopify.webhook;

/**
 * Enumeration of Shopify webhook event types.
 */
public enum WebhookEventType {
    
    // Order events
    ORDERS_CREATE("orders/create"),
    ORDERS_DELETE("orders/delete"),
    ORDERS_UPDATED("orders/updated"),
    ORDERS_PAID("orders/paid"),
    ORDERS_CANCELLED("orders/cancelled"),
    ORDERS_FULFILLED("orders/fulfilled"),
    ORDERS_PARTIALLY_FULFILLED("orders/partially_fulfilled"),
    
    // Product events
    PRODUCTS_CREATE("products/create"),
    PRODUCTS_UPDATE("products/update"),
    PRODUCTS_DELETE("products/delete"),
    
    // Customer events
    CUSTOMERS_CREATE("customers/create"),
    CUSTOMERS_DELETE("customers/delete"),
    CUSTOMERS_UPDATE("customers/update"),
    CUSTOMERS_ENABLE("customers/enable"),
    CUSTOMERS_DISABLE("customers/disable"),
    
    // Collection events
    COLLECTIONS_CREATE("collections/create"),
    COLLECTIONS_UPDATE("collections/update"),
    COLLECTIONS_DELETE("collections/delete"),
    
    // Cart events
    CARTS_CREATE("carts/create"),
    CARTS_UPDATE("carts/update"),
    
    // Checkout events
    CHECKOUTS_CREATE("checkouts/create"),
    CHECKOUTS_DELETE("checkouts/delete"),
    CHECKOUTS_UPDATE("checkouts/update"),
    
    // Refund events
    REFUNDS_CREATE("refunds/create"),
    
    // App events
    APP_UNINSTALLED("app/uninstalled"),
    APP_SUBSCRIPTIONS_UPDATE("app_subscriptions/update"),
    APP_SUBSCRIPTIONS_APPROACHING_CAPPED_AMOUNT("app_subscriptions/approaching_capped_amount"),
    
    // Shop events
    SHOP_UPDATE("shop/update"),
    
    // Inventory events
    INVENTORY_ITEMS_CREATE("inventory_items/create"),
    INVENTORY_ITEMS_UPDATE("inventory_items/update"),
    INVENTORY_ITEMS_DELETE("inventory_items/delete"),
    INVENTORY_LEVELS_CONNECT("inventory_levels/connect"),
    INVENTORY_LEVELS_UPDATE("inventory_levels/update"),
    INVENTORY_LEVELS_DISCONNECT("inventory_levels/disconnect"),
    
    // Location events
    LOCATIONS_CREATE("locations/create"),
    LOCATIONS_UPDATE("locations/update"),
    LOCATIONS_DELETE("locations/delete"),
    
    // Fulfillment events
    FULFILLMENTS_CREATE("fulfillments/create"),
    FULFILLMENTS_UPDATE("fulfillments/update"),
    
    // Theme events
    THEMES_CREATE("themes/create"),
    THEMES_PUBLISH("themes/publish"),
    THEMES_UPDATE("themes/update"),
    THEMES_DELETE("themes/delete"),
    
    // Draft order events
    DRAFT_ORDERS_CREATE("draft_orders/create"),
    DRAFT_ORDERS_DELETE("draft_orders/delete"),
    DRAFT_ORDERS_UPDATE("draft_orders/update"),
    
    // Fulfillment service events
    @Deprecated // Not a value of WebhookSubscriptionTopic in the Admin GraphQL API 2026-10.
    FULFILLMENT_SERVICES_CREATE("fulfillment_services/create"),
    @Deprecated // Not a value of WebhookSubscriptionTopic in the Admin GraphQL API 2026-10.
    FULFILLMENT_SERVICES_UPDATE("fulfillment_services/update"),
    @Deprecated // Not a value of WebhookSubscriptionTopic in the Admin GraphQL API 2026-10.
    FULFILLMENT_SERVICES_DELETE("fulfillment_services/delete"),
    
    // Tender transaction events
    TENDER_TRANSACTIONS_CREATE("tender_transactions/create"),
    
    // Domain events
    DOMAINS_CREATE("domains/create"),
    DOMAINS_UPDATE("domains/update"),
    @Deprecated // Not a value of WebhookSubscriptionTopic in the Admin GraphQL API 2026-10. Use DOMAINS_DESTROY.
    DOMAINS_DELETE("domains/delete"),
    
    // Dispute events
    DISPUTES_CREATE("disputes/create"),
    DISPUTES_UPDATE("disputes/update"),
    
    // Subscription billing attempt events
    SUBSCRIPTION_BILLING_ATTEMPTS_SUCCESS("subscription_billing_attempts/success"),
    SUBSCRIPTION_BILLING_ATTEMPTS_FAILURE("subscription_billing_attempts/failure"),
    SUBSCRIPTION_BILLING_ATTEMPTS_CHALLENGED("subscription_billing_attempts/challenged"),
    
    // Locales events
    LOCALES_CREATE("locales/create"),
    LOCALES_UPDATE("locales/update"),
    
    // Markets events
    MARKETS_CREATE("markets/create"),
    MARKETS_DELETE("markets/delete"),
    MARKETS_UPDATE("markets/update"),
    
    // Company events
    COMPANIES_CREATE("companies/create"),
    COMPANIES_DELETE("companies/delete"),
    COMPANIES_UPDATE("companies/update"),
    
    // Company contact events
    COMPANY_CONTACTS_CREATE("company_contacts/create"),
    COMPANY_CONTACTS_DELETE("company_contacts/delete"),
    COMPANY_CONTACTS_UPDATE("company_contacts/update"),
    
    // Company location events
    COMPANY_LOCATIONS_CREATE("company_locations/create"),
    COMPANY_LOCATIONS_DELETE("company_locations/delete"),
    COMPANY_LOCATIONS_UPDATE("company_locations/update"),
    
    // Selling plan group events
    SELLING_PLAN_GROUPS_CREATE("selling_plan_groups/create"),
    SELLING_PLAN_GROUPS_DELETE("selling_plan_groups/delete"),
    SELLING_PLAN_GROUPS_UPDATE("selling_plan_groups/update"),

    // The other topics of WebhookSubscriptionTopic in API version 2026-10
    APP_PURCHASES_ONE_TIME_UPDATE("app_purchases_one_time/update"),
    APP_SCOPES_UPDATE("app/scopes_update"),
    AUDIT_EVENTS_ADMIN_API_ACTIVITY("audit_events/admin_api_activity"),
    BULK_OPERATIONS_FINISH("bulk_operations/finish"),
    CHANNELS_DELETE("channels/delete"),
    COLLECTION_LISTINGS_ADD("collection_listings/add"),
    COLLECTION_LISTINGS_REMOVE("collection_listings/remove"),
    COLLECTION_LISTINGS_UPDATE("collection_listings/update"),
    COLLECTION_PUBLICATIONS_CREATE("collection_publications/create"),
    COLLECTION_PUBLICATIONS_DELETE("collection_publications/delete"),
    COLLECTION_PUBLICATIONS_UPDATE("collection_publications/update"),
    COMPANY_CONTACT_ROLES_ASSIGN("company_contact_roles/assign"),
    COMPANY_CONTACT_ROLES_REVOKE("company_contact_roles/revoke"),
    CUSTOMERS_EMAIL_MARKETING_CONSENT_UPDATE("customers_email_marketing_consent/update"),
    CUSTOMERS_MARKETING_CONSENT_UPDATE("customers_marketing_consent/update"),
    CUSTOMERS_MERGE("customers/merge"),
    CUSTOMERS_PURCHASING_SUMMARY("customers/purchasing_summary"),
    CUSTOMERS_WHATS_APP_MARKETING_CONSENT_UPDATE("customers_whats_app_marketing_consent/update"),
    CUSTOMER_ACCOUNT_SETTINGS_UPDATE("customer_account_settings/update"),
    CUSTOMER_GROUPS_CREATE("customer_groups/create"),
    CUSTOMER_GROUPS_DELETE("customer_groups/delete"),
    CUSTOMER_GROUPS_UPDATE("customer_groups/update"),
    CUSTOMER_JOINED_SEGMENT("customer.joined_segment"),
    CUSTOMER_LEFT_SEGMENT("customer.left_segment"),
    CUSTOMER_PAYMENT_METHODS_CREATE("customer_payment_methods/create"),
    CUSTOMER_PAYMENT_METHODS_REVOKE("customer_payment_methods/revoke"),
    CUSTOMER_PAYMENT_METHODS_UPDATE("customer_payment_methods/update"),
    CUSTOMER_TAGS_ADDED("customer.tags_added"),
    CUSTOMER_TAGS_REMOVED("customer.tags_removed"),
    DELIVERY_PROMISE_SETTINGS_UPDATE("delivery_promise_settings/update"),
    DISCOUNTS_CREATE("discounts/create"),
    DISCOUNTS_DELETE("discounts/delete"),
    DISCOUNTS_REDEEMCODE_ADDED("discounts/redeemcode_added"),
    DISCOUNTS_REDEEMCODE_REMOVED("discounts/redeemcode_removed"),
    DISCOUNTS_UPDATE("discounts/update"),
    DOMAINS_DESTROY("domains/destroy"),
    FINANCE_APP_STAFF_MEMBER_DELETE("finance_app_staff_member/delete"),
    FINANCE_APP_STAFF_MEMBER_GRANT("finance_app_staff_member/grant"),
    FINANCE_APP_STAFF_MEMBER_REVOKE("finance_app_staff_member/revoke"),
    FINANCE_APP_STAFF_MEMBER_UPDATE("finance_app_staff_member/update"),
    FINANCE_KYC_INFORMATION_UPDATE("finance_kyc_information/update"),
    FULFILLMENT_EVENTS_CREATE("fulfillment_events/create"),
    FULFILLMENT_EVENTS_DELETE("fulfillment_events/delete"),
    FULFILLMENT_HOLDS_ADDED("fulfillment_holds/added"),
    FULFILLMENT_HOLDS_RELEASED("fulfillment_holds/released"),
    FULFILLMENT_ORDERS_CANCELLATION_REQUEST_ACCEPTED("fulfillment_orders/cancellation_request_accepted"),
    FULFILLMENT_ORDERS_CANCELLATION_REQUEST_REJECTED("fulfillment_orders/cancellation_request_rejected"),
    FULFILLMENT_ORDERS_CANCELLATION_REQUEST_SUBMITTED("fulfillment_orders/cancellation_request_submitted"),
    FULFILLMENT_ORDERS_CANCELLED("fulfillment_orders/cancelled"),
    FULFILLMENT_ORDERS_FULFILLMENT_REQUEST_ACCEPTED("fulfillment_orders/fulfillment_request_accepted"),
    FULFILLMENT_ORDERS_FULFILLMENT_REQUEST_REJECTED("fulfillment_orders/fulfillment_request_rejected"),
    FULFILLMENT_ORDERS_FULFILLMENT_REQUEST_SUBMITTED("fulfillment_orders/fulfillment_request_submitted"),
    FULFILLMENT_ORDERS_FULFILLMENT_SERVICE_FAILED_TO_COMPLETE("fulfillment_orders/fulfillment_service_failed_to_complete"),
    FULFILLMENT_ORDERS_HOLD_RELEASED("fulfillment_orders/hold_released"),
    FULFILLMENT_ORDERS_LINE_ITEMS_PREPARED_FOR_LOCAL_DELIVERY("fulfillment_orders/line_items_prepared_for_local_delivery"),
    FULFILLMENT_ORDERS_LINE_ITEMS_PREPARED_FOR_PICKUP("fulfillment_orders/line_items_prepared_for_pickup"),
    FULFILLMENT_ORDERS_MANUALLY_REPORTED_PROGRESS_STOPPED("fulfillment_orders/manually_reported_progress_stopped"),
    FULFILLMENT_ORDERS_MERGED("fulfillment_orders/merged"),
    FULFILLMENT_ORDERS_MOVED("fulfillment_orders/moved"),
    FULFILLMENT_ORDERS_ORDER_ROUTING_COMPLETE("fulfillment_orders/order_routing_complete"),
    FULFILLMENT_ORDERS_PLACED_ON_HOLD("fulfillment_orders/placed_on_hold"),
    FULFILLMENT_ORDERS_PROGRESS_REPORTED("fulfillment_orders/progress_reported"),
    FULFILLMENT_ORDERS_RESCHEDULED("fulfillment_orders/rescheduled"),
    FULFILLMENT_ORDERS_SCHEDULED_FULFILLMENT_ORDER_READY("fulfillment_orders/scheduled_fulfillment_order_ready"),
    FULFILLMENT_ORDERS_SPLIT("fulfillment_orders/split"),
    INVENTORY_SHIPMENTS_ADD_ITEMS("inventory_shipments/add_items"),
    INVENTORY_SHIPMENTS_CREATE("inventory_shipments/create"),
    INVENTORY_SHIPMENTS_DELETE("inventory_shipments/delete"),
    INVENTORY_SHIPMENTS_MARK_IN_TRANSIT("inventory_shipments/mark_in_transit"),
    INVENTORY_SHIPMENTS_RECEIVE_ITEMS("inventory_shipments/receive_items"),
    INVENTORY_SHIPMENTS_REMOVE_ITEMS("inventory_shipments/remove_items"),
    INVENTORY_SHIPMENTS_UPDATE_ITEM_QUANTITIES("inventory_shipments/update_item_quantities"),
    INVENTORY_SHIPMENTS_UPDATE_TRACKING("inventory_shipments/update_tracking"),
    INVENTORY_TRANSFERS_ADD_ITEMS("inventory_transfers/add_items"),
    INVENTORY_TRANSFERS_CANCEL("inventory_transfers/cancel"),
    INVENTORY_TRANSFERS_COMPLETE("inventory_transfers/complete"),
    INVENTORY_TRANSFERS_READY_TO_SHIP("inventory_transfers/ready_to_ship"),
    INVENTORY_TRANSFERS_REMOVE_ITEMS("inventory_transfers/remove_items"),
    INVENTORY_TRANSFERS_UPDATED("inventory_transfers/updated"),
    INVENTORY_TRANSFERS_UPDATE_ITEM_QUANTITIES("inventory_transfers/update_item_quantities"),
    LOCALES_DESTROY("locales/destroy"),
    LOCATIONS_ACTIVATE("locations/activate"),
    LOCATIONS_DEACTIVATE("locations/deactivate"),
    MARKETS_BACKUP_REGION_UPDATE("markets_backup_region/update"),
    METAFIELD_DEFINITIONS_CREATE("metafield_definitions/create"),
    METAFIELD_DEFINITIONS_DELETE("metafield_definitions/delete"),
    METAFIELD_DEFINITIONS_UPDATE("metafield_definitions/update"),
    METAOBJECTS_CREATE("metaobjects/create"),
    METAOBJECTS_DELETE("metaobjects/delete"),
    METAOBJECTS_UPDATE("metaobjects/update"),
    ORDERS_EDITED("orders/edited"),
    ORDERS_LINK_REQUESTED("orders/link_requested"),
    ORDERS_RISK_ASSESSMENT_CHANGED("orders/risk_assessment_changed"),
    ORDERS_SHOPIFY_PROTECT_ELIGIBILITY_CHANGED("orders/shopify_protect_eligibility_changed"),
    ORDER_TRANSACTIONS_CREATE("order_transactions/create"),
    PAYMENT_SCHEDULES_DUE("payment_schedules/due"),
    PAYMENT_TERMS_CREATE("payment_terms/create"),
    PAYMENT_TERMS_DELETE("payment_terms/delete"),
    PAYMENT_TERMS_UPDATE("payment_terms/update"),
    PRODUCT_FEEDS_CREATE("product_feeds/create"),
    PRODUCT_FEEDS_FULL_SYNC("product_feeds/full_sync"),
    PRODUCT_FEEDS_FULL_SYNC_FINISH("product_feeds/full_sync_finish"),
    PRODUCT_FEEDS_INCREMENTAL_SYNC("product_feeds/incremental_sync"),
    PRODUCT_FEEDS_UPDATE("product_feeds/update"),
    PRODUCT_LISTINGS_ADD("product_listings/add"),
    PRODUCT_LISTINGS_REMOVE("product_listings/remove"),
    PRODUCT_LISTINGS_UPDATE("product_listings/update"),
    PRODUCT_PUBLICATIONS_CREATE("product_publications/create"),
    PRODUCT_PUBLICATIONS_DELETE("product_publications/delete"),
    PRODUCT_PUBLICATIONS_UPDATE("product_publications/update"),
    PROFILES_CREATE("profiles/create"),
    PROFILES_DELETE("profiles/delete"),
    PROFILES_UPDATE("profiles/update"),
    REQUESTED_ORDER_EDIT_CREATED("requested_order_edit/created"),
    REQUESTED_ORDER_EDIT_DECLINED("requested_order_edit/declined"),
    REQUESTED_ORDER_EDIT_RESOLVED("requested_order_edit/resolved"),
    RETURNS_APPROVE("returns/approve"),
    RETURNS_CANCEL("returns/cancel"),
    RETURNS_CLOSE("returns/close"),
    RETURNS_DECLINE("returns/decline"),
    RETURNS_PROCESS("returns/process"),
    RETURNS_REOPEN("returns/reopen"),
    RETURNS_REQUEST("returns/request"),
    RETURNS_UPDATE("returns/update"),
    REVERSE_DELIVERIES_ATTACH_DELIVERABLE("reverse_deliveries/attach_deliverable"),
    REVERSE_FULFILLMENT_ORDERS_DISPOSE("reverse_fulfillment_orders/dispose"),
    ROLLOUTS_CREATE("rollouts/create"),
    ROLLOUTS_DELETE("rollouts/delete"),
    ROLLOUTS_RESOURCE_CHANGE_ADDED("rollouts/resource_change_added"),
    ROLLOUTS_RESOURCE_CHANGE_REMOVED("rollouts/resource_change_removed"),
    ROLLOUTS_RESOURCE_CHANGE_UPDATED("rollouts/resource_change_updated"),
    ROLLOUTS_UPDATE("rollouts/update"),
    SCHEDULED_PRODUCT_LISTINGS_ADD("scheduled_product_listings/add"),
    SCHEDULED_PRODUCT_LISTINGS_REMOVE("scheduled_product_listings/remove"),
    SCHEDULED_PRODUCT_LISTINGS_UPDATE("scheduled_product_listings/update"),
    SEGMENTS_CREATE("segments/create"),
    SEGMENTS_DELETE("segments/delete"),
    SEGMENTS_UPDATE("segments/update"),
    SHIPPING_ADDRESSES_CREATE("shipping_addresses/create"),
    SHIPPING_ADDRESSES_UPDATE("shipping_addresses/update"),
    SUBSCRIPTION_BILLING_CYCLES_SKIP("subscription_billing_cycles/skip"),
    SUBSCRIPTION_BILLING_CYCLES_UNSKIP("subscription_billing_cycles/unskip"),
    SUBSCRIPTION_BILLING_CYCLE_EDITS_CREATE("subscription_billing_cycle_edits/create"),
    SUBSCRIPTION_BILLING_CYCLE_EDITS_DELETE("subscription_billing_cycle_edits/delete"),
    SUBSCRIPTION_BILLING_CYCLE_EDITS_UPDATE("subscription_billing_cycle_edits/update"),
    SUBSCRIPTION_CONTRACTS_ACTIVATE("subscription_contracts/activate"),
    SUBSCRIPTION_CONTRACTS_CANCEL("subscription_contracts/cancel"),
    SUBSCRIPTION_CONTRACTS_CREATE("subscription_contracts/create"),
    SUBSCRIPTION_CONTRACTS_EXPIRE("subscription_contracts/expire"),
    SUBSCRIPTION_CONTRACTS_FAIL("subscription_contracts/fail"),
    SUBSCRIPTION_CONTRACTS_PAUSE("subscription_contracts/pause"),
    SUBSCRIPTION_CONTRACTS_UPDATE("subscription_contracts/update"),
    TAX_SERVICES_CREATE("tax_services/create"),
    TAX_SERVICES_UPDATE("tax_services/update"),
    VARIANTS_IN_STOCK("variants/in_stock"),
    VARIANTS_OUT_OF_STOCK("variants/out_of_stock");

    private final String topic;
    
    WebhookEventType(String topic) {
        this.topic = topic;
    }
    
    public String getTopic() {
        return topic;
    }
    
    /**
     * Finds a webhook event type by topic string.
     *
     * @param topic the topic string
     * @return the matching WebhookEventType or null if not found
     */
    public static WebhookEventType fromTopic(String topic) {
        if (topic == null) {
            return null;
        }
        
        for (WebhookEventType eventType : values()) {
            if (eventType.topic.equals(topic)) {
                return eventType;
            }
        }
        
        return null;
    }
    
    /**
     * Checks if this event type is related to orders.
     *
     * @return true if this is an order-related event
     */
    public boolean isOrderEvent() {
        return topic.startsWith("orders/");
    }
    
    /**
     * Checks if this event type is related to products.
     *
     * @return true if this is a product-related event
     */
    public boolean isProductEvent() {
        return topic.startsWith("products/");
    }
    
    /**
     * Checks if this event type is related to customers.
     *
     * @return true if this is a customer-related event
     */
    public boolean isCustomerEvent() {
        return topic.startsWith("customers/");
    }
    
    /**
     * Checks if this event type is related to app lifecycle.
     *
     * @return true if this is an app-related event
     */
    public boolean isAppEvent() {
        return topic.startsWith("app/") || topic.startsWith("app_subscriptions/");
    }
    
    @Override
    public String toString() {
        return topic;
    }
}