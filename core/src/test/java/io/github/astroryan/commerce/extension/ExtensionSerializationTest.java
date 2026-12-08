package io.github.astroryan.commerce.extension;

import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.api.standin.CommerceJson;
import io.github.astroryan.commerce.api.standin.Platform;
import io.github.astroryan.commerce.api.standin.StoreRef;
import io.github.astroryan.commerce.model.Address;
import io.github.astroryan.commerce.model.CreateProduct;
import io.github.astroryan.commerce.model.CreateVariant;
import io.github.astroryan.commerce.model.FulfillmentStatus;
import io.github.astroryan.commerce.model.Image;
import io.github.astroryan.commerce.model.Money;
import io.github.astroryan.commerce.model.OptionValue;
import io.github.astroryan.commerce.model.Order;
import io.github.astroryan.commerce.model.OrderLine;
import io.github.astroryan.commerce.model.OrderQuery;
import io.github.astroryan.commerce.model.OrderStatus;
import io.github.astroryan.commerce.model.PaymentStatus;
import io.github.astroryan.commerce.model.Product;
import io.github.astroryan.commerce.model.ProductOption;
import io.github.astroryan.commerce.model.ProductStatus;
import io.github.astroryan.commerce.model.Variant;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The SDK's JSON form of entities and requests (design section 6.4). */
class ExtensionSerializationTest {

    private static final StoreRef STORE = StoreRef.of(Platform.CAFE24, "acmemall");

    private final ObjectMapper mapper = CommerceJson.mapper();

    @Test
    void aProductWithItsExtensionSurvivesTheRoundTrip() throws Exception {
        Product product = Product.builder().store(STORE).id("128").title("Linen shirt")
                .descriptionHtml("<p>Washed linen.</p>").status(ProductStatus.DRAFT).tags(List.of("summer"))
                .options(List.of(new ProductOption("Size", List.of("S", "M"))))
                .variants(List.of(Variant.builder().store(STORE).id("P000000T000A").productId("128").sku("LS-01")
                        .price(Money.of("39000.00", "KRW")).optionValues(List.of(new OptionValue("Size", "S")))
                        .inventoryQuantity(3).build()))
                .images(List.of(new Image("https://example.com/shirt.jpg", "A shirt")))
                .createdAt(Instant.parse("2026-12-01T09:30:00Z")).updatedAt(Instant.parse("2026-12-02T10:00:00.123Z"))
                .extension(new TestCafe24Product(new BigDecimal("21000.00"), "P000000T")).build();

        String json = mapper.writeValueAsString(product);
        Product read = mapper.readValue(json, Product.class);

        assertThat(read).isEqualTo(product);
        assertThat(read.extension(TestCafe24Product.class)).map(TestCafe24Product::productCode).contains("P000000T");
    }

    @Test
    void theJsonFormIsKeyedByPlatformAsInTheDesign() throws Exception {
        Product product = Product.builder().id("128").title("Linen shirt").status(ProductStatus.DRAFT)
                .extension(new TestCafe24Product(new BigDecimal("21000.00"), "P000000T")).build();

        JsonNode tree = mapper.valueToTree(product);

        assertThat(tree.get("id").asText()).isEqualTo("128");
        assertThat(tree.get("status").asText()).isEqualTo("DRAFT");
        assertThat(tree.get("extensions")).isEqualTo(mapper.readTree(
                "{\"cafe24\": {\"supplyPrice\": \"21000.00\", \"productCode\": \"P000000T\"}}"));
    }

    @Test
    void anExtensionWhoseModuleIsAbsentIsKeptOpaqueAndWrittenBackUnchanged() throws Exception {
        String json = """
                {"id": "gid://shopify/Product/1", "title": "Linen shirt",
                 "extensions": {
                   "shopify": {"productType": "Shirts", "seo": {"title": null, "tags": [1, 2.50, "x"]}, "futureField": true},
                   "cafe24": {"supplyPrice": "21000.00"}}}
                """;

        Product product = mapper.readValue(json, Product.class);

        OpaqueExtension opaque = product.extension(OpaqueExtension.class).orElseThrow();
        assertThat(opaque.platform()).isEqualTo(Platform.SHOPIFY);
        assertThat(opaque.json().get("productType").asText()).isEqualTo("Shirts");
        assertThat(product.extension(TestCafe24Product.class)).isPresent();
        assertThat(product.extension(TestShopifyProduct.class)).as("no ExtensionTypes declares it").isEmpty();

        JsonNode written = mapper.readTree(mapper.writeValueAsString(product));
        assertThat(written.get("extensions").get("shopify"))
                .isEqualTo(mapper.readTree(json).get("extensions").get("shopify"));
        assertThat(mapper.readValue(mapper.writeValueAsString(product), Product.class)).isEqualTo(product);
    }

