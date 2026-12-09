package io.github.astroryan.commerce.cafe24;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.api.OrderOrdersApi.GetOrdersRequest;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.model.GetOrdersResponse;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.model.GetOrdersResponseOrdersItem;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.model.GetProductsByProductNoResponse;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.model.GetProductsByProductNoResponseProduct;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.model.PutShipmentsResponse;
import io.github.astroryan.commerce.json.CommerceJson;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Each repair of {@code Cafe24Rules} (build.gradle) on one named operation: the committed
 * specification declares the defect, and the generated class reads the documentation's own example
 * correctly.
 */
class Cafe24SpecDefectsTest {

    private final ObjectMapper mapper = CommerceJson.mapper();

    private JsonNode spec(String api) throws IOException {
        return mapper.readTree(Path.of("spec", api + "-2026-09-01.json").toFile());
    }

    private JsonNode normalised(String api) throws IOException {
        return mapper.readTree(Path.of("build", "openapi", api, "normalised.json").toFile());
    }

    private static JsonNode response(JsonNode spec, String path, String method, String status) {
        return spec.get("paths").get(path).get(method).get("responses").get(status).get("content").get("application/json");
    }

    @Test
    void aListTypedAsObjectIsReadAsAList_getOrders() throws IOException {
        JsonNode documented = response(spec("admin"), "/orders", "get", "200");
        assertThat(documented.get("schema").get("properties").get("orders").get("type").asText()).isEqualTo("object");
        assertThat(documented.get("example").get("orders").isArray()).isTrue();

        GetOrdersResponse read = mapper.treeToValue(documented.get("example"), GetOrdersResponse.class);

        assertThat(read.getOrders()).hasSize(documented.get("example").get("orders").size()).isNotEmpty();
        assertThat(read.getOrders().get(0).getOrderId()).isEqualTo(documented.get("example").get("orders").get(0).get("order_id").asText());
    }

    @Test
    void moneyTypedNumberAndSentAsAStringIsABigDecimalWrittenAsAString_getProductsByProductNo() throws IOException {
        JsonNode documented = response(spec("admin"), "/products/{product_no}", "get", "200");
        assertThat(documented.get("schema").get("properties").get("product").get("properties").get("price").get("type").asText())
            .isEqualTo("number");
        String price = documented.get("example").get("product").get("price").asText();
        assertThat(documented.get("example").get("product").get("price").isTextual()).isTrue();

        GetProductsByProductNoResponseProduct product =
            mapper.treeToValue(documented.get("example"), GetProductsByProductNoResponse.class).getProduct();

        assertThat(product.getPrice()).isEqualTo(new BigDecimal(price));
        assertThat(product.getSupplyPrice()).isInstanceOf(BigDecimal.class);
        // Written back as the documentation writes it
        assertThat(mapper.valueToTree(product).get("price")).isEqualTo(documented.get("example").get("product").get("price"));
    }

    @Test
    void flagsStayStringsAndConfirmedDatesAreDates_getProductsByProductNo() throws IOException {
        JsonNode example = response(spec("admin"), "/products/{product_no}", "get", "200").get("example");

        GetProductsByProductNoResponseProduct product = mapper.treeToValue(example, GetProductsByProductNoResponse.class).getProduct();

        assertThat(product.getDisplay()).isIn("T", "F");
        assertThat(product.getCreatedDate()).isEqualTo(OffsetDateTime.parse(example.get("product").get("created_date").asText()));
    }

    @Test
    void anEmbeddedSubResourceTheReferenceDoesNotDescribeIsReadWhateverItsShape_getOrders() throws IOException {
        JsonNode documented = response(spec("admin"), "/orders", "get", "200").get("schema").get("properties").get("orders")
            .get("properties");
        // Declared as an array of strings; it is the order's items, and the buyer is one object
        assertThat(documented.get("items").get("items").get("type").asText()).isEqualTo("string");

        GetOrdersResponseOrdersItem order = mapper.readValue("""
            {"orders":[{"order_id":"20261209-0000013",
                        "items":[{"order_item_code":"20261209-0000013-01","product_price":"1000.00"}],
                        "buyer":{"member_id":"sampleid","name":"Kim"}}]}""", GetOrdersResponse.class).getOrders().get(0);

        assertThat(order.getItems()).isInstanceOf(List.class);
        assertThat(mapper.valueToTree(order.getItems()).get(0).get("order_item_code").asText()).isEqualTo("20261209-0000013-01");
        assertThat(mapper.valueToTree(order.getBuyer()).get("member_id").asText()).isEqualTo("sampleid");
    }

    @Test
    void aPartialSuccessKeepsItsErrors_putShipments() throws IOException {
        JsonNode responses = spec("admin").get("paths").get("/shipments").get("put").get("responses");
        assertThat(responses.get("200").get("content").get("application/json").get("schema").get("properties").has("errors")).isFalse();
        assertThat(responses.get("207").get("content").get("application/json").get("schema").get("properties").has("errors")).isTrue();

        PutShipmentsResponse read = mapper.readValue(
            "{\"shipments\":[{\"order_id\":\"1\"}],\"errors\":[{\"code\":422,\"message\":\"No shipment\"}]}", PutShipmentsResponse.class);

        assertThat(read.getErrors()).singleElement().satisfies(error -> assertThat(error.getMessage()).isEqualTo("No shipment"));
    }

    @Test
    void frontOperationsDeclareTheFrontKeyInsteadOfOAuthScopes_frontGetProducts() throws IOException {
        assertThat(spec("front").get("paths").get("/products").get("get").get("security").toString())
            .isEqualTo("[{\"oauth2\":[\"read_product\"]}]");

        JsonNode normalised = normalised("front");

        assertThat(normalised.get("paths").get("/products").get("get").get("security").toString()).isEqualTo("[{\"frontKey\":[]}]");
        assertThat(normalised.get("components").get("securitySchemes").get("frontKey").get("scheme").asText()).isEqualTo("basic");
    }

    @Test
    void theVersionHeaderIsNoParameterAndDateFiltersAreText_getOrders() throws IOException {
        JsonNode documented = spec("admin").get("paths").get("/orders").get("get").get("parameters");
        assertThat(documented.findValuesAsText("name")).contains("X-Cafe24-Api-Version");

        JsonNode parameters = normalised("admin").get("paths").get("/orders").get("get").get("parameters");

        assertThat(parameters.findValuesAsText("name")).doesNotContain("X-Cafe24-Api-Version").contains("start_date");
        // Compiles only while the filter is a String: the short form of the documentation can be sent
        assertThat(GetOrdersRequest.builder().startDate("2026-12-01").build().getStartDate()).isEqualTo("2026-12-01");
    }
}
