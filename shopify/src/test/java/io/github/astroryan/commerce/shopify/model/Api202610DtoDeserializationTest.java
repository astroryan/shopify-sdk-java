package io.github.astroryan.commerce.shopify.model;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import io.github.astroryan.commerce.shopify.config.JacksonConfiguration;
import io.github.astroryan.commerce.shopify.model.billing.AppSubscription;
import io.github.astroryan.commerce.shopify.model.collection.Collection;
import io.github.astroryan.commerce.shopify.model.common.CountPrecision;
import io.github.astroryan.commerce.shopify.model.customer.Customer;
import io.github.astroryan.commerce.shopify.model.customer.CustomerInput;
import io.github.astroryan.commerce.shopify.model.customer.CustomerMarketingConsentState;
import io.github.astroryan.commerce.shopify.model.discount.DiscountCodeBasicInput;
import io.github.astroryan.commerce.shopify.model.inventory.InventoryItem;
import io.github.astroryan.commerce.shopify.model.inventory.InventoryLevel;
import io.github.astroryan.commerce.shopify.model.metafield.Metafield;
import io.github.astroryan.commerce.shopify.model.metafield.MetafieldType;
import io.github.astroryan.commerce.shopify.model.order.Order;
import io.github.astroryan.commerce.shopify.model.order.OrderCancelReason;
import io.github.astroryan.commerce.shopify.model.order.OrderDisplayFinancialStatus;
import io.github.astroryan.commerce.shopify.model.order.OrderDisplayFulfillmentStatus;
import io.github.astroryan.commerce.shopify.model.order.OrderLineItem;
import io.github.astroryan.commerce.shopify.model.product.Product;
import io.github.astroryan.commerce.shopify.model.product.ProductStatus;
import io.github.astroryan.commerce.shopify.model.product.ProductVariant;
import io.github.astroryan.commerce.shopify.model.returns.ReturnInput;
import io.github.astroryan.commerce.shopify.model.returns.ReturnLineItemInput;
import io.github.astroryan.commerce.shopify.model.returns.ReturnStatus;
import io.github.astroryan.commerce.shopify.model.webhook.WebhookSubscription;
import io.github.astroryan.commerce.shopify.model.webhook.WebhookSubscriptionInput;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Reads JSON in the shape of Admin GraphQL 2026-10 objects into the DTOs that changed for this API
 * version, and writes the input DTOs whose removed fields must not be sent.
 *
 * The reading mapper is strict: it fails on a property the DTO does not have, so a passing test
 * also shows that every field of the sample is modelled. The samples are written by hand from the
 * 2026-10 schema; they are not recorded Shopify responses.
 */
class Api202610DtoDeserializationTest {

    private final ObjectMapper strict = new ObjectMapper().registerModule(new JavaTimeModule());
    // The mapper the SDK's services use
    private final ObjectMapper sdk = new JacksonConfiguration().objectMapper();

    @Test
    @DisplayName("Product: status UNLISTED, variantsCount, options, category and variants with inventory item")
    void product() throws Exception {
        Product product = strict.readValue("""
            {"id":"gid://shopify/Product/1","title":"T","status":"UNLISTED","totalVariants":2,
             "variantsCount":{"count":2,"precision":"EXACT"},
             "options":[{"id":"gid://shopify/ProductOption/1","name":"Size","position":1,"values":["S"],
                         "optionValues":[{"id":"gid://shopify/ProductOptionValue/1","name":"S","hasVariants":true}]}],
             "category":{"id":"gid://shopify/TaxonomyCategory/aa-1","name":"Shirts"},
             "variants":{"edges":[{"cursor":"c","node":{"id":"gid://shopify/ProductVariant/1","title":"S","sku":"SKU",
                 "price":"10.00","compareAtPrice":null,"position":1,"taxable":true,"availableForSale":true,
                 "inventoryQuantity":3,"inventoryPolicy":"DENY",
                 "inventoryItem":{"id":"gid://shopify/InventoryItem/1","sku":"SKU","tracked":true,"requiresShipping":true,
                                  "unitCost":{"amount":"4.00","currencyCode":"USD"},"countryCodeOfOrigin":"US"},
                 "selectedOptions":[{"name":"Size","value":"S"}],
                 "createdAt":"2026-10-01T00:00:00Z","updatedAt":"2026-10-01T00:00:00Z"}}],
               "pageInfo":{"hasNextPage":false,"hasPreviousPage":false}}}
            """, Product.class);

        assertThat(product.getStatus()).isEqualTo(ProductStatus.UNLISTED);
        assertThat(product.getVariantsCount().getCount()).isEqualTo(2);
        assertThat(product.getVariantsCount().getPrecision()).isEqualTo(CountPrecision.EXACT);
        assertThat(product.getTotalVariants()).isEqualTo(2);
        assertThat(product.getOptions().get(0).getName()).isEqualTo("Size");
        assertThat(product.getOptions().get(0).getOptionValues().get(0).getName()).isEqualTo("S");
        assertThat(product.getCategory().getName()).isEqualTo("Shirts");

        ProductVariant variant = product.getVariants().getEdges().get(0).getNode();
        assertThat(variant.getSku()).isEqualTo("SKU");
        assertThat(variant.getSelectedOptions().get(0).getValue()).isEqualTo("S");
        assertThat(variant.getInventoryItem().getUnitCost().getAmount()).isEqualTo("4.00");
        // The REST-shaped InventoryItem reads the GraphQL names
        assertThat(variant.getInventoryItem().getRequiresShipping()).isTrue();
        assertThat(variant.getInventoryItem().getCountryCodeOfOrigin()).isEqualTo("US");
    }

