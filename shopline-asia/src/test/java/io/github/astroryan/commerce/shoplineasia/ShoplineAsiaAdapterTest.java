package io.github.astroryan.commerce.shoplineasia;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.astroryan.commerce.Commerce;
import io.github.astroryan.commerce.CommerceRuntime;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.api.Capability;
import io.github.astroryan.commerce.api.CommerceClient;
import io.github.astroryan.commerce.auth.StoreToken;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.error.FieldError;
import io.github.astroryan.commerce.error.UnsupportedCapabilityException;
import io.github.astroryan.commerce.error.ValidationException;
import io.github.astroryan.commerce.model.Address;
import io.github.astroryan.commerce.model.AdjustInventory;
import io.github.astroryan.commerce.model.CancelOrder;
import io.github.astroryan.commerce.model.CreateCustomer;
import io.github.astroryan.commerce.model.CreateFulfillment;
import io.github.astroryan.commerce.model.CreateProduct;
import io.github.astroryan.commerce.model.CreateVariant;
import io.github.astroryan.commerce.model.Fulfillment;
import io.github.astroryan.commerce.model.FulfillmentLine;
import io.github.astroryan.commerce.model.FulfillmentStatus;
import io.github.astroryan.commerce.model.Image;
import io.github.astroryan.commerce.model.Money;
import io.github.astroryan.commerce.model.OptionValue;
import io.github.astroryan.commerce.model.Order;
import io.github.astroryan.commerce.model.OrderStatus;
import io.github.astroryan.commerce.model.PaymentStatus;
import io.github.astroryan.commerce.model.Product;
import io.github.astroryan.commerce.model.ProductOption;
import io.github.astroryan.commerce.model.ProductQuery;
import io.github.astroryan.commerce.model.ProductStatus;
import io.github.astroryan.commerce.model.SetInventory;
import io.github.astroryan.commerce.model.StoreInfo;
import io.github.astroryan.commerce.model.UpdateCustomer;
import io.github.astroryan.commerce.model.UpdateProduct;
import io.github.astroryan.commerce.model.UpdateTracking;
import io.github.astroryan.commerce.model.UpdateVariant;
import io.github.astroryan.commerce.model.Variant;
import io.github.astroryan.commerce.model.WebhookSubscription;
import io.github.astroryan.commerce.model.WebhookTopic;
import io.github.astroryan.commerce.shoplineasia.ext.ShoplineAsiaCustomer;
import io.github.astroryan.commerce.shoplineasia.ext.ShoplineAsiaOrder;
import io.github.astroryan.commerce.shoplineasia.ext.ShoplineAsiaOrderLine;
import io.github.astroryan.commerce.shoplineasia.ext.ShoplineAsiaProduct;
import io.github.astroryan.commerce.shoplineasia.ext.ShoplineAsiaVariant;
import io.github.astroryan.commerce.shoplineasia.openapi.ShoplineAsiaOpenApi;
import io.github.astroryan.commerce.shoplineasia.storefront.admin.ShoplineAsiaStorefrontAdminApi;
import io.github.astroryan.commerce.testing.LocalServers;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.reactivestreams.Publisher;
import reactor.core.publisher.Flux;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Duration;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * What the contract kit does not ask of the SHOPLINE Asia adapter: its own mapping rules (the
 * product without variations, money without decimals, the sale price, text by language), what it
 * refuses before a request, and how it learns the default language of a store.
 */
@DisplayName("SHOPLINE Asia adapter")
class ShoplineAsiaAdapterTest {

    private static final StoreRef STORE = StoreRef.of(Platform.SHOPLINE_ASIA, "61c56e7e7f33e700430d76ce");
    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    private MockWebServer server;
    private CommerceRuntime runtime;
    private ShoplineAsia shoplineAsia;
    private CommerceClient client;

    @BeforeEach
    void start() throws IOException {
        server = LocalServers.mockWebServer();
        server.start();
        runtime = CommerceRuntime.builder().build();
        runtime.tokenStore().save(STORE, StoreToken.nonExpiring("token")).block();
        // The IP address: a connection to the host name of the mock server can take seconds
        shoplineAsia = ShoplineAsia.create(ShoplineAsiaApp.builder("sdk-test").build(), runtime,
            "http://127.0.0.1:" + server.getPort());
        client = shoplineAsia.adapter().client(STORE);
    }

    @AfterEach
    void stop() throws IOException {
        runtime.close();
        server.shutdown();
    }

    // --- the product without variations, money and text ---

    @Test
    @DisplayName("A product without variations shows itself as its one variant, with the product's ID")
    void aProductWithoutVariationsIsItsOwnVariant() {
        merchant("zh-hant", "TWD", "TW");
        answer("""
            {"id": "p1", "status": "active", "title_translations": {"zh-hant": "茶"}, "sku": "tea-1", "barcode": "471",
             "price": %s, "price_sale": %s, "cost": %s, "quantity": 12, "unlimited_quantity": false, "gtin": "83079472",
             "variant_options": [], "variations": []}""".formatted(twd(1000), twd(0), twd(609)));

        Product product = client.products().get("p1").block(TIMEOUT);

        assertThat(product.variants()).hasSize(1);
        Variant variant = product.variants().get(0);
        assertThat(variant.id()).isEqualTo("p1");
        assertThat(variant.productId()).isEqualTo("p1");
        assertThat(variant.sku()).isEqualTo("tea-1");
        assertThat(variant.barcode()).isEqualTo("471");
        assertThat(variant.price()).isEqualTo(Money.of("1000", "TWD"));
        assertThat(variant.compareAtPrice()).isNull();
        assertThat(variant.optionValues()).isEmpty();
        assertThat(variant.inventoryQuantity()).isEqualTo(12);
        assertThat(variant.extension(ShoplineAsiaVariant.class)).hasValueSatisfying(extension -> {
            assertThat(extension.cost()).isEqualByComparingTo("609");
            assertThat(extension.gtin()).isEqualTo("83079472");
        });
        assertThat(product.options()).isEmpty();
        assertThat(product.extension(ShoplineAsiaProduct.class).orElseThrow().syntheticVariant()).isTrue();
    }

    @Test
    @DisplayName("A product whose answer has no 'variations' field at all is read the same way")
    void anAbsentVariationsFieldIsNoVariations() {
        merchant("en", "HKD", "HK");
        answer("""
            {"id": "p1", "status": "draft", "title_translations": {"en": "Tea"}, "price": %s}""".formatted(hkd(1000, 10)));

        Product product = client.products().get("p1").block(TIMEOUT);

        assertThat(product.variants()).extracting(Variant::id).containsExactly("p1");
        assertThat(product.status()).isEqualTo(ProductStatus.DRAFT);
    }

