package io.github.astroryan.commerce.buildlogic.openapi;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpecNormaliserTest {

    private static final String OK = "\"responses\": {\"200\": {\"description\": \"OK\"}}";
    private static final String STRING = "{\"type\": \"string\"}";

    // ---- operation IDs

    @Test
    void anOperationIdIsMadeFromMethodAndPath() {
        assertEquals("getOrders", CommonRules.operationIdOf("get", "/orders"));
        assertEquals("getOrdersById", CommonRules.operationIdOf("get", "/orders/{id}"));
        assertEquals("postProductsProducts", CommonRules.operationIdOf("post", "/products/products.json"));
        assertEquals("deleteOrdersByOrderIdItemsByItemId", CommonRules.operationIdOf("delete", "/orders/{order_id}/items/{item-id}"));
    }

    @Test
    void onlyAMissingOperationIdIsAdded() {
        ObjectNode spec = normalise(paths("""
                "/orders": {"get": {"operationId": "list-orders", %s}, "post": {%s}}""".formatted(OK, OK)));

        assertEquals("list-orders", spec.at("/paths/~1orders/get/operationId").asText());
        assertEquals("postOrders", spec.at("/paths/~1orders/post/operationId").asText());
    }

    @Test
    void twoOperationsWithOneIdAreRefused() {
        SpecException failure = assertThrows(SpecException.class, () -> normalise(paths("""
                "/orders": {"get": {"operationId": "get_orders", %s}},
                "/v2/orders": {"get": {"operationId": "getOrders", %s}}""".formatted(OK, OK))));

        assertTrue(failure.getMessage().contains("operationId 'getOrders' of GET /v2/orders is also the ID of GET /orders"), failure.getMessage());
    }

    // ---- header parameters

    @Test
    void authorizationAndContentTypeHeadersAreRemovedWhereverTheyAreDeclared() {
        ObjectNode spec = normalise(SpecNormaliser.read("""
                {"paths": {"/orders": {
                   "parameters": [{"name": "authorization", "in": "header", "schema": %1$s},
                                  {"name": "shop", "in": "query", "schema": %1$s}],
                   "get": {"parameters": [{"$ref": "#/components/parameters/ContentType"},
                                          {"name": "Content-Type", "in": "query", "schema": %1$s},
                                          {"name": "X-Request-Mode", "in": "header", "schema": %1$s}], %2$s}}},
                 "components": {"parameters": {"ContentType": {"name": "Content-Type", "in": "header", "schema": %1$s}}}}
                """.formatted(STRING, OK).getBytes(StandardCharsets.UTF_8)));

        List<String> kept = new ArrayList<>();
        spec.at("/paths/~1orders/get/parameters").forEach(p -> kept.add(p.path("in").asText() + " " + p.path("name").asText()));
        // the path's parameters are now the operation's; a query parameter of the same name is not a header
        assertEquals(List.of("query shop", "query Content-Type", "header X-Request-Mode"), kept);
        assertFalse(spec.at("/paths/~1orders").has("parameters"));
    }

    // ---- inline schemas

    @Test
    void inlineSchemasGetNamesDerivedFromTheOperation() {
        ObjectNode spec = normalise(paths("""
                "/orders": {"post": {
                  "operationId": "create-order",
                  "parameters": [{"name": "mode", "in": "query", "schema": {"type": "string", "enum": ["draft", "final"]}}],
                  "requestBody": {"content": {"application/json": {"schema": {"type": "object", "properties": {
                      "order": {"type": "object", "properties": {
                          "lines": {"type": "array", "items": {"type": "object", "properties": {"sku": %1$s}}},
                          "attributes": {"type": "object", "additionalProperties": {"type": "object", "properties": {"value": %1$s}}},
                          "note": %1$s}}}}}}},
                  "responses": {
                    "201": {"description": "Created", "content": {"application/json": {"schema": {"type": "array", "items": {"type": "object", "properties": {"id": %1$s}}}}}},
                    "202": {"description": "Accepted", "content": {"application/json": {"schema": {"type": "object", "properties": {"job": %1$s}}}}},
                    "422": {"description": "Invalid", "content": {"application/json": {"schema": {"type": "object", "properties": {"error": %1$s}}}}}}}}
                """.formatted(STRING)));

        assertEquals(List.of("CreateOrderBody", "CreateOrderBodyOrder", "CreateOrderBodyOrderAttributesValue", "CreateOrderBodyOrderLinesItem",
                "CreateOrderMode", "CreateOrderResponse202", "CreateOrderResponse422", "CreateOrderResponseItem"), schemaNames(spec));
        JsonNode operation = spec.at("/paths/~1orders/post");
        assertEquals("#/components/schemas/CreateOrderMode", operation.at("/parameters/0/schema/$ref").asText());
        assertEquals("#/components/schemas/CreateOrderBody", operation.at("/requestBody/content/application~1json/schema/$ref").asText());
        // an array is not a type of its own: the reference is on its items
        assertEquals("#/components/schemas/CreateOrderResponseItem", operation.at("/responses/201/content/application~1json/schema/items/$ref").asText());
        assertEquals("#/components/schemas/CreateOrderBodyOrderLinesItem",
                spec.at("/components/schemas/CreateOrderBodyOrder/properties/lines/items/$ref").asText());
        assertEquals("#/components/schemas/CreateOrderBodyOrderAttributesValue",
                spec.at("/components/schemas/CreateOrderBodyOrder/properties/attributes/additionalProperties/$ref").asText());
    }

    @Test
    void aPropertyNamedLikeAKeywordIsAProperty() {
        ObjectNode spec = normalise(paths("""
                "/carts": {"get": {"responses": {"200": {"description": "OK", "content": {"application/json": {"schema": {
                    "type": "object", "properties": {
                        "items": {"type": "object", "properties": {"sku": %1$s}},
                        "required": {"type": "object", "properties": {"reason": %1$s}}}}}}}}}}""".formatted(STRING)));

        assertEquals(List.of("GetCartsResponse", "GetCartsResponseItems", "GetCartsResponseRequired"), schemaNames(spec));
    }

    @Test
    void identicalInlineSchemasBecomeOneAndTheShortestNameStays() {
        String product = """
                {"type": "object", "description": "%s", "properties": {"id": {"type": "string", "example": "%s"},
                 "variants": {"type": "array", "items": {"type": "object", "properties": {"sku": {"type": "string"}}}}}}""";
        ObjectNode spec = normalise(paths("""
                "/products": {"get": {"operationId": "list-products", "responses": {"200": {"description": "OK", "content": {"application/json": {"schema": {
                    "type": "object", "properties": {"products": {"type": "array", "items": %s}}}}}}}}},
                "/products/{id}": {"get": {"operationId": "get-a-product", "responses": {"200": {"description": "OK", "content": {"application/json": {"schema": {
                    "type": "object", "properties": {"product": %s}}}}}}}}""".formatted(product.formatted("in a list", "1"), product.formatted("alone", "2"))));

        // descriptions and examples differ, the structure does not
        assertEquals(List.of("GetAProductResponse", "GetAProductResponseProduct", "GetAProductResponseProductVariantsItem", "ListProductsResponse"),
                schemaNames(spec));
        assertEquals("#/components/schemas/GetAProductResponseProduct",
                spec.at("/components/schemas/ListProductsResponse/properties/products/items/$ref").asText());
    }

    @Test
    void anInlineSchemaIdenticalToANamedOneUsesTheNamedOne() {
        ObjectNode spec = normalise(SpecNormaliser.read("""
                {"paths": {"/orders": {"get": {"responses": {"200": {"description": "OK", "content": {"application/json": {"schema": {
                    "type": "object", "properties": {"total": {"type": "object", "properties": {"cents": {"type": "integer"}}}}}}}}}}}},
                 "components": {"schemas": {
                    "Money": {"type": "object", "properties": {"cents": {"type": "integer"}}},
                    "Price": {"type": "object", "properties": {"cents": {"type": "integer"}}}}}}
                """.getBytes(StandardCharsets.UTF_8)));

        // Money and Price were both named in the specification and stay two schemas
        assertEquals(List.of("GetOrdersResponse", "Money", "Price"), schemaNames(spec));
        assertEquals("#/components/schemas/Money", spec.at("/components/schemas/GetOrdersResponse/properties/total/$ref").asText());
    }

    @Test
    void aDerivedNameThatIsTakenByADifferentSchemaGetsANumber() {
        ObjectNode spec = normalise(SpecNormaliser.read("""
                {"paths": {"/orders": {"get": {"responses": {"200": {"description": "OK", "content": {"application/json": {"schema": {
                    "type": "object", "properties": {"count": {"type": "integer"}}}}}}}}}},
                 "components": {"schemas": {"GetOrdersResponse": {"type": "object", "properties": {"other": {"type": "string"}}}}}}
                """.getBytes(StandardCharsets.UTF_8)));

        assertEquals(List.of("GetOrdersResponse", "GetOrdersResponse2"), schemaNames(spec));
    }

    // ---- required

    @Test
    void requiredStaysOnlyOnSchemasThatARequestUses() {
        ObjectNode spec = normalise(SpecNormaliser.read("""
                {"paths": {"/orders": {"post": {
                    "requestBody": {"content": {"application/json": {"schema": {"$ref": "#/components/schemas/NewOrder"}}}},
                    "responses": {"201": {"description": "Created", "content": {"application/json": {"schema": {"$ref": "#/components/schemas/Order"}}}}}}}},
                 "components": {"schemas": {
                    "NewOrder": {"type": "object", "required": ["lines"], "properties": {"lines": {"type": "array", "items": {"$ref": "#/components/schemas/Line"}}}},
                    "Line": {"type": "object", "required": ["sku"], "properties": {"sku": {"type": "string"}}},
                    "Order": {"type": "object", "required": ["id"], "properties": {"id": {"type": "string"}, "buyer": {"$ref": "#/components/schemas/Buyer"}}},
                    "Buyer": {"type": "object", "required": ["email"], "properties": {"email": {"type": "string"}}}}}}
                """.getBytes(StandardCharsets.UTF_8)));

        JsonNode schemas = spec.at("/components/schemas");
        assertTrue(schemas.path("NewOrder").has("required"));
        assertTrue(schemas.path("Line").has("required"), "reached from the request through NewOrder");
        assertFalse(schemas.path("Order").has("required"));
        assertFalse(schemas.path("Buyer").has("required"));
    }

    // ---- bodies

    // Corrected by the review of 2026-12-09: this test held that a response of application/vnd.api+json
    // becomes application/json, which changes what the client asks the platform for
    @Test
    void aBodyKeepsItsJsonMediaTypeOnlyAndUnderItsOwnName() {
        ObjectNode spec = normalise(paths("""
                "/orders": {"post": {
                    "requestBody": {"content": {"application/xml": {"schema": %1$s}, "application/json; charset=utf-8": {"schema": %1$s}}},
                    "responses": {"200": {"description": "OK", "content": {"application/vnd.api+json": {"schema": %1$s}}},
                                  "500": {"description": "Error", "content": {"text/html": {"schema": %1$s}}}}},
                  "patch": {
                    "requestBody": {"content": {"application/merge-patch+json": {"schema": %1$s}}},
                    "responses": {"204": {"description": "No content"}}}}""".formatted(STRING)));

        JsonNode post = spec.at("/paths/~1orders/post");
        // A charset parameter is no other media type
        assertEquals("{\"application/json\":{\"schema\":{\"type\":\"string\"}}}", post.at("/requestBody/content").toString());
        assertFalse(post.has(CommonRules.REQUEST_MEDIA_TYPE));
        // A vendor JSON type stays, and the operation says what to ask for
        assertEquals("{\"application/vnd.api+json\":{\"schema\":{\"type\":\"string\"}}}", post.at("/responses/200/content").toString());
        assertEquals("application/vnd.api+json", post.path(CommonRules.RESPONSE_MEDIA_TYPE).asText());
        assertFalse(post.at("/responses/500").has("content"));

        JsonNode patch = spec.at("/paths/~1orders/patch");
        assertEquals("{\"application/merge-patch+json\":{\"schema\":{\"type\":\"string\"}}}", patch.at("/requestBody/content").toString());
        assertEquals("application/merge-patch+json", patch.path(CommonRules.REQUEST_MEDIA_TYPE).asText());
        assertFalse(patch.has(CommonRules.RESPONSE_MEDIA_TYPE));
    }

    @Test
    void aBodyWithSeveralJsonMediaTypesIsRefusedUnlessTheyAreTheSameBodyAsApplicationJson() {
        // Two JSON media types with two shapes: which one the client sends is not the normaliser's to choose
        SpecException twoShapes = assertThrows(SpecException.class, () -> normalise(paths("""
                "/orders/{id}": {"patch": {
                    "requestBody": {"content": {"application/json": {"schema": {"type": "object"}},
                                                "application/merge-patch+json": {"schema": %1$s}}}, %2$s}}""".formatted(STRING, OK))));
        assertTrue(twoShapes.getMessage().contains("PATCH /orders/{id}: the request body offers several JSON media types"
                + " [application/json, application/merge-patch+json]"), twoShapes.getMessage());

        // The same shape, but no application/json among them: still a choice
        SpecException noPlainJson = assertThrows(SpecException.class, () -> normalise(paths("""
                "/orders": {"get": {"responses": {"200": {"description": "OK", "content": {
                    "application/vnd.api+json": {"schema": %1$s}, "application/hal+json": {"schema": %1$s}}}}}}""".formatted(STRING))));
        assertTrue(noPlainJson.getMessage().contains("GET /orders: response 200 offers several JSON media types"), noPlainJson.getMessage());

        // The same shape under application/json and under another name: application/json, as before
        ObjectNode spec = normalise(paths("""
                "/orders": {"post": {"requestBody": {"content": {
                    "text/json": {"schema": %1$s}, "application/json": {"schema": %1$s}}}, %2$s}}""".formatted(STRING, OK)));
        assertEquals("{\"application/json\":{\"schema\":{\"type\":\"string\"}}}", spec.at("/paths/~1orders/post/requestBody/content").toString());
        assertFalse(spec.at("/paths/~1orders/post").has(CommonRules.REQUEST_MEDIA_TYPE));
    }

    @Test
    void aSchemaWithANullableMemberIsMarkedForTheModelTemplate() {
        ObjectNode spec = normalise(SpecNormaliser.read("""
                {"paths": {}, "components": {"schemas": {
                    "Price": {"type": "object", "properties": {"amount": {"type": "string"}, "compare_at": {"type": "string", "nullable": true}}},
                    "Tag": {"type": "object", "properties": {"name": {"type": "string"}}}}}}
                """.getBytes(StandardCharsets.UTF_8)));

        assertTrue(spec.at("/components/schemas/Price").path(CommonRules.NULLABLE_MEMBERS).asBoolean());
        assertTrue(spec.at("/components/schemas/Price/properties/compare_at").path(CommonRules.NULLABLE_MEMBER).asBoolean());
        assertFalse(spec.at("/components/schemas/Price/properties/amount").has(CommonRules.NULLABLE_MEMBER));
        assertFalse(spec.at("/components/schemas/Tag").has(CommonRules.NULLABLE_MEMBERS));
    }

    @Test
    void aBodyWithoutJsonIsRefused() {
        SpecException failure = assertThrows(SpecException.class, () -> normalise(paths("""
                "/files": {"post": {"requestBody": {"content": {"multipart/form-data": {"schema": {"type": "object"}}}},
                    "responses": {"200": {"description": "OK", "content": {"text/csv": {"schema": %s}}}}}}""".formatted(STRING))));

        assertTrue(failure.getMessage().contains("POST /files: the request body has no JSON media type"), failure.getMessage());
        assertTrue(failure.getMessage().contains("POST /files: response 200 has no JSON media type"), failure.getMessage());
    }

    @Test
    void aFailureOfTheFirstPassNamesThePlatformRulesBecauseTheOverridesComeLater() {
        JsonNode multipart = paths("""
                "/files": {"post": {"requestBody": {"content": {"multipart/form-data": {"schema": {"type": "object"}}}}, %s}}""".formatted(OK));
        JsonNode duplicates = paths("""
                "/orders": {"get": {"operationId": "get_orders", %s}},
                "/v2/orders": {"get": {"operationId": "getOrders", %s}}""".formatted(OK, OK));
        // What the old messages told the reader to write: it is never applied, the failure comes first
        JsonNode removal = SpecNormaliser.read("{\"paths\": {\"/files\": null, \"/v2/orders\": null}}".getBytes(StandardCharsets.UTF_8));

        for (JsonNode raw : List.of(multipart, duplicates)) {
            SpecException failure = assertThrows(SpecException.class, () -> SpecNormaliser.normalise(raw, null, removal));

            assertTrue(failure.getMessage().contains("NormaliserRules"), failure.getMessage());
            assertFalse(failure.getMessage().contains("overrides.json"), failure.getMessage());
        }
        // The same removal in the rules works
        NormaliserRules rules = spec -> ((ObjectNode) spec.get("paths")).remove(List.of("/files", "/v2/orders"));
        assertEquals(List.of(), operationIds(SpecNormaliser.normalise(multipart, rules, null)));
        assertEquals(List.of("get_orders"), operationIds(SpecNormaliser.normalise(duplicates, rules, null)));
    }

    // ---- references

    @Test
    void aReferenceIntoTheMiddleOfAComponentIsRefusedWithEveryPlace() {
        // The generator resolves only a reference to a whole component; for any other it writes the type "Schema"
        SpecException failure = assertThrows(SpecException.class, () -> normalise(SpecNormaliser.read("""
                {"paths": {"/orders": {"get": {
                    "parameters": [{"name": "sku", "in": "query", "schema": {"$ref": "#/components/schemas/Line/properties/sku"}}],
                    "responses": {"200": {"description": "OK", "content": {"application/json": {
                        "schema": {"$ref": "#/components/requestBodies/NewOrder/content/application~1json/schema"},
                        "example": {"$ref": "not a reference: an example is data"}}}}}}}},
                 "components": {
                    "schemas": {"Line": {"type": "object", "properties": {"sku": {"type": "string"}, "next": {"$ref": "#/components/schemas/Line"}}}},
                    "requestBodies": {"NewOrder": {"content": {"application/json": {"schema": {"$ref": "#/components/schemas/Line"}}}}}}}
                """.getBytes(StandardCharsets.UTF_8))));

        assertTrue(failure.getMessage().contains("#/components/schemas/Line/properties/sku"), failure.getMessage());
        assertTrue(failure.getMessage().contains("#/components/requestBodies/NewOrder/content/application~1json/schema"), failure.getMessage());
        assertFalse(failure.getMessage().contains("not a reference"), failure.getMessage());
        assertEquals(3, failure.getMessage().lines().count(), failure.getMessage());
    }

    @Test
    void aRequestBodyComponentWhoseNameEndsInBodyKeepsItsName() {
        ObjectNode spec = normalise(SpecNormaliser.read("""
                {"paths": {"/products": {"post": {"requestBody": {"$ref": "#/components/requestBodies/CreateProductBody"}, %1$s},
                                         "put": {"requestBody": {"$ref": "#/components/requestBodies/UpdateProduct"}, %1$s}}},
                 "components": {"requestBodies": {
                    "CreateProductBody": {"content": {"application/json": {"schema": {"type": "object", "properties": {"title": %2$s}}}}},
                    "UpdateProduct": {"content": {"application/json": {"schema": {"type": "object", "properties": {"handle": %2$s}}}}}}}}
                """.formatted(OK, STRING).getBytes(StandardCharsets.UTF_8)));

        // not CreateProductBodyBody
        assertEquals(List.of("CreateProductBody", "UpdateProductBody"), schemaNames(spec));
    }

    // ---- replay safety

    @Test
    void readsAreSafeToSendAgainAndAnExistingMarkIsKept() {
        ObjectNode spec = normalise(paths("""
                "/orders": {"get": {%1$s}, "head": {%1$s}, "post": {%1$s}, "delete": {%1$s}},
                "/orders/search": {"post": {"x-commerce-replay-safety": "SAFE", %1$s}}""".formatted(OK)));

        assertEquals("SAFE", spec.at("/paths/~1orders/get/x-commerce-replay-safety").asText());
        assertEquals("SAFE", spec.at("/paths/~1orders/head/x-commerce-replay-safety").asText());
        assertEquals("UNSAFE", spec.at("/paths/~1orders/post/x-commerce-replay-safety").asText());
        assertEquals("UNSAFE", spec.at("/paths/~1orders/delete/x-commerce-replay-safety").asText());
        assertEquals("SAFE", spec.at("/paths/~1orders~1search/post/x-commerce-replay-safety").asText());
    }

    // ---- fragments

    @Test
    void fragmentsAreMergedIntoOneDocument() {
        String money = "{\"type\": \"object\", \"properties\": {\"cents\": {\"type\": \"integer\"}}}";
        ObjectNode spec = normalise(SpecNormaliser.read("""
                [{"openapi": "3.0.0", "info": {"title": "First", "version": "1"},
                  "paths": {"/orders": {"get": {%1$s}}}, "components": {"schemas": {"Money": %2$s}}},
                 {"openapi": "3.0.0", "info": {"title": "Second", "version": "1"},
                  "paths": {"/orders": {"post": {%1$s}}, "/products": {"get": {%1$s}}},
                  "components": {"schemas": {"Money": %2$s, "Product": %2$s}, "securitySchemes": {"bearer": {"type": "http", "scheme": "bearer"}}}}]
                """.formatted(OK, money).getBytes(StandardCharsets.UTF_8)));

        assertEquals("First", spec.at("/info/title").asText());
        assertEquals(List.of("getOrders", "postOrders", "getProducts"), operationIds(spec));
        assertEquals(List.of("Money", "Product"), schemaNames(spec));
        assertTrue(spec.at("/components/securitySchemes").has("bearer"));
    }

    @Test
    void fragmentsThatDefineANameDifferentlyAreRefusedWithEveryConflict() {
        SpecException failure = assertThrows(SpecException.class, () -> normalise(SpecNormaliser.read("""
                [{"paths": {"/orders": {"get": {"summary": "Get Orders", %1$s}}},
                  "components": {"schemas": {"Money": {"type": "object", "properties": {"cents": {"type": "integer"}}}}}},
                 {"paths": {"/orders/{id}": {"get": {%1$s}}},
                  "components": {"schemas": {"Money": {"type": "object", "properties": {"cents": {"type": "string"}}}}}},
                 {"paths": {"/orders": {"get": {"summary": "List Orders", %1$s}}}}]
                """.formatted(OK).getBytes(StandardCharsets.UTF_8))));

        assertTrue(failure.getMessage().contains("fragment 2 (GET /orders/{id}): schemas Money differs from an earlier fragment"), failure.getMessage());
        assertTrue(failure.getMessage().contains("fragment 3 (GET /orders): /orders get differs from an earlier fragment"), failure.getMessage());
    }

    // ---- overrides

    @Test
    void overridesAreAMergePatchOnTheNormalisedDocument() {
        JsonNode raw = paths("""
                "/orders": {"get": {"summary": "Get Orders", "deprecated": true, "responses": {"200": {"description": "OK", "content": {"application/json": {"schema": {
                    "type": "object", "properties": {"count": {"type": "string"}}}}}}}}},
                "/internal": {"get": {%s}}""".formatted(OK));
        JsonNode overrides = SpecNormaliser.read("""
                {"paths": {
                   "/internal": null,
                   "/orders": {"get": {"deprecated": null, "summary": "List orders"},
                               "post": {"requestBody": {"content": {"application/json": {"schema": {"type": "object", "properties": {"note": {"type": "string"}}}}}},
                                        "responses": {"201": {"description": "Created"}}}}},
                 "components": {"schemas": {"GetOrdersResponse": {"properties": {"count": {"type": "integer"}}}}}}
                """.getBytes(StandardCharsets.UTF_8));

        ObjectNode spec = SpecNormaliser.normalise(raw, null, overrides);

        assertFalse(spec.at("/paths").has("/internal"));
        assertEquals("List orders", spec.at("/paths/~1orders/get/summary").asText());
        assertFalse(spec.at("/paths/~1orders/get").has("deprecated"));
        // a correction addresses a schema by its normalised name
        assertEquals("integer", spec.at("/components/schemas/GetOrdersResponse/properties/count/type").asText());
        // a hand-added operation goes through the common rules like any other
        assertEquals("postOrders", spec.at("/paths/~1orders/post/operationId").asText());
        assertEquals("UNSAFE", spec.at("/paths/~1orders/post/x-commerce-replay-safety").asText());
        assertEquals("#/components/schemas/PostOrdersBody", spec.at("/paths/~1orders/post/requestBody/content/application~1json/schema/$ref").asText());
    }

    // ---- platform rules

    @Test
    void thePlatformRulesSeeTheRawDocumentBeforeTheCommonRules() {
        List<String> seen = new ArrayList<>();
        NormaliserRules rules = spec -> {
            seen.add(spec.at("/paths/~1orders/get").has("operationId") ? "normalised" : "raw");
            ((ObjectNode) spec.at("/paths/~1orders/get")).put("operationId", "listOrders");
        };

        ObjectNode spec = SpecNormaliser.normalise(paths("\"/orders\": {\"get\": {%s}}".formatted(OK)), rules, null);

        assertEquals(List.of("raw"), seen);
        assertEquals("listOrders", spec.at("/paths/~1orders/get/operationId").asText());
    }

    // ---- the whole pipeline on the synthetic specification

    @Test
    void normalisingIsIdempotentAndGivesTheSameBytesEveryTime() throws IOException {
        byte[] rawBytes;
        try (var in = getClass().getResourceAsStream("/openapi/fixture/spec/raw.json")) {
            rawBytes = in.readAllBytes();
        }

        ObjectNode once = SpecNormaliser.normalise(SpecNormaliser.read(rawBytes), null, null);
        ObjectNode again = SpecNormaliser.normalise(SpecNormaliser.read(rawBytes), null, null);
        ObjectNode twice = SpecNormaliser.normalise(once, null, null);

        assertArrayEquals(SpecNormaliser.write(once), SpecNormaliser.write(again));
        assertArrayEquals(SpecNormaliser.write(once), SpecNormaliser.write(twice));
        assertFalse(new String(SpecNormaliser.write(once), StandardCharsets.UTF_8).contains("\r"));
    }

    @Test
    void namesBecomePascalCase() {
        assertEquals("CreateAProduct", Specs.pascalCase("create-a-product"));
        assertEquals("ShopNo", Specs.pascalCase("shop_no"));
        assertEquals("LineItems", Specs.pascalCase("lineItems"));
        assertEquals("Status", Specs.pascalCase("status[]"));
    }

    // ---- helpers

    private static ObjectNode normalise(JsonNode raw) {
        return SpecNormaliser.normalise(raw, null, null);
    }

    private static JsonNode paths(String paths) {
        return SpecNormaliser.read(("{\"openapi\": \"3.0.0\", \"info\": {\"title\": \"t\", \"version\": \"1\"}, \"paths\": {" + paths + "}}")
                .getBytes(StandardCharsets.UTF_8));
    }

    private static List<String> schemaNames(ObjectNode spec) {
        return Specs.fields(spec.at("/components/schemas")).stream().map(e -> e.getKey()).toList();
    }

    private static List<String> operationIds(ObjectNode spec) {
        List<String> ids = new ArrayList<>();
        Specs.forEachOperation(spec, (path, method, operation) -> ids.add(operation.path("operationId").asText()));
        return ids;
    }
}