    @Test
    void anOpaqueExtensionIsIgnoredAndReportedLikeAnyForeignExtension() throws Exception {
        Product product = mapper.readValue("{\"extensions\": {\"shopify\": {\"productType\": \"Shirts\"}}}", Product.class);
        StringBuilder reported = new StringBuilder();

        product.extensions().reportIgnored(Platform.CAFE24, (target, type) -> reported.append(type.getSimpleName()));

        assertThat(reported).hasToString("OpaqueExtension");
    }

    @Test
    void aRequestWithEntityAndScopeExtensionsSurvivesTheRoundTrip() throws Exception {
        CreateProduct request = CreateProduct.builder().title("Linen shirt").status(ProductStatus.DRAFT)
                .variant(CreateVariant.builder().sku("LS-01").price(Money.of("39000", "KRW")).build())
                .extension(new TestCafe24Product(new BigDecimal("21000"), null))
                .extension(new OpaqueExtension(Platform.SHOPIFY, mapper.readTree("{\"productType\": \"Shirts\"}")))
                .scope(new TestCafe24Shop(2)).build();

        String json = mapper.writeValueAsString(request);
        CreateProduct read = mapper.readValue(json, CreateProduct.class);

        assertThat(read).isEqualTo(request);
        assertThat(read.scope().get(TestCafe24Shop.class)).contains(new TestCafe24Shop(2));
        assertThat(mapper.readTree(json).get("scope")).isEqualTo(mapper.readTree("{\"cafe24\": {\"shopNo\": 2}}"));
    }

    @Test
    void anOrderWithNestedLinesAndAQuerySurviveTheRoundTrip() throws Exception {
        Order order = Order.builder().store(STORE).id("20261201-0000011").number("20261201-0000011")
                .status(OrderStatus.OPEN).paymentStatus(PaymentStatus.PAID)
                .fulfillmentStatus(FulfillmentStatus.PARTIALLY_FULFILLED).currency("KRW")
                .subtotal(Money.of("78000", "KRW")).total(Money.of("81000.50", "KRW"))
                .lines(List.of(OrderLine.builder().id("20261201-0000011-01").productId("128").quantity(2)
                        .unitPrice(Money.of("39000", "KRW")).total(Money.of("78000", "KRW")).build()))
                .shippingAddress(Address.builder().name("Kim").city("Seoul").countryCode("KR").build())
                .createdAt(Instant.parse("2026-12-01T00:00:00Z")).build();
        OrderQuery query = OrderQuery.builder().createdAfter(Instant.parse("2026-11-01T00:00:00Z"))
                .status(OrderStatus.OPEN).pageSize(100).cursor("o1.100..").scope(new TestCafe24Shop(2)).build();

        assertThat(mapper.readValue(mapper.writeValueAsString(order), Order.class)).isEqualTo(order);
        assertThat(mapper.readValue(mapper.writeValueAsString(query), OrderQuery.class)).isEqualTo(query);
    }

    @Test
    void anEntityWithoutExtensionsIsReadWithNone() throws Exception {
        Product product = mapper.readValue("{\"id\": \"1\"}", Product.class);

        assertThat(product.extensions().isEmpty()).isTrue();
        assertThat(product.variants()).isEmpty();
        assertThat(mapper.readTree(mapper.writeValueAsString(product)).get("extensions").isEmpty()).isTrue();
    }

    @Test
    void aStatusOfANewerSdkIsReadAsUnknown() throws Exception {
        assertThat(mapper.readValue("{\"status\": \"SCHEDULED\"}", Product.class).status()).isEqualTo(ProductStatus.UNKNOWN);
    }

    @Test
    void aKeyThatIsNoPlatformIsRefused() {
        assertThatThrownBy(() -> mapper.readValue("{\"extensions\": {\"woocommerce\": {}}}", Product.class))
                .isInstanceOf(JsonMappingException.class)
                .hasMessageContaining("woocommerce");
    }
}