    @Test
    @DisplayName("An amount is 'dollars', for a currency kept without decimals (TWD) and for one with them (HKD)")
    void anAmountIsReadFromDollars() {
        merchant("en", "TWD", "TW");
        // TWD: cents equal dollars. HKD: cents are a hundred times the dollars. The amount is dollars in both.
        answer("""
            {"items": [
              {"id": "twd", "title_translations": {"en": "a"}, "price": %s, "price_sale": %s, "variations": []},
              {"id": "hkd", "title_translations": {"en": "b"}, "price": %s, "price_sale": %s, "variations": []}]}"""
            .formatted(twd(1000), twd(0), hkd(1000, 10), hkd(0, 0)));

        List<Product> products = client.products().list(ProductQuery.builder().build()).block(TIMEOUT).items();

        assertThat(products.get(0).variants().get(0).price()).isEqualTo(Money.of("1000", "TWD"));
        assertThat(products.get(1).variants().get(0).price()).isEqualTo(Money.of("10", "HKD"));
    }

    @Test
    @DisplayName("The amounts of an order in a currency without decimals are not divided by a hundred")
    void theAmountsOfAnOrderAreDollars() {
        merchant("zh-hant", "TWD", "TW");
        answer("""
            {"id": "o1", "order_number": "20261109", "status": "completed", "currency_iso": "TWD",
             "order_payment": {"status": "refunding"}, "order_delivery": {"status": "arrived", "total": %s},
             "subtotal": %s, "total_tax_fee": %s, "total": %s,
             "delivery_address": {"country_code": "TW", "city": "台北市", "district": "松山區", "postcode": "105",
                                  "address_1": "光復北路11巷44號14樓", "recipient_name": "郭美玉", "layer1": "台北市"},
             "subtotal_items": [
               {"id": "l1", "item_type": "Product", "item_id": "p1", "item_variation_key": "", "sku": "tea-1",
                "title_translations": {"zh-hant": "茶", "en": "Tea"}, "quantity": 2, "item_price": %s, "total": %s},
               {"id": "l2", "item_type": "Gift", "item_id": "g1", "title_translations": {"zh-hant": "贈品"}, "quantity": 1,
                "item_price": %s, "total": %s}],
             "created_at": "2026-11-02T03:04:05.000+00:00", "updated_at": "2026-11-03T04:05:06.000Z"}"""
            .formatted(twd(60), twd(1000), twd(0), twd(1060), twd(500), twd(1000), twd(0), twd(0)));

        Order order = client.orders().get("o1").block(TIMEOUT);

        assertThat(order.total()).isEqualTo(Money.of("1060", "TWD"));
        assertThat(order.subtotal()).isEqualTo(Money.of("1000", "TWD"));
        assertThat(order.shippingTotal()).isEqualTo(Money.of("60", "TWD"));
        assertThat(order.status()).isEqualTo(OrderStatus.CLOSED);
        assertThat(order.paymentStatus()).as("refunding is still paid").isEqualTo(PaymentStatus.PAID);
        assertThat(order.fulfillmentStatus()).isEqualTo(FulfillmentStatus.FULFILLED);
        assertThat(order.createdAt()).isEqualTo("2026-11-02T03:04:05Z");
        assertThat(order.updatedAt()).isEqualTo("2026-11-03T04:05:06Z");
        assertThat(order.cancelledAt()).isNull();
        assertThat(order.shippingAddress().name()).isEqualTo("郭美玉");
        assertThat(order.shippingAddress().postalCode()).isEqualTo("105");
        ShoplineAsiaOrder extension = order.extension(ShoplineAsiaOrder.class).orElseThrow();
        assertThat(extension.rawStatus()).isEqualTo("completed");
        assertThat(extension.paymentStatus()).isEqualTo("refunding");
        assertThat(extension.deliveryStatus()).isEqualTo("arrived");
        assertThat(extension.district()).isEqualTo("松山區");
        assertThat(extension.layer1()).isEqualTo("台北市");
        // The line of a product without variations names the product as its variant; a gift has no variant
        assertThat(order.lines().get(0).variantId()).isEqualTo("p1");
        assertThat(order.lines().get(0).title()).isEqualTo("茶");
        assertThat(order.lines().get(0).unitPrice()).isEqualTo(Money.of("500", "TWD"));
        assertThat(order.lines().get(0).extension(ShoplineAsiaOrderLine.class).orElseThrow().titleTranslations())
            .containsEntry("en", "Tea");
        assertThat(order.lines().get(1).variantId()).isNull();
        assertThat(order.lines().get(1).extension(ShoplineAsiaOrderLine.class).orElseThrow().itemType()).isEqualTo("Gift");
    }

    @Test
    @DisplayName("A sale price above zero is the price, and the platform's price is the compare-at price; "
        + "with same_price the variations take the product's")
    void theSalePriceIsThePrice() {
        merchant("zh-hant", "TWD", "TW");
        answer("""
            {"id": "p1", "status": "hidden", "same_price": true, "price": %s, "price_sale": %s,
             "title_translations": {"zh-hant": "襯衫", "en": "Shirt"},
             "description_translations": {"zh-hant": "<p>亞麻</p>"}, "summary_translations": {"en": "Linen"},
             "brand": "ACME", "tags": ["a", "b"], "category_ids": ["c1"],
             "medias": [{"_id": "m1", "alt_translations": {"zh-hant": "正面"},
                         "images": {"original": {"url": "https://img.example/1.png", "width": 10, "height": 10}}}],
             "field_titles": [{"index": 0, "key": "color", "label": "Color", "name_translations": {"zh-hant": "顏色"}},
                              {"index": 1, "key": "size", "label": "Size", "name_translations": {"en": "Size"}}],
             "variant_options": [
               {"id": "red", "index": 0, "type": "color", "name_translations": {"zh-hant": "紅", "en": "Red"}},
               {"id": "m", "index": 1, "type": "size", "name_translations": {"zh-hant": "中"}},
               {"id": "green", "index": 0, "type": "color", "name_translations": {"zh-hant": "綠"}}],
             "variations": [
               {"id": "v1", "sku": "red-m", "price": %s, "price_sale": %s, "quantity": 3, "variant_option_ids": ["red", "m"]},
               {"id": "v2", "sku": "green-m", "price": %s, "price_sale": %s, "quantity": 0, "variant_option_ids": ["green", "m"]}]}"""
            .formatted(twd(1000), twd(689), twd(1200), twd(0), twd(1300), twd(0)));

        Product product = client.products().get("p1").block(TIMEOUT);

        assertThat(product.title()).isEqualTo("襯衫");
        assertThat(product.descriptionHtml()).isEqualTo("<p>亞麻</p>");
        assertThat(product.status()).as("hidden is not listed").isEqualTo(ProductStatus.DRAFT);
        assertThat(product.vendor()).isEqualTo("ACME");
        assertThat(product.tags()).containsExactly("a", "b");
        assertThat(product.images()).containsExactly(new Image("https://img.example/1.png", "正面"));
        assertThat(product.options()).containsExactly(new ProductOption("顏色", List.of("紅", "綠")),
            new ProductOption("Size", List.of("中")));
        assertThat(product.variants()).extracting(Variant::id).containsExactly("v1", "v2");
        assertThat(product.variants()).allSatisfy(variant -> {
            assertThat(variant.price()).isEqualTo(Money.of("689", "TWD"));
            assertThat(variant.compareAtPrice()).isEqualTo(Money.of("1000", "TWD"));
        });
        assertThat(product.variants().get(0).optionValues())
            .containsExactly(new OptionValue("顏色", "紅"), new OptionValue("Size", "中"));
        ShoplineAsiaProduct extension = product.extension(ShoplineAsiaProduct.class).orElseThrow();
        assertThat(extension.titleTranslations()).containsOnly(Map.entry("zh-hant", "襯衫"), Map.entry("en", "Shirt"));
        assertThat(extension.summaryTranslations()).containsEntry("en", "Linen");
        assertThat(extension.rawStatus()).isEqualTo("hidden");
        assertThat(extension.samePrice()).isTrue();
        assertThat(extension.syntheticVariant()).isFalse();
        assertThat(extension.categoryIds()).containsExactly("c1");
    }

