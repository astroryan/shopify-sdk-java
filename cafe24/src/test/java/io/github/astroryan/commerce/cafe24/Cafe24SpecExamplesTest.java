package io.github.astroryan.commerce.cafe24;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.Cafe24AdminApi;
import io.github.astroryan.commerce.cafe24.customer.v2026_09_01.Cafe24CustomerApi;
import io.github.astroryan.commerce.cafe24.front.v2026_09_01.Cafe24FrontApi;
import io.github.astroryan.commerce.json.CommerceJson;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Every operation of the three committed specifications has a generated method, and what the
 * documentation shows as the request and as the successful response of an operation is read by
 * the generated classes of that operation with the SDK's mapper.
 *
 * This is the whole surface, not a sample: the examples are Cafe24's own, one per operation, and
 * the rules of {@code build.gradle} exist because many of them contradict the declared schema.
 */
class Cafe24SpecExamplesTest {

    private final ObjectMapper mapper = CommerceJson.mapper();

    @ParameterizedTest(name = "{0}: {2} operations")
    @CsvSource({
        "admin, io.github.astroryan.commerce.cafe24.admin.v2026_09_01.Cafe24AdminApi, 533",
        "front, io.github.astroryan.commerce.cafe24.front.v2026_09_01.Cafe24FrontApi, 18",
        "customer, io.github.astroryan.commerce.cafe24.customer.v2026_09_01.Cafe24CustomerApi, 6"})
    void everyDocumentedExampleIsReadByTheGeneratedClassesOfItsOperation(String api, Class<?> client, int operations)
            throws Exception {
        assertThat(List.of(Cafe24AdminApi.class, Cafe24FrontApi.class, Cafe24CustomerApi.class)).contains(client);
        Map<String, Method> methods = generatedMethods(client);
        JsonNode spec = mapper.readTree(Path.of("spec", api + "-2026-09-01.json").toFile());

        List<String> failures = new ArrayList<>();
        int found = 0;
        int responses = 0;
        int requests = 0;
        for (Map.Entry<String, JsonNode> path : spec.get("paths").properties()) {
            for (Map.Entry<String, JsonNode> operation : path.getValue().properties()) {
                String id = operation.getValue().get("operationId").asText();
                String where = operation.getKey().toUpperCase() + " " + path.getKey() + " (" + id + ")";
                Method method = methods.get(id + "WithResponse");
                if (method == null) {
                    failures.add(where + ": no generated method");
                    continue;
                }
                found++;
                JsonNode response = successExample(operation.getValue());
                if (response != null) {
                    responses++;
                    // Mono<RestResponse<T>>
                    Type restResponse = ((ParameterizedType) method.getGenericReturnType()).getActualTypeArguments()[0];
                    Type body = ((ParameterizedType) restResponse).getActualTypeArguments()[0];
                    check(where + " response", response, body, failures);
                }
                JsonNode request = operation.getValue().path("requestBody").path("content").path("application/json").get("example");
                if (request != null) {
                    requests++;
                    check(where + " request", request, method.getParameterTypes()[0].getMethod("getBody").getGenericReturnType(), failures);
                }
            }
        }

        assertThat(failures).as("examples the generated classes cannot read").isEmpty();
        assertThat(found).isEqualTo(operations);
        // Every operation documents a success example, and every request body one
        assertThat(responses).isEqualTo(operations);
        assertThat(requests).isPositive();
    }

    private void check(String where, JsonNode example, Type type, List<String> failures) {
        try {
            Object read = mapper.readValue(mapper.treeAsTokens(example), mapper.constructType(type));
            assertThat(read).as(where).isNotNull();
        } catch (Exception e) {
            failures.add(where + ": " + e.getMessage().lines().findFirst().orElse(""));
        }
    }

    /** The example of the lowest 2xx response: the one the generated method returns. */
    private static JsonNode successExample(JsonNode operation) {
        String main = null;
        for (Map.Entry<String, JsonNode> response : operation.get("responses").properties()) {
            if (response.getKey().startsWith("2") && (main == null || response.getKey().compareTo(main) < 0)) {
                main = response.getKey();
            }
        }
        return main == null ? null : operation.get("responses").get(main).path("content").path("application/json").get("example");
    }

    /** The methods of every API class the client gives, by name. */
    private static Map<String, Method> generatedMethods(Class<?> client) {
        Map<String, Method> methods = new HashMap<>();
        for (Method accessor : client.getDeclaredMethods()) {
            for (Method method : accessor.getReturnType().getDeclaredMethods()) {
                if (method.getName().endsWith("WithResponse")) {
                    assertThat(methods.put(method.getName(), method)).as("two operations named " + method.getName()).isNull();
                }
            }
        }
        return methods;
    }
}
