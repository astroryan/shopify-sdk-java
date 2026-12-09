package io.github.astroryan.commerce.shoplineglobal.adapter;

import io.github.astroryan.commerce.model.FulfillmentStatus;
import io.github.astroryan.commerce.model.OrderStatus;
import io.github.astroryan.commerce.model.PaymentStatus;
import io.github.astroryan.commerce.model.ProductStatus;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The status tables and the scalar formats of the adapter, on the values the stored specification documents. */
class ShoplineGlobalStatusesTest {

    @Test
    void everyDocumentedStatusHasItsUnifiedValueAndAnyOtherIsUnknown() {
        assertThat(List.of("active", "draft", "archived", "ACTIVE", "hidden"))
            .extracting(status -> ShoplineGlobalStatuses.product(status))
            .containsExactly(ProductStatus.ACTIVE, ProductStatus.DRAFT, ProductStatus.ARCHIVED, ProductStatus.ACTIVE, ProductStatus.UNKNOWN);
        assertThat(ShoplineGlobalStatuses.product((String) null)).isEqualTo(ProductStatus.UNKNOWN);

        // The description of the field says "canceled", its example and the filter say "cancelled"
        assertThat(List.of("open", "canceled", "cancelled", "archived")).extracting(ShoplineGlobalStatuses::order)
            .containsExactly(OrderStatus.OPEN, OrderStatus.CANCELLED, OrderStatus.CANCELLED, OrderStatus.UNKNOWN);

        assertThat(List.of("unpaid", "pending", "authorized", "partially_paid", "paid", "partially_refunded", "refunded", "voided"))
            .extracting(ShoplineGlobalStatuses::payment)
            .containsExactly(PaymentStatus.PENDING, PaymentStatus.PENDING, PaymentStatus.AUTHORIZED, PaymentStatus.PARTIALLY_PAID,
                PaymentStatus.PAID, PaymentStatus.PARTIALLY_REFUNDED, PaymentStatus.REFUNDED, PaymentStatus.UNKNOWN);

        assertThat(List.of("fulfilled", "partial", "null", "", "restocked")).extracting(ShoplineGlobalStatuses::orderFulfillment)
            .containsExactly(FulfillmentStatus.FULFILLED, FulfillmentStatus.PARTIALLY_FULFILLED, FulfillmentStatus.UNFULFILLED,
                FulfillmentStatus.UNFULFILLED, FulfillmentStatus.UNKNOWN);
        assertThat(ShoplineGlobalStatuses.orderFulfillment(null)).isEqualTo(FulfillmentStatus.UNFULFILLED);

        assertThat(ShoplineGlobalStatuses.fulfillment("success")).isEqualTo(FulfillmentStatus.FULFILLED);
        assertThat(ShoplineGlobalStatuses.fulfillment("cancelled")).isEqualTo(FulfillmentStatus.UNKNOWN);
    }

    @Test
    void theValuesSentAreTheOnesTheSpecificationLists() {
        assertThat(ShoplineGlobalStatuses.product(ProductStatus.ACTIVE)).isEqualTo("active");
        assertThat(ShoplineGlobalStatuses.product(ProductStatus.DRAFT)).isEqualTo("draft");
        assertThat(ShoplineGlobalStatuses.product(ProductStatus.ARCHIVED)).isEqualTo("archived");
        assertThat(ShoplineGlobalStatuses.product(ProductStatus.UNKNOWN)).isNull();

        assertThat(ShoplineGlobalStatuses.orderFilter(OrderStatus.OPEN)).isEqualTo("open");
        assertThat(ShoplineGlobalStatuses.orderFilter(OrderStatus.CANCELLED)).isEqualTo("cancelled");
        assertThat(ShoplineGlobalStatuses.orderFilter(OrderStatus.CLOSED)).isNull();
        assertThat(ShoplineGlobalStatuses.orderFilter(OrderStatus.UNKNOWN)).isNull();
    }

    @Test
    void timesAmountsAndTagsAreReadInTheFormsOfTheExamples() {
        assertThat(ShoplineGlobalValues.instant("2024-10-21T11:32:56+08:00")).isEqualTo(Instant.parse("2024-10-21T03:32:56Z"));
        assertThat(ShoplineGlobalValues.instant("2023-03-22T10:15:00Z")).isEqualTo(Instant.parse("2023-03-22T10:15:00Z"));
        // The example of "create a fulfillment" has milliseconds since 1970
        assertThat(ShoplineGlobalValues.instant("1755482822634")).isEqualTo(Instant.ofEpochMilli(1755482822634L));
        assertThat(ShoplineGlobalValues.instant("")).isNull();
        assertThat(ShoplineGlobalValues.instant(null)).isNull();
        assertThat(ShoplineGlobalValues.parameter(Instant.parse("2024-10-21T03:32:55Z"))).isEqualTo("2024-10-21T03:32:55Z");

        assertThat(ShoplineGlobalValues.money("200.0", "USD").amount()).isEqualByComparingTo("200");
        assertThat(ShoplineGlobalValues.money("", "USD")).isNull();
        assertThat(ShoplineGlobalValues.money("1.00", null)).isNull();

        assertThat(ShoplineGlobalProductMapper.tags("DemoTag1,DemoTag2")).containsExactly("DemoTag1", "DemoTag2");
        assertThat(ShoplineGlobalProductMapper.tags("tag1 tag2")).containsExactly("tag1 tag2");
        assertThat(ShoplineGlobalProductMapper.tags("")).isEmpty();
        assertThat(ShoplineGlobalProductMapper.tags(null)).isEmpty();

        assertThat(ShoplineGlobalPagingLimits.limit(null, 50)).isNull();
        assertThat(ShoplineGlobalPagingLimits.limit(2, 50)).isEqualTo("2");
        assertThat(ShoplineGlobalPagingLimits.limit(Integer.MAX_VALUE, 50)).isEqualTo("50");
    }
}