    // --- the default language ---

    @Test
    @DisplayName("The default language is asked for once per store, also by a second client of the adapter")
    void theDefaultLanguageIsAskedForOnce() throws InterruptedException {
        merchant("en", "TWD", "TW");
        answer("{\"id\": \"p1\", \"title_translations\": {\"en\": \"Tea\", \"zh-hant\": \"茶\"}}");
        answer("{\"id\": \"p2\", \"title_translations\": {\"en\": \"Cup\"}}");

        assertThat(client.products().get("p1").block(TIMEOUT).title()).isEqualTo("Tea");
        assertThat(shoplineAsia.adapter().client(STORE).products().get("p2").block(TIMEOUT).title()).isEqualTo("Cup");

        assertThat(sent().getPath()).isEqualTo("/v1/merchants/" + STORE.storeId());
        assertThat(sent().getPath()).isEqualTo("/v1/products/p1");
        assertThat(sent().getPath()).isEqualTo("/v1/products/p2");
        assertThat(server.getRequestCount()).isEqualTo(3);
    }

    @Test
    @DisplayName("A failed request for the default language is not kept: the next operation asks again")
    void aFailedLookupIsNotKept() {
        server.enqueue(new MockResponse().setResponseCode(403).setBody("{\"error\": \"no\", \"code\": \"AccessForbiddenError\"}"));
        merchant("en", "TWD", "TW");
        answer("{\"id\": \"p1\", \"title_translations\": {\"en\": \"Tea\"}}");

        assertThat(failure(() -> client.products().get("p1"))).isInstanceOf(CommerceException.class)
            .extracting(failure -> ((CommerceException) failure).kind()).isEqualTo(ErrorKind.PERMISSION);
        assertThat(client.products().get("p1").block(TIMEOUT).title()).isEqualTo("Tea");
        assertThat(server.getRequestCount()).isEqualTo(3);
    }

    @Test
    @DisplayName("Operations without text ask for no default language: customers, inventory, locations, webhooks")
    void operationsWithoutTextNeedNoLookup() throws InterruptedException {
        answer("{\"id\": \"c1\", \"name\": \"王小明\", \"phones\": [\"02-27423586\", \"0910123456\"], \"phone_country_code\": \"886\"}");
        answer("{\"id\": \"v1\", \"sku\": \"red-m\", \"quantity\": 8, \"updated_at\": \"2026-12-09T03:00:00.000+00:00\", \"product_id\": \"p1\"}");

        assertThat(client.customers().get("c1").block(TIMEOUT).phone()).isEqualTo("0910123456");
        assertThat(client.inventory().adjust("p1", "v1", AdjustInventory.builder().delta(3).build()).block(TIMEOUT).available())
            .isEqualTo(8);

        assertThat(sent().getPath()).isEqualTo("/v1/customers/c1");
        RecordedRequest adjust = sent();
        assertThat(adjust.getMethod() + " " + adjust.getPath()).isEqualTo("PUT /v1/products/p1/variations/v1/update_quantity");
        assertThat(body(adjust)).isEqualTo(json("{\"quantity\": 3, \"replace\": false}"));
    }

    // --- writes ---

    @Test
    @DisplayName("Create sends the tags as one string, both prices for a compare-at price, and every language of the extension")
    void createWritesThePlatformsForm() throws InterruptedException {
        merchant("zh-hant", "TWD", "TW");
        answer("{\"id\": \"p1\", \"title_translations\": {\"zh-hant\": \"襯衫\"}, \"variations\": []}");

        client.products().create(CreateProduct.builder().title("襯衫").descriptionHtml("<p>亞麻</p>").status(ProductStatus.DRAFT)
            .vendor("ACME").tags(List.of("linen", "summer")).images(List.of(new Image("https://img.example/1.png", null)))
            .variant(CreateVariant.builder().sku("shirt-1").price(Money.of("689", "TWD")).compareAtPrice(Money.of("1000", "TWD"))
                .extension(ShoplineAsiaVariant.builder().cost(new BigDecimal("300")).gtin("83079472").build()).build())
            .extension(ShoplineAsiaProduct.builder().titleTranslations(Map.of("en", "Shirt"))
                .summaryTranslations(Map.of("en", "Linen")).categoryIds(List.of("c1")).unlimitedQuantity(true).build())
            .build()).block(TIMEOUT);

        sent();
        RecordedRequest create = sent();
        assertThat(create.getMethod() + " " + create.getPath()).isEqualTo("POST /v1/products");
        assertThat(body(create)).isEqualTo(json("""
            {"product": {"title_translations": {"en": "Shirt", "zh-hant": "襯衫"},
                         "description_translations": {"zh-hant": "<p>亞麻</p>"}, "summary_translations": {"en": "Linen"},
                         "status": "draft", "brand": "ACME", "tags": "linen,summer", "images": ["https://img.example/1.png"],
                         "sku": "shirt-1", "price": 1000, "price_sale": 689, "cost": 300, "gtin": "83079472",
                         "category_ids": ["c1"], "unlimited_quantity": true}}"""));
    }

