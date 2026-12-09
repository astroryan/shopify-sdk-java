package io.github.astroryan.commerce.cafe24;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;
import java.util.List;

/**
 * What the adapter reads of each Cafe24 resource: the fields it maps, under the names of the
 * documentation's examples. The generated classes declare one class per operation for the same
 * resource, and type what {@code embed} returns as a value of any kind; the adapter converts both to
 * these views with the SDK's mapper, so each resource is mapped in one place.
 *
 * <p>The shapes of {@link Variant}, {@link OrderItem}, {@link Buyer} and {@link Receiver} are those
 * of the examples of the sub-resource operations ({@code GET /products/{no}/variants},
 * {@code GET /orders/{id}/items}, {@code …/buyer}, {@code …/receivers}). That {@code embed} returns
 * the same shapes was not confirmed with a mall.
 */
final class Cafe24Views {

    private Cafe24Views() {
    }

    record Product(@JsonProperty("product_no") String productNo, @JsonProperty("product_name") String productName,
                   @JsonProperty("description") String description, @JsonProperty("display") String display,
                   @JsonProperty("selling") String selling, @JsonProperty("price") BigDecimal price,
                   @JsonProperty("supply_price") BigDecimal supplyPrice,
                   @JsonProperty("retail_price") BigDecimal retailPrice, @JsonProperty("product_tag") Object productTag,
                   @JsonProperty("detail_image") String detailImage, @JsonProperty("created_date") String createdDate,
                   @JsonProperty("updated_date") String updatedDate, @JsonProperty("variants") Object variants,
                   @JsonProperty("tax_type") String taxType, @JsonProperty("tax_rate") Integer taxRate,
                   @JsonProperty("custom_product_code") String customProductCode,
                   @JsonProperty("brand_code") String brandCode,
                   @JsonProperty("manufacturer_code") String manufacturerCode,
                   @JsonProperty("supplier_code") String supplierCode, @JsonProperty("category") Object category,
                   @JsonProperty("hscode") String hscode, @JsonProperty("product_condition") String productCondition,
                   @JsonProperty("eng_product_name") String engProductName,
                   @JsonProperty("product_code") String productCode, @JsonProperty("shop_no") Integer shopNo,
                   @JsonProperty("sold_out") String soldOut, @JsonProperty("approve_status") String approveStatus) {
    }

    record Category(@JsonProperty("category_no") Integer categoryNo) {
    }

    /** @param inventories set in the answer to an update, which carries the stock there instead of in {@code quantity} */
    record Variant(@JsonProperty("variant_code") String variantCode,
                   @JsonProperty("custom_variant_code") String customVariantCode,
                   @JsonProperty("additional_amount") BigDecimal additionalAmount,
                   @JsonProperty("options") List<Option> options, @JsonProperty("quantity") BigDecimal quantity,
                   @JsonProperty("use_inventory") String useInventory, @JsonProperty("display") String display,
                   @JsonProperty("selling") String selling, @JsonProperty("inventories") Inventory inventories) {
    }

    record Option(@JsonProperty("name") String name, @JsonProperty("value") String value) {
    }

    record Inventory(@JsonProperty("quantity") BigDecimal quantity, @JsonProperty("use_inventory") String useInventory,
                     @JsonProperty("safety_inventory") BigDecimal safetyInventory,
                     @JsonProperty("inventory_control_type") String inventoryControlType,
                     @JsonProperty("display_soldout") String displaySoldout) {
    }

    record Order(@JsonProperty("order_id") String orderId, @JsonProperty("canceled") String canceled,
                 @JsonProperty("paid") String paid, @JsonProperty("shipping_status") String shippingStatus,
                 @JsonProperty("currency") String currency, @JsonProperty("actual_order_amount") Amounts actualOrderAmount,
                 @JsonProperty("initial_order_amount") Amounts initialOrderAmount,
                 @JsonProperty("member_id") String memberId, @JsonProperty("member_email") String memberEmail,
                 @JsonProperty("order_date") String orderDate, @JsonProperty("cancel_date") String cancelDate,
                 @JsonProperty("order_place_id") String orderPlaceId, @JsonProperty("market_id") String marketId,
                 @JsonProperty("payment_method") Object paymentMethod,
                 @JsonProperty("payment_gateway_names") Object paymentGatewayNames,
                 @JsonProperty("shop_no") Integer shopNo, @JsonProperty("items") Object items,
                 @JsonProperty("buyer") Object buyer, @JsonProperty("receivers") Object receivers) {
    }

