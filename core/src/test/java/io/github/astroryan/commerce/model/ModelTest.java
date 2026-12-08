package io.github.astroryan.commerce.model;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ModelTest {

    @Test
    void moneyKeepsTheDigitsItWasGiven() {
        Money money = Money.of("39000.00", "KRW");

        assertThat(money.amount()).isEqualTo(new BigDecimal("39000.00"));
        assertThat(money.currency()).isEqualTo("KRW");
        assertThatThrownBy(() -> new Money(null, "KRW")).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Money(BigDecimal.ONE, null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void anEntityNeverHasANullListAndCannotBeChangedThroughTheListItWasBuiltFrom() {
        List<String> tags = new ArrayList<>(List.of("summer"));
        Product product = Product.builder().id("1").tags(tags).build();
        tags.add("winter");

        assertThat(product.tags()).containsExactly("summer");
        assertThat(product.variants()).isEmpty();
        assertThat(product.options()).isEmpty();
        assertThat(product.images()).isEmpty();
        assertThat(product.extensions().isEmpty()).isTrue();
        assertThatThrownBy(() -> product.tags().add("x")).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void anUpdateKeepsNotSetApartFromEmpty() {
        assertThat(UpdateProduct.builder().title("New title").build().tags()).as("not set: unchanged").isNull();
        assertThat(UpdateProduct.builder().tags(List.of()).build().tags()).as("empty: remove all").isEmpty();
        assertThat(UpdateVariant.builder().build().optionValues()).isNull();
    }

    @Test
    void aQueryAtAnotherPageKeepsItsFilters() {
        OrderQuery query = OrderQuery.builder().status(OrderStatus.OPEN).pageSize(100).build();

        OrderQuery next = query.withCursor("next");

        assertThat(next.cursor()).isEqualTo("next");
        assertThat(next.status()).isEqualTo(OrderStatus.OPEN);
        assertThat(next.pageSize()).isEqualTo(100);
        assertThat(query.cursor()).isNull();
        assertThat(ProductQuery.builder().pageSize(5).build().withCursor("c")).isEqualTo(new ProductQuery(5, "c", null));
        assertThat(CustomerQuery.builder().pageSize(5).build().withCursor("c")).isEqualTo(new CustomerQuery(5, "c", null));
    }

    @Test
    void toBuilderCopiesEveryField() {
        Variant variant = Variant.builder().id("v1").productId("p1").sku("LS-01").barcode("880")
                .price(Money.of("10", "KRW")).compareAtPrice(Money.of("12", "KRW"))
                .optionValues(List.of(new OptionValue("Size", "S"))).inventoryQuantity(3).build();
        Customer customer = Customer.builder().id("c1").email("a@example.com").phone("1").fullName("A B")
                .firstName("A").lastName("B").defaultAddress(Address.builder().city("Seoul").build()).build();

        assertThat(variant.toBuilder().build()).isEqualTo(variant);
        assertThat(customer.toBuilder().build()).isEqualTo(customer);
        assertThat(variant.toBuilder().sku("LS-02").build().price()).isEqualTo(variant.price());
    }

    @Test
    void everyEnumHasUnknown() {
        assertThat(ProductStatus.valueOf("UNKNOWN")).isNotNull();
        assertThat(OrderStatus.valueOf("UNKNOWN")).isNotNull();
        assertThat(PaymentStatus.valueOf("UNKNOWN")).isNotNull();
        assertThat(FulfillmentStatus.valueOf("UNKNOWN")).isNotNull();
        assertThat(WebhookTopic.valueOf("UNKNOWN")).isNotNull();
    }
}