    @Test
    @DisplayName("Customer: numberOfOrders, amountSpent as MoneyV2, default email address and phone number")
    void customer() throws Exception {
        Customer customer = strict.readValue("""
            {"id":"gid://shopify/Customer/1","numberOfOrders":"5",
             "amountSpent":{"amount":"12.50","currencyCode":"USD"},
             "defaultEmailAddress":{"emailAddress":"a@example.com","marketingState":"SUBSCRIBED",
                                    "marketingOptInLevel":"SINGLE_OPT_IN","marketingUpdatedAt":"2026-10-01T00:00:00Z"},
             "defaultPhoneNumber":{"phoneNumber":"+15550100","marketingState":"SUBSCRIBED",
                                   "smsMarketingConsent":{"state":"NEVER_SUBSCRIBED","optInLevel":"SINGLE_OPT_IN",
                                                          "collectedFrom":"SHOPIFY","updatedAt":null}}}
            """, Customer.class);

        assertThat(customer.getNumberOfOrders()).isEqualTo(5L);
        assertThat(customer.getAmountSpent().getAmount()).isEqualTo("12.50");
        assertThat(customer.getAmountSpent().getCurrencyCode()).isEqualTo("USD");
        assertThat(customer.getDefaultEmailAddress().getEmailAddress()).isEqualTo("a@example.com");
        assertThat(customer.getDefaultPhoneNumber().getPhoneNumber()).isEqualTo("+15550100");
        // CustomerPhoneNumber.smsMarketingConsent exists from 2026-10 only
        assertThat(customer.getDefaultPhoneNumber().getSmsMarketingConsent().getState())
            .isEqualTo(CustomerMarketingConsentState.NEVER_SUBSCRIBED);
    }

    @Test
    @DisplayName("Order: display statuses, money bags, shipping lines as a connection, line item weight and sets")
    void order() throws Exception {
        Order order = strict.readValue("""
            {"id":"gid://shopify/Order/1","name":"#1001","number":1001,"cancelReason":"STAFF",
             "displayFinancialStatus":"EXPIRED","displayFulfillmentStatus":"FULFILLMENT_NOT_REQUIRED",
             "totalPriceSet":{"shopMoney":{"amount":"10.00","currencyCode":"USD"},
                              "presentmentMoney":{"amount":"10.00","currencyCode":"USD"}},
             "shippingLines":{"edges":[{"cursor":"c","node":{"id":"gid://shopify/ShippingLine/1","title":"Std","code":"STD",
                 "carrierIdentifier":"x","originalPriceSet":{"shopMoney":{"amount":"5.00","currencyCode":"USD"}},
                 "taxLines":[{"title":"VAT","rate":0.2,"price":"1.00",
                              "priceSet":{"shopMoney":{"amount":"1.00","currencyCode":"USD"}}}]}}],
               "pageInfo":{"hasNextPage":false,"hasPreviousPage":false}},
             "lineItems":{"edges":[{"cursor":"c","node":{"id":"gid://shopify/LineItem/1","quantity":1,"isGiftCard":false,
                 "weight":{"unit":"KILOGRAMS","value":1.5},
                 "originalTotalSet":{"shopMoney":{"amount":"10.00","currencyCode":"USD"}}}}]}}
            """, Order.class);

        assertThat(order.getNumber()).isEqualTo(1001);
        assertThat(order.getCancelReason()).isEqualTo(OrderCancelReason.STAFF);
        assertThat(order.getDisplayFinancialStatus()).isEqualTo(OrderDisplayFinancialStatus.EXPIRED);
        assertThat(order.getDisplayFulfillmentStatus()).isEqualTo(OrderDisplayFulfillmentStatus.FULFILLMENT_NOT_REQUIRED);
        assertThat(order.getTotalPriceSet().getPresentmentMoney().getAmount()).isEqualTo("10.00");
        assertThat(order.getShippingLines().getEdges()).hasSize(1);
        assertThat(order.getShippingLines().getEdges().get(0).getNode().getCarrierIdentifier()).isEqualTo("x");
        assertThat(order.getShippingLines().getEdges().get(0).getNode().getTaxLines().get(0).getPriceSet().getShopMoney().getAmount())
            .isEqualTo("1.00");

        // OrderLineItemConnection lost its edges before the DTO fix
        assertThat(order.getLineItems().getEdges()).hasSize(1);
        OrderLineItem lineItem = order.getLineItems().getEdges().get(0).getNode();
        assertThat(lineItem.getIsGiftCard()).isFalse();
        assertThat(lineItem.getWeight().getValue()).isEqualTo(1.5);
        assertThat(lineItem.getOriginalTotalSet().getShopMoney().getAmount()).isEqualTo("10.00");
    }