    @Test
    @DisplayName("An update with an empty tag list sends an empty string, and no field that is not set")
    void updateSendsOnlyWhatIsSet() throws InterruptedException {
        merchant("zh-hant", "TWD", "TW");
        answer("{\"id\": \"p1\", \"title_translations\": {\"zh-hant\": \"襯衫\"}, \"variations\": []}");

        client.products().update("p1", UpdateProduct.builder().tags(List.of()).status(ProductStatus.ACTIVE).build()).block(TIMEOUT);

        sent();
        assertThat(body(sent())).isEqualTo(json("{\"tags\": \"\", \"status\": \"active\"}"));
    }

    @Test
    @DisplayName("Updating a variation is one write and one read of the product, which has the option values")
    void updatingAVariationReadsTheProduct() throws InterruptedException {
        merchant("zh-hant", "TWD", "TW");
        answer("{\"id\": \"v1\", \"sku\": \"red-m2\"}");
        answer("""
            {"id": "p1", "field_titles": [{"index": 0, "key": "color", "label": "Color"}],
             "variant_options": [{"id": "red", "index": 0, "type": "color", "name_translations": {"zh-hant": "紅"}}],
             "variations": [{"id": "v1", "sku": "red-m2", "price": %s, "price_sale": %s, "variant_option_ids": ["red"]}]}"""
            .formatted(twd(1200), twd(900)));

        Variant updated = client.variants().update("p1", "v1", UpdateVariant.builder().sku("red-m2")
            .price(Money.of("900", "TWD")).compareAtPrice(Money.of("1200", "TWD")).build()).block(TIMEOUT);

        assertThat(updated.optionValues()).containsExactly(new OptionValue("Color", "紅"));
        assertThat(updated.price()).isEqualTo(Money.of("900", "TWD"));
        sent();
        RecordedRequest write = sent();
        assertThat(write.getMethod() + " " + write.getPath()).isEqualTo("PUT /v1/products/p1/variations/v1");
        assertThat(body(write)).isEqualTo(json("{\"sku\": \"red-m2\", \"price\": 1200, \"price_sale\": 900}"));
        assertThat(sent().getPath()).isEqualTo("/v1/products/p1");
    }

    /** The product after a variation "L" was added to its variations "S" and "M", with the labels the platform shows. */
    private static String productWithThreeVariations(String labelOfNew, String skuOfNew) {
        return """
            {"id": "p1", "field_titles": [{"index": 0, "key": "size", "label": "Size"}],
             "variant_options": [
               {"id": "s", "index": 0, "type": "size", "name_translations": {"zh-hant": "S"}},
               {"id": "m", "index": 0, "type": "size", "name_translations": {"zh-hant": "M"}},
               {"id": "l", "index": 0, "type": "size", "name_translations": {"zh-hant": "%s"}}],
             "variations": [
               {"id": "v-s", "sku": "shirt-s", "price": %s, "variant_option_ids": ["s"]},
               {"id": "v-l", "sku": "%s", "price": %s, "variant_option_ids": ["l"]},
               {"id": "v-m", "sku": "shirt-m", "price": %s, "variant_option_ids": ["m"]}]}"""
            .formatted(labelOfNew, twd(900), skuOfNew, twd(900), twd(900));
    }

    // Corrected by the re-review of 2026-12-10: this test held that a variation whose option value is not the
    // one that was sent is still the new one when it alone has the request's SKU. The options and the SKU are
    // two identifiers, and when they do not agree the variation is not identified
    @Test
    @DisplayName("A created variation is the one with the request's options and its SKU together, never just the last or the one with the SKU")
    void aCreatedVariationIsIdentifiedByItsOptionsAndItsSkuTogether() {
        CreateVariant large = CreateVariant.builder().sku("shirt-l").price(Money.of("900", "TWD"))
            .optionValues(List.of(new OptionValue("Size", "L"))).build();
        merchant("zh-hant", "TWD", "TW");
        // The new variation is not the last one of the answer
        answer(productWithThreeVariations("L", "shirt-l"));
        // The platform shows another value than was sent: the SKU alone does not name the variation
        answer(productWithThreeVariations("大", "shirt-l"));
        // The options name a variation that has another SKU than was sent
        answer(productWithThreeVariations("L", "shirt-xl"));

        assertThat(client.variants().create("p1", large).block(TIMEOUT).id()).isEqualTo("v-l");
        for (int i = 0; i < 2; i++) {
            assertThat(failure(() -> client.variants().create("p1", large))).isInstanceOfSatisfying(CommerceException.class, partial -> {
                assertThat(partial.kind()).isEqualTo(ErrorKind.PARTIAL_WRITE);
                assertThat(partial.resourceId()).isEqualTo("p1");
            });
        }
        // Without a SKU in the request the options alone identify it
        answer(productWithThreeVariations("L", "whatever-the-platform-gave"));
        assertThat(client.variants().create("p1", CreateVariant.builder().price(Money.of("900", "TWD"))
            .optionValues(List.of(new OptionValue("Size", "L"))).build()).block(TIMEOUT).id()).isEqualTo("v-l");
    }

    /** Two variations with the same two display values on opposite dimensions; the option IDs of each in the order given. */
    private static String productWithMirroredVariations(String optionIdsOfOld, String optionIdsOfNew, String skuOfOld, String skuOfNew) {
        return """
            {"id": "p1", "field_titles": [{"index": 0, "key": "color", "label": "Outside"}, {"index": 1, "key": "custom_1", "label": "Inside"}],
             "variant_options": [
               {"id": "out-red", "index": 0, "type": "color", "name_translations": {"zh-hant": "Red"}},
               {"id": "out-blue", "index": 0, "type": "color", "name_translations": {"zh-hant": "Blue"}},
               {"id": "in-red", "index": 1, "type": "custom_1", "name_translations": {"zh-hant": "Red"}},
               {"id": "in-blue", "index": 1, "type": "custom_1", "name_translations": {"zh-hant": "Blue"}}],
             "variations": [
               {"id": "v-old", "sku": "%s", "price": %s, "variant_option_ids": [%s]},
               {"id": "v-new", "sku": "%s", "price": %s, "variant_option_ids": [%s]}]}"""
            .formatted(skuOfOld, twd(900), optionIdsOfOld, skuOfNew, twd(900), optionIdsOfNew);
    }