    record Amounts(@JsonProperty("order_price_amount") BigDecimal orderPriceAmount,
                   @JsonProperty("shipping_fee") BigDecimal shippingFee, @JsonProperty("tax") BigDecimal tax,
                   @JsonProperty("payment_amount") BigDecimal paymentAmount) {
    }

    record OrderItem(@JsonProperty("order_item_code") String orderItemCode, @JsonProperty("product_no") String productNo,
                     @JsonProperty("variant_code") String variantCode,
                     @JsonProperty("custom_variant_code") String customVariantCode,
                     @JsonProperty("product_name") String productName, @JsonProperty("quantity") Integer quantity,
                     @JsonProperty("product_price") BigDecimal productPrice,
                     @JsonProperty("option_price") BigDecimal optionPrice,
                     @JsonProperty("payment_amount") BigDecimal paymentAmount,
                     @JsonProperty("order_status") String orderStatus, @JsonProperty("status_code") String statusCode,
                     @JsonProperty("claim_code") String claimCode, @JsonProperty("shipping_code") String shippingCode,
                     @JsonProperty("tracking_no") String trackingNo) {
    }

    record Buyer(@JsonProperty("member_id") String memberId, @JsonProperty("email") String email) {
    }

    record Receiver(@JsonProperty("name") String name, @JsonProperty("address1") String address1,
                    @JsonProperty("address2") String address2, @JsonProperty("city_en") String cityEn,
                    @JsonProperty("state_en") String stateEn, @JsonProperty("zipcode") String zipcode,
                    @JsonProperty("country_code") String countryCode, @JsonProperty("cellphone") String cellphone,
                    @JsonProperty("phone") String phone) {
    }

    /** @param orderItemCode in the answer to a create; {@code items} in a list */
    record Shipment(@JsonProperty("shipping_code") String shippingCode, @JsonProperty("order_id") String orderId,
                    @JsonProperty("tracking_no") String trackingNo,
                    @JsonProperty("shipping_company_code") String shippingCompanyCode,
                    @JsonProperty("carrier_id") Integer carrierId, @JsonProperty("status") String status,
                    @JsonProperty("order_item_code") List<String> orderItemCode,
                    @JsonProperty("items") List<ShipmentItem> items) {
    }

    record ShipmentItem(@JsonProperty("order_item_code") String orderItemCode, @JsonProperty("status") String status) {
    }

    record Customer(@JsonProperty("member_id") String memberId, @JsonProperty("email") String email,
                    @JsonProperty("cellphone") String cellphone, @JsonProperty("name") String name,
                    @JsonProperty("address1") String address1, @JsonProperty("address2") String address2,
                    @JsonProperty("city") String city, @JsonProperty("state") String state,
                    @JsonProperty("zipcode") String zipcode, @JsonProperty("country_code") String countryCode,
                    @JsonProperty("created_date") String createdDate, @JsonProperty("group_no") Integer groupNo,
                    @JsonProperty("total_points") BigDecimal totalPoints,
                    @JsonProperty("available_points") BigDecimal availablePoints,
                    @JsonProperty("available_credits") BigDecimal availableCredits,
                    @JsonProperty("member_authentication") String memberAuthentication) {
    }

    record Shop(@JsonProperty("shop_no") Integer shopNo, @JsonProperty("default") String isDefault,
                @JsonProperty("shop_name") String shopName, @JsonProperty("primary_domain") String primaryDomain,
                @JsonProperty("base_domain") String baseDomain, @JsonProperty("currency_code") String currencyCode,
                @JsonProperty("timezone") String timezone, @JsonProperty("language_code") String languageCode) {
    }
}