    @Test
    @DisplayName("WebhookSubscription: uri, filter, name and apiVersion as an object")
    void webhookSubscription() throws Exception {
        WebhookSubscription subscription = strict.readValue("""
            {"id":"gid://shopify/WebhookSubscription/1","topic":"ORDERS_CREATE","uri":"https://example.com/hook",
             "format":"JSON","filter":null,"name":"orders","includeFields":[],"metafieldNamespaces":[],
             "apiVersion":{"displayName":"2026-10 (Latest)","handle":"2026-10","supported":true},
             "createdAt":"2026-10-01T00:00:00Z","updatedAt":"2026-10-01T00:00:00Z"}
            """, WebhookSubscription.class);

        assertThat(subscription.getUri()).isEqualTo("https://example.com/hook");
        assertThat(subscription.getName()).isEqualTo("orders");
        assertThat(subscription.getApiVersion().getHandle()).isEqualTo("2026-10");
        assertThat(subscription.getApiVersion().getSupported()).isTrue();
    }

    @Test
    @DisplayName("Metafield: lowercase type on the wire, unknown type as null, GraphQL date names")
    void metafield() throws Exception {
        Metafield metafield = strict.readValue("""
            {"id":"gid://shopify/Metafield/1","namespace":"custom","key":"k","value":"v","type":"single_line_text_field",
             "ownerType":"PRODUCT","compareDigest":"abc","jsonValue":"v",
             "createdAt":"2026-10-01T00:00:00Z","updatedAt":"2026-10-01T00:00:00Z"}
            """, Metafield.class);

        assertThat(metafield.getType()).isEqualTo(MetafieldType.SINGLE_LINE_TEXT_FIELD);
        assertThat(metafield.getOwnerType()).isEqualTo("PRODUCT");
        assertThat(metafield.getCompareDigest()).isEqualTo("abc");
        assertThat(metafield.getJsonValue().asText()).isEqualTo("v");
        assertThat(metafield.getCreatedAt()).hasToString("2026-10-01T00:00:00Z");

        // The constant name, as older versions of the SDK wrote it, is still read
        assertThat(strict.readValue("{\"type\":\"SINGLE_LINE_TEXT_FIELD\"}", Metafield.class).getType())
            .isEqualTo(MetafieldType.SINGLE_LINE_TEXT_FIELD);
        assertThat(strict.readValue("{\"type\":\"some_future_type\"}", Metafield.class).getType()).isNull();
        // A list type and a type added for this version, written in Shopify's form
        assertThat(strict.writeValueAsString(MetafieldType.LIST_LINK)).isEqualTo("\"list.link\"");
        assertThat(strict.readValue("\"list.link\"", MetafieldType.class)).isEqualTo(MetafieldType.LIST_LINK);
        assertThat(strict.writeValueAsString(MetafieldType.SINGLE_LINE_TEXT_FIELD)).isEqualTo("\"single_line_text_field\"");
    }