    // Re-review of 2026-12-10: the display values were compared without their dimension, so the older variation
    // "Red outside, Blue inside" was reported as the new "Blue outside, Red inside" when the platform listed
    // its option IDs in the order of the request's values
    @Test
    @DisplayName("A created variation is told from one with the same values on the opposite options")
    void aCreatedVariationIsToldFromOneWithTheSameValuesOnTheOtherDimensions() throws InterruptedException {
        // New: Blue outside (color), Red inside (custom_1). Old: Red outside, Blue inside
        CreateVariant blueOutside = CreateVariant.builder().sku("jacket-blue-red").price(Money.of("900", "TWD"))
            .optionValues(List.of(new OptionValue("Color", "Blue"), new OptionValue("Inside", "Red"))).build();
        merchant("zh-hant", "TWD", "TW");
        // The old variation's option IDs arrive in the order of the request's values, the new one's reversed
        answer(productWithMirroredVariations("\"in-blue\", \"out-red\"", "\"in-red\", \"out-blue\"", "jacket-red-blue", "jacket-blue-red"));
        // The same without a SKU in the request and with the IDs in the platform's own order
        answer(productWithMirroredVariations("\"out-red\", \"in-blue\"", "\"out-blue\", \"in-red\"", "jacket-red-blue", "other"));

        Variant created = client.variants().create("p1", blueOutside).block(TIMEOUT);
        assertThat(created.id()).isEqualTo("v-new");
        assertThat(created.optionValues()).containsExactlyInAnyOrder(new OptionValue("Outside", "Blue"), new OptionValue("Inside", "Red"));
        assertThat(client.variants().create("p1", CreateVariant.builder().price(Money.of("900", "TWD"))
            .optionValues(blueOutside.optionValues()).build()).block(TIMEOUT).id()).isEqualTo("v-new");

        // What was sent names the dimensions by the platform's types
        sent();
        assertThat(body(sent()).path("variant_options"))
            .isEqualTo(json("[{\"type\":\"color\",\"name_translations\":{\"zh-hant\":\"Blue\"}},"
                + "{\"type\":\"custom_1\",\"name_translations\":{\"zh-hant\":\"Red\"}}]"));
    }

    @Test
    @DisplayName("A created variation whose options and SKU name two different variations is a partial write with the product's ID")
    void aConflictOfOptionsAndSkuIsAPartialWrite() {
        CreateVariant blueOutside = CreateVariant.builder().sku("jacket-blue-red").price(Money.of("900", "TWD"))
            .optionValues(List.of(new OptionValue("Color", "Blue"), new OptionValue("Inside", "Red"))).build();
        merchant("zh-hant", "TWD", "TW");
        // The options name v-new, the SKU that was sent is on v-old
        answer(productWithMirroredVariations("\"out-red\", \"in-blue\"", "\"out-blue\", \"in-red\"", "jacket-blue-red", "jacket-red-blue"));
        // Both variations have the options that were sent (the platform listed one option twice): none is chosen
        answer(productWithMirroredVariations("\"out-blue\", \"in-red\"", "\"out-blue\", \"in-red\"", "jacket-blue-red", "jacket-blue-red"));
        // A variation with an option the product does not list cannot be read, so it is not the one
        answer(productWithMirroredVariations("\"out-red\", \"in-blue\"", "\"out-blue\", \"gone\"", "x", "jacket-blue-red"));
        // One more dimension than was sent is another variation
        answer(productWithMirroredVariations("\"out-red\", \"in-blue\"", "\"out-blue\"", "x", "jacket-blue-red"));

        for (int i = 0; i < 4; i++) {
            Throwable failure = failure(() -> client.variants().create("p1", blueOutside));
            assertThat(failure).as("answer %d", i).isInstanceOfSatisfying(CommerceException.class, partial -> {
                assertThat(partial.kind()).isEqualTo(ErrorKind.PARTIAL_WRITE);
                assertThat(partial.resourceId()).isEqualTo("p1");
                assertThat(partial.store()).isEqualTo(STORE);
            });
            assertThat(failure).hasMessageContaining("was created on product p1").hasMessageContaining("Its ID is unknown");
        }
        assertThat(server.getRequestCount()).isEqualTo(5);
    }

    @Test
    @DisplayName("A created variation that cannot be told from the others fails with the product's ID instead of naming another variation")
    void aCreatedVariationThatCannotBeIdentifiedIsAPartialWrite() {
        merchant("zh-hant", "TWD", "TW");
        // Translated values and no SKU to go by; then translated values and a SKU that two variations share
        answer(productWithThreeVariations("大", "shirt-l"));
        answer(productWithThreeVariations("大", "shirt-m"));
        CreateVariant withoutSku = CreateVariant.builder().price(Money.of("900", "TWD"))
            .optionValues(List.of(new OptionValue("Size", "L"))).build();
        CreateVariant sharedSku = CreateVariant.builder().sku("shirt-m").price(Money.of("900", "TWD"))
            .optionValues(List.of(new OptionValue("Size", "L"))).build();

        for (CreateVariant request : List.of(withoutSku, sharedSku)) {
            Throwable failure = failure(() -> client.variants().create("p1", request));

            assertThat(failure).isInstanceOfSatisfying(CommerceException.class, partial -> {
                assertThat(partial.kind()).isEqualTo(ErrorKind.PARTIAL_WRITE);
                assertThat(partial.resourceId()).isEqualTo("p1");
                assertThat(partial.store()).isEqualTo(STORE);
            });
            assertThat(failure).hasMessageContaining("was created on product p1").hasMessageContaining("Its ID is unknown");
        }
        // One read of the merchant and one write per call: nothing was sent again
        assertThat(server.getRequestCount()).isEqualTo(3);
    }

    @Test
    @DisplayName("The prices of a product without variations are written with Update Product Price")
    void thePricesOfAProductWithoutVariations() throws InterruptedException {
        merchant("zh-hant", "TWD", "TW");
        answer("{\"id\": \"p1\", \"sku\": \"tea-1\", \"price\": %s, \"price_sale\": %s, \"variations\": []}"
            .formatted(twd(1100), twd(0)));

        Variant updated = client.variants().update("p1", "p1",
            UpdateVariant.builder().price(Money.of("1100", "TWD")).build()).block(TIMEOUT);

        assertThat(updated.id()).isEqualTo("p1");
        assertThat(updated.price()).isEqualTo(Money.of("1100", "TWD"));
        sent();
        RecordedRequest write = sent();
        assertThat(write.getMethod() + " " + write.getPath()).isEqualTo("PUT /v1/products/p1/update_price");
        assertThat(body(write)).isEqualTo(json("{\"price\": 1100}"));
    }

