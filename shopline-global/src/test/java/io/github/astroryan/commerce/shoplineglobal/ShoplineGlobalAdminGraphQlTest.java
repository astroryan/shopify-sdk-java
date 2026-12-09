package io.github.astroryan.commerce.shoplineglobal;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The raw Admin GraphQL client against a mock server. */
class ShoplineGlobalAdminGraphQlTest extends MockStoreTest {

    private static final String QUERY = "query ($first: Int) { companies(first: $first) { nodes { id } } }";
    private static final String MUTATION = "mutation { translationsRemove(resourceId: \"gid://shopline/Product/1\") { translations { key } } }";

    record Companies(Nodes companies) {
        record Nodes(List<Node> nodes) {
        }

        record Node(String id) {
        }
    }

    @Test
    void aDocumentIsPostedToTheVersionedEndpointAndItsDataReturned() throws Exception {
        storeToken("token-1");
        String response = "{\"data\":{\"companies\":{\"nodes\":[{\"id\":\"gid://shopline/Company/1\"}]}}}";
        server.enqueue(json(200, response));
        server.enqueue(json(200, response));

        JsonNode data = shoplineGlobal.adminGraphQl(STORE).raw(QUERY, Map.of("first", 10)).block(TIMEOUT);
        Companies typed = shoplineGlobal.adminGraphQl(STORE).raw(QUERY, null, Companies.class).block(TIMEOUT);

        RecordedRequest request = takeRequest();
        assertThat(request.getMethod()).isEqualTo("POST");
        assertThat(request.getPath()).isEqualTo("/admin/graph/v20260901/graphql.json");
        assertThat(request.getHeader("Authorization")).isEqualTo("Bearer token-1");
        JsonNode sent = runtime.mapper().readTree(request.getBody().readUtf8());
        assertThat(sent.path("query").asText()).isEqualTo(QUERY);
        assertThat(sent.path("variables").path("first").asInt()).isEqualTo(10);
        assertThat(data.path("companies").path("nodes").path(0).path("id").asText()).isEqualTo("gid://shopline/Company/1");
        assertThat(typed.companies().nodes()).containsExactly(new Companies.Node("gid://shopline/Company/1"));
    }

    @Test
    void anErrorInA200ResponseFailsWithShoplinesCode() {
        storeToken("token-1");
        server.enqueue(json(200, "{\"errors\":[{\"message\":\"DATA_NOT_EXIST\",\"path\":[\"company\"],"
            + "\"extensions\":{\"code\":\"DATA_NOT_EXIST\"}}],\"data\":{\"company\":null}}"));

        assertThatThrownBy(() -> shoplineGlobal.adminGraphQl(STORE).raw(QUERY, null).block(TIMEOUT))
            .isInstanceOfSatisfying(CommerceException.class, e -> {
                assertThat(e.kind()).isEqualTo(ErrorKind.NOT_FOUND);
                assertThat(e.platformCode()).isEqualTo("DATA_NOT_EXIST");
                assertThat(e.httpStatus()).isEqualTo(200);
            });
    }

    @Test
    void aThrottleCodeInA200ResponseIsSentAgain() {
        storeToken("token-1");
        server.enqueue(json(200, "{\"errors\":[{\"message\":\"TOO_MANY_REQUESTS\",\"extensions\":{\"code\":\"TOO_MANY_REQUESTS\"}}]}"));
        server.enqueue(json(200, "{\"data\":{\"translationsRemove\":{\"translations\":[]}}}"));

        JsonNode data = shoplineGlobal.adminGraphQl(STORE).raw(MUTATION, null).block(TIMEOUT);

        assertThat(data.has("translationsRemove")).isTrue();
        assertThat(server.getRequestCount()).isEqualTo(2);
    }

    @Test
    void aQueryAnsweredWith502IsSentAgainAndAMutationIsNot() {
        storeToken("token-1");
        server.enqueue(json(502, "{\"errors\":\"bad gateway\"}"));
        server.enqueue(json(200, "{\"data\":{\"companies\":{\"nodes\":[]}}}"));
        server.enqueue(json(502, "{\"errors\":\"bad gateway\"}"));

        assertThat(shoplineGlobal.adminGraphQl(STORE).raw(QUERY, null).block(TIMEOUT)).isNotNull();
        assertThat(server.getRequestCount()).isEqualTo(2);

        assertThatThrownBy(() -> shoplineGlobal.adminGraphQl(STORE).raw(MUTATION, null).block(TIMEOUT))
            .isInstanceOfSatisfying(CommerceException.class, e -> assertThat(e.kind()).isEqualTo(ErrorKind.SERVER));
        assertThat(server.getRequestCount()).isEqualTo(3);
    }
}