    @Test
    @DisplayName("Inventory: named quantities on the level, REST names still read on the item")
    void inventory() throws Exception {
        InventoryLevel level = strict.readValue("""
            {"id":"gid://shopify/InventoryLevel/1","updatedAt":"2026-10-01T00:00:00Z",
             "quantities":[{"id":"gid://shopify/InventoryQuantity/1","name":"available","quantity":7,"updatedAt":null}]}
            """, InventoryLevel.class);
        assertThat(level.getQuantities().get(0).getName()).isEqualTo("available");
        assertThat(level.getQuantities().get(0).getQuantity()).isEqualTo(7);
        assertThat(level.getUpdatedAt()).hasToString("2026-10-01T00:00:00Z");

        InventoryItem restItem = strict.readValue(
            "{\"id\":\"1\",\"requires_shipping\":true,\"created_at\":\"2026-10-01T00:00:00Z\",\"cost\":\"4.00\"}",
            InventoryItem.class);
        assertThat(restItem.getRequiresShipping()).isTrue();
        assertThat(restItem.getCost()).isEqualByComparingTo("4.00");
        assertThat(restItem.getCreatedAt()).hasToString("2026-10-01T00:00:00Z");
    }

    @Test
    @DisplayName("Collection.productsCount as a Count, AppSubscription with GraphQL names, ReturnStatus.CANCELED")
    void otherChangedTypes() throws Exception {
        Collection collection = strict.readValue(
            "{\"id\":\"gid://shopify/Collection/1\",\"productsCount\":{\"count\":4,\"precision\":\"AT_LEAST\"}}",
            Collection.class);
        assertThat(collection.getProductsCount().getCount()).isEqualTo(4);
        assertThat(collection.getProductsCount().getPrecision()).isEqualTo(CountPrecision.AT_LEAST);

        AppSubscription subscription = strict.readValue("""
            {"id":"gid://shopify/AppSubscription/1","name":"Pro","status":"ACTIVE","test":true,"trialDays":7,
             "returnUrl":"https://example.com","createdAt":"2026-10-01T00:00:00Z","currentPeriodEnd":"2026-11-01T00:00:00Z"}
            """, AppSubscription.class);
        // GraphQL returns the status in upper case
        assertThat(subscription.isActive()).isTrue();
        assertThat(subscription.getTrialDays()).isEqualTo(7);
        assertThat(subscription.getReturnUrl()).isEqualTo("https://example.com");
        assertThat(subscription.getCurrentPeriodEnd()).hasToString("2026-11-01T00:00:00Z");

        assertThat(strict.readValue("\"CANCELED\"", ReturnStatus.class)).isEqualTo(ReturnStatus.CANCELED);
    }

    @Test
    @DisplayName("An enum value of a later API version is read as null by the SDK mapper")
    void unknownEnumValue() throws Exception {
        Product product = sdk.readValue(
            "{\"id\":\"gid://shopify/Product/1\",\"status\":\"A_STATUS_ADDED_LATER\",\"fieldAddedLater\":true}", Product.class);

        assertThat(product.getStatus()).isNull();
        assertThat(product.getId().getValue()).isEqualTo("gid://shopify/Product/1");
    }

    @Test
    @DisplayName("Input fields that no supported API version has are only sent when set")
    @SuppressWarnings("deprecation")
    void removedInputFieldsAreNotSentAsNull() throws Exception {
        String webhookInput = sdk.writeValueAsString(WebhookSubscriptionInput.builder().uri("https://example.com/hook").build());
        assertThat(webhookInput).contains("\"uri\":\"https://example.com/hook\"")
            .doesNotContain("callbackUrl", "privateMetafieldNamespaces", "\"name\"");
        // name exists from 2026-04: it is sent when the caller sets it
        assertThat(sdk.writeValueAsString(WebhookSubscriptionInput.builder().uri("https://example.com/hook").name("orders").build()))
            .contains("\"name\":\"orders\"");

        String discountInput = sdk.writeValueAsString(DiscountCodeBasicInput.builder().title("t").build());
        assertThat(discountInput).contains("\"context\"").doesNotContain("customerSelection");

        String customerInput = sdk.writeValueAsString(new CustomerInput());
        assertThat(customerInput).doesNotContain("\"addresses\"");

        ReturnLineItemInput lineItem = new ReturnLineItemInput();
        lineItem.setQuantity(1);
        ReturnInput returnInput = new ReturnInput();
        returnInput.setReturnLineItems(java.util.List.of(lineItem));
        String returnJson = sdk.writeValueAsString(returnInput);
        assertThat(returnJson).contains("\"quantity\":1").doesNotContain("notifyCustomer", "\"returnReason\"");
    }
}