    @Test
    @DisplayName("Shipping without tracking data is one request and reads no default language")
    void shippingWithoutTrackingIsOneRequest() throws InterruptedException {
        answer("{\"order_id\": \"o1\", \"status\": \"shipped\", \"updated_at\": \"2026-12-09T03:00:05.524+00:00\"}");

        Fulfillment created = client.fulfillments().create("o1", CreateFulfillment.builder().notifyCustomer(true).build())
            .block(TIMEOUT);

        assertThat(created.id()).isEqualTo("o1");
        assertThat(created.status()).isEqualTo(FulfillmentStatus.FULFILLED);
        assertThat(created.createdAt()).isEqualTo("2026-12-09T03:00:05.524Z");
        RecordedRequest ship = sent();
        assertThat(ship.getMethod() + " " + ship.getPath()).isEqualTo("PATCH /v1/orders/o1/order_delivery_status");
        assertThat(body(ship)).isEqualTo(json("{\"status\": \"shipped\", \"mail_notify\": true}"));
        assertThat(server.getRequestCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("An order whose delivery is pending has no fulfillment")
    void aPendingDeliveryIsNoFulfillment() {
        merchant("zh-hant", "TWD", "TW");
        answer("{\"id\": \"o1\", \"status\": \"confirmed\", \"order_delivery\": {\"status\": \"pending\"}}");

        assertThat(client.fulfillments().list("o1").collectList().block(TIMEOUT)).isEmpty();
    }

    // --- refused before any request ---

    @Test
    @DisplayName("A request the platform cannot take is refused with a validation error before anything is sent")
    void invalidRequestsSendNothing() {
        CreateVariant priced = CreateVariant.builder().price(Money.of("10", "TWD")).build();
        Map<String, Supplier<Publisher<?>>> calls = Map.ofEntries(
            Map.entry("title", () -> client.products().create(CreateProduct.builder().variant(priced).build())),
            Map.entry("variants", () -> client.products().create(CreateProduct.builder().title("t").build())),
            Map.entry("handle", () -> client.products().create(CreateProduct.builder().title("t").handle("h").variant(priced).build())),
            Map.entry("status", () -> client.products().update("p1", UpdateProduct.builder().status(ProductStatus.ARCHIVED).build())),
            Map.entry("tags", () -> client.products().update("p1", UpdateProduct.builder().tags(List.of("a,b")).build())),
            Map.entry("ShoplineAsiaProduct.titleTranslations", () -> client.products().update("p1", UpdateProduct.builder()
                .extension(ShoplineAsiaProduct.builder().titleTranslations(Map.of("ko", "차")).build()).build())),
            Map.entry("variants[0].barcode", () -> client.products().create(CreateProduct.builder().title("t")
                .variant(CreateVariant.builder().price(Money.of("10", "TWD")).barcode("471").build()).build())),
            Map.entry("optionValues", () -> client.variants().create("p1", priced)),
            Map.entry("barcode", () -> client.variants().update("p1", "v1", UpdateVariant.builder().barcode("471").build())),
            Map.entry("price", () -> client.variants().update("p1", "p1",
                UpdateVariant.builder().sku("s").price(Money.of("10", "TWD")).build())),
            Map.entry("variantId", () -> client.variants().delete("p1", "p1")),
            Map.entry("locationId", () -> client.inventory().set("p1", "v1",
                SetInventory.builder().locationId("5ee819deab591e00169a4618").quantity(1).build())),
            Map.entry("quantity", () -> client.inventory().set("p1", "v1", SetInventory.builder().build())),
            Map.entry("restock", () -> client.orders().cancel("o1", CancelOrder.builder().restock(false).build())),
            Map.entry("notifyCustomer", () -> client.fulfillments().updateTracking("o1", "o1",
                UpdateTracking.builder().trackingNumber("1").notifyCustomer(true).build())),
            Map.entry("ShoplineAsiaCustomer.phoneCountryCode", () -> client.customers().update("c1",
                UpdateCustomer.builder().phone("0910123456").build())),
            Map.entry("defaultAddress", () -> client.customers().update("c1",
                UpdateCustomer.builder().defaultAddress(Address.builder().city("台北市").build()).build())),
            Map.entry("topic", () -> client.webhooks().subscribe(WebhookTopic.UNKNOWN, URI.create("https://app.example/hook"))));

        calls.forEach((field, call) -> assertThat(failure(call)).as(field).isInstanceOf(ValidationException.class)
            .satisfies(failure -> assertThat(((ValidationException) failure).fieldErrors()).as(field)
                .anyMatch(error -> error.field().equals(field))));
        assertThat(server.getRequestCount()).isZero();
    }

    /**
     * Replaces {@code restrictedCasesSendNothing}, which asserted {@code UnsupportedCapabilityException} for the same
     * three calls: since the owner's decision 4 of 2026-12-09 that type is for a whole operation or a filter only.
     */
    @Test
    @DisplayName("The restricted case of a limited capability is a validation error with its field, and nothing is sent")
    void restrictedCasesAreValidationErrorsWithTheirFieldAndSendNothing() {
        CreateVariant priced = CreateVariant.builder().price(Money.of("10", "TWD")).build();
        Map<String, Supplier<Publisher<?>>> calls = Map.of(
            "options", () -> client.products().create(CreateProduct.builder().title("t")
                .options(List.of(new ProductOption("Color", List.of("Red")))).variant(priced).build()),
            "variants", () -> client.products().create(CreateProduct.builder().title("t").variant(priced).variant(priced).build()),
            "variants[0].optionValues", () -> client.products().create(CreateProduct.builder().title("t")
                .variant(CreateVariant.builder().price(Money.of("10", "TWD"))
                    .optionValues(List.of(new OptionValue("Color", "Red"))).build()).build()),
            "lines", () -> client.fulfillments().create("o1",
                CreateFulfillment.builder().lines(List.of(new FulfillmentLine("l1", 1))).build()),
            "topic", () -> client.webhooks().subscribe(WebhookTopic.ORDER_FULFILLED,
                URI.create("https://app.example/hook")));

        calls.forEach((field, call) -> assertThat(failure(call)).as(field)
            .isInstanceOf(ValidationException.class).isNotInstanceOf(UnsupportedCapabilityException.class)
            .satisfies(failure -> assertThat(((ValidationException) failure).fieldErrors()).extracting(FieldError::field)
                .containsExactly(field)));
        for (WebhookTopic topic : List.of(WebhookTopic.INVENTORY_UPDATED, WebhookTopic.APP_UNINSTALLED)) {
            assertThat(failure(() -> client.webhooks().subscribe(topic, URI.create("https://app.example/hook"))))
                .as("%s", topic).isInstanceOf(ValidationException.class);
        }
        assertThat(client.capabilities().supports(Capability.PRODUCT_CREATE)).isTrue();
        assertThat(server.getRequestCount()).isZero();
    }

    @Test
    @DisplayName("A fulfillment ID that is not the order's ID is no fulfillment of the order")
    void theFulfillmentIdIsTheOrderId() {
        Throwable failure = failure(() -> client.fulfillments().updateTracking("o1", "f1",
            UpdateTracking.builder().trackingNumber("1").build()));

        assertThat(failure).isInstanceOf(CommerceException.class);
        assertThat(((CommerceException) failure).kind()).isEqualTo(ErrorKind.NOT_FOUND);
        assertThat(server.getRequestCount()).isZero();
    }

    @Test
    @DisplayName("An amount in another currency than the store's is refused, after the store's currency is known")
    void anAmountInAnotherCurrencyIsRefused() {
        merchant("zh-hant", "TWD", "TW");

        Throwable failure = failure(() -> client.variants().update("p1", "v1",
            UpdateVariant.builder().price(Money.of("10", "HKD")).build()));

        assertThat(failure).isInstanceOf(ValidationException.class).hasMessageContaining("TWD");
        assertThat(server.getRequestCount()).as("only the lookup of the store's facts").isEqualTo(1);
    }

    /**
     * Replaces {@code aFullPageOfWebhooksFails}, which asserted a failure of kind UNSUPPORTED for a full page: since
     * the owner's decision 13 of 2026-12-09 the webhook list pages by {@code page} and reads on.
     */
    @Test
    @DisplayName("A full page of webhooks is followed by the next page, by page number, until a page is not full")
    void aFullPageOfWebhooksIsFollowedByTheNextPage() throws Exception {
        StringBuilder items = new StringBuilder();
        for (int i = 0; i < 50; i++) {
            items.append(i == 0 ? "" : ",").append("{\"id\": \"w").append(i)
                .append("\", \"address\": \"https://app.example/hook\", \"status\": \"active\", \"topics\": [\"order/create\"]}");
        }
        answer("{\"items\": [" + items + "]}");
        answer("{\"items\": [{\"id\": \"w50\", \"address\": \"https://app.example/hook\", \"status\": \"active\", "
            + "\"topics\": [\"order/create\", \"order/update\"]}, {\"id\": \"w51\", \"status\": \"removed\", \"topics\": [\"order/create\"]}]}");

        List<WebhookSubscription> all = client.webhooks().list().collectList().block(TIMEOUT);

        assertThat(all).hasSize(52);
        assertThat(all).extracting(WebhookSubscription::id).startsWith("w0").endsWith("w50", "w50").doesNotContain("w51");
        assertThat(sent().getPath()).isEqualTo("/v1/webhooks?per_page=50&page=1");
        assertThat(sent().getPath()).isEqualTo("/v1/webhooks?per_page=50&page=2");
        assertThat(server.getRequestCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("A cancellation refunds and mails, and a new customer gets the welcome message, only when asked for")
    void nothingMovesMoneyOrWritesToTheCustomerUnlessAsked() throws Exception {
        merchant("zh-hant", "TWD", "TW");
        String order = "{\"id\": \"o1\", \"status\": \"cancelled\", \"order_delivery\": {\"status\": \"pending\"}}";
        answer("{}");
        answer(order);
        answer("{}");
        answer(order);
        answer("{\"id\": \"c1\", \"name\": \"A\"}");
        answer("{\"id\": \"c2\", \"name\": \"B\"}");

        client.orders().cancel("o1", CancelOrder.builder().build()).block(TIMEOUT);
        client.orders().cancel("o1", CancelOrder.builder().refund(true).notifyCustomer(true).build()).block(TIMEOUT);
        client.customers().create(CreateCustomer.builder().email("a@example.com").fullName("A").build()).block(TIMEOUT);
        client.customers().create(CreateCustomer.builder().email("b@example.com").fullName("B")
            .extension(ShoplineAsiaCustomer.builder().sendWelcome(true).build()).build()).block(TIMEOUT);

        sent();
        assertThat(body(sent())).isEqualTo(json("{\"refund_order\": false, \"mail_notify\": false}"));
        sent();
        assertThat(body(sent())).isEqualTo(json("{\"refund_order\": true, \"mail_notify\": true}"));
        sent();
        assertThat(body(sent()).path("send_notification").asBoolean(true)).isFalse();
        assertThat(body(sent()).path("send_notification").asBoolean(false)).isTrue();
    }

    @Test
    @DisplayName("A list that ignores previous_id and answers with the same page again fails instead of never ending")
    void anIgnoredCursorEndsTheList() {
        merchant("en", "TWD", "TW");
        String firstPage = "{\"items\": [{\"id\": \"p3\", \"variations\": []}, {\"id\": \"p2\", \"variations\": []}]}";
        answer(firstPage);
        answer(firstPage);

        Throwable failure = failure(() -> client.products().listAll(ProductQuery.builder().pageSize(2).build()));

        assertThat(failure).isInstanceOf(CommerceException.class).hasMessageContaining("previous_id=p2");
        assertThat(((CommerceException) failure).kind()).isEqualTo(ErrorKind.UNSUPPORTED);
        assertThat(server.getRequestCount()).isEqualTo(3);
    }

    // --- the store, the table, registration ---

    @Test
    @DisplayName("Store information: the language as a BCP 47 tag, the handle's host without a custom domain, "
        + "and no time zone unless the application configured one")
    void storeInformation() {
        String merchant = """
            {"id": "61c56e7e7f33e700430d76ce", "name": "vicky's store 志龍", "handle": "vickyvickyvicky",
             "base_country_code": "HK", "base_currency_code": "HKD", "default_language_code": "zh-hant"}""";
        answer(merchant);
        answer(merchant);

        StoreInfo info = client.storeInfo().get().block(TIMEOUT);
        StoreInfo configured = ShoplineAsia.create(ShoplineAsiaApp.builder("sdk-test").timeZone(ZoneId.of("Asia/Tokyo")).build(),
            runtime, "http://127.0.0.1:" + server.getPort()).adapter().client(STORE).storeInfo().get().block(TIMEOUT);

        // Before the owner's decision 11 of 2026-12-09 this was Asia/Hong_Kong, guessed from the country, and UTC
        // for a country with several zones: the platform names no zone, so the unified value is null
        assertThat(info).isEqualTo(new StoreInfo("vicky's store 志龍", "vickyvickyvicky.shoplineapp.com", "HKD", null, "zh-Hant"));
        assertThat(configured.timeZone()).isEqualTo(ZoneId.of("Asia/Tokyo"));
    }

    @Test
    @DisplayName("Status values outside the documented lists read as UNKNOWN")
    void unknownStatusValues() {
        assertThat(ShoplineAsiaStatuses.product("scheduled")).isEqualTo(ProductStatus.UNKNOWN);
        assertThat(ShoplineAsiaStatuses.product(null)).isEqualTo(ProductStatus.UNKNOWN);
        assertThat(ShoplineAsiaStatuses.order("temp")).isEqualTo(OrderStatus.OPEN);
        assertThat(ShoplineAsiaStatuses.order("removed")).isEqualTo(OrderStatus.CANCELLED);
        assertThat(ShoplineAsiaStatuses.order("merged")).isEqualTo(OrderStatus.UNKNOWN);
        assertThat(ShoplineAsiaStatuses.payment("partially_refunded")).isEqualTo(PaymentStatus.PARTIALLY_REFUNDED);
        assertThat(ShoplineAsiaStatuses.payment("expired")).isEqualTo(PaymentStatus.VOIDED);
        assertThat(ShoplineAsiaStatuses.payment(null)).isEqualTo(PaymentStatus.UNKNOWN);
        assertThat(ShoplineAsiaStatuses.orderFulfillment("returned")).isEqualTo(FulfillmentStatus.FULFILLED);
        assertThat(ShoplineAsiaStatuses.fulfillment("returned")).isEqualTo(FulfillmentStatus.UNKNOWN);
        assertThat(ShoplineAsiaStatuses.ordersToSearch(OrderStatus.OPEN)).containsExactly("pending", "confirmed");
    }

    @Test
    @DisplayName("A status the generated enum does not know reads as UNKNOWN and stays as the platform wrote it in the extension")
    void anUnknownStatusKeepsItsRawValueInTheExtension() {
        merchant("zh-hant", "TWD", "TW");
        answer("""
            {"id": "o1", "status": "under_review", "currency_iso": "TWD",
             "order_payment": {"status": "charged_back"},
             "order_delivery": {"status": "lost_in_transit", "delivery_status": "in_orbit"}}""");

        Order order = client.orders().get("o1").block(TIMEOUT);

        assertThat(order.status()).isEqualTo(OrderStatus.UNKNOWN);
        assertThat(order.paymentStatus()).isEqualTo(PaymentStatus.UNKNOWN);
        ShoplineAsiaOrder extension = order.extension(ShoplineAsiaOrder.class).orElseThrow();
        // Before the review these three were null: the generated enum had lost what the platform sent
        assertThat(extension.rawStatus()).isEqualTo("under_review");
        assertThat(extension.paymentStatus()).isEqualTo("charged_back");
        assertThat(extension.deliveryStatus()).isEqualTo("lost_in_transit");
    }

    @Test
    @DisplayName("The adapter registers with Commerce, and the unified client gives the native clients of the store")
    void registersWithCommerce() {
        Commerce commerce = Commerce.of(shoplineAsia.adapter());

        CommerceClient unified = commerce.client(STORE);

        assertThat(commerce.platforms()).containsExactly(Platform.SHOPLINE_ASIA);
        assertThat(unified.store()).isEqualTo(STORE);
        assertThat(unified.unwrap(ShoplineAsiaOpenApi.class)).isNotNull();
        assertThat(unified.unwrap(ShoplineAsiaStorefrontAdminApi.class)).isNotNull();
        assertThatThrownBy(() -> unified.unwrap(String.class)).isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining(ShoplineAsiaOpenApi.class.getName());
        assertThatThrownBy(() -> shoplineAsia.adapter().client(StoreRef.of(Platform.SHOPLINE_GLOBAL, "acme.myshopline.com")))
            .isInstanceOf(IllegalArgumentException.class);
        assertThat(server.getRequestCount()).isZero();
    }

    @Test
    @DisplayName("A product with its extensions survives the SDK's JSON form")
    void extensionsSurviveTheJsonForm() throws IOException {
        merchant("zh-hant", "TWD", "TW");
        answer("""
            {"id": "p1", "status": "active", "same_price": false, "price": %s, "price_sale": %s, "cost": %s,
             "title_translations": {"zh-hant": "茶", "en": "Tea"}, "category_ids": ["c1"], "variations": []}"""
            .formatted(twd(1000), twd(689), twd(609)));
        Product product = client.products().get("p1").block(TIMEOUT);

        String written = runtime.mapper().writeValueAsString(product);
        Product read = runtime.mapper().readValue(written, Product.class);

        assertThat(runtime.mapper().readTree(written).path("extensions").path("shopline-asia").path("titleTranslations")
            .path("en").asText()).isEqualTo("Tea");
        assertThat(read.extension(ShoplineAsiaProduct.class)).isEqualTo(product.extension(ShoplineAsiaProduct.class));
        assertThat(read.variants().get(0).extension(ShoplineAsiaVariant.class).orElseThrow().priceSale())
            .isEqualByComparingTo("689");
    }

    // --- helpers ---

    private void answer(String json) {
        server.enqueue(new MockResponse().setHeader("Content-Type", "application/json").setBody(json));
    }

    private void merchant(String language, String currency, String country) {
        answer("{\"id\": \"%s\", \"name\": \"store\", \"handle\": \"store\", \"base_country_code\": \"%s\", "
            .formatted(STORE.storeId(), country)
            + "\"base_currency_code\": \"%s\", \"default_language_code\": \"%s\"}".formatted(currency, language));
    }

    /** TWD as the documentation shows it: cents are not multiplied. */
    private static String twd(int amount) {
        return "{\"cents\": %d, \"currency_symbol\": \"NT$\", \"currency_iso\": \"TWD\", \"label\": \"NT$%d\", \"dollars\": %d}"
            .formatted(amount, amount, amount);
    }

    private static String hkd(int cents, int dollars) {
        return "{\"cents\": %d, \"currency_symbol\": \"HK$\", \"currency_iso\": \"HKD\", \"label\": \"HK$%d.00\", \"dollars\": %d}"
            .formatted(cents, dollars, dollars);
    }

    private RecordedRequest sent() throws InterruptedException {
        RecordedRequest request = server.takeRequest(5, TimeUnit.SECONDS);
        assertThat(request).as("a request was sent").isNotNull();
        return request;
    }

    private JsonNode body(RecordedRequest request) {
        return json(request.getBody().clone().readUtf8());
    }

    private JsonNode json(String text) {
        try {
            return runtime.mapper().readTree(text);
        } catch (IOException e) {
            throw new AssertionError(text, e);
        }
    }

    private static Throwable failure(Supplier<? extends Publisher<?>> call) {
        try {
            Flux.from(call.get()).blockLast(TIMEOUT);
        } catch (RuntimeException e) {
            return reactor.core.Exceptions.unwrap(e);
        }
        throw new AssertionError("The call completed, but it was expected to fail");
    }
}
