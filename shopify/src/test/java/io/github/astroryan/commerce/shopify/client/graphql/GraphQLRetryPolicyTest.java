package io.github.astroryan.commerce.shopify.client.graphql;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * How Shopify's THROTTLED answer is read. Which failures are sent again and after which delay is
 * the rule of the core, asserted in virtual time by the core's GraphQLRetryPolicyTest.
 */
class GraphQLRetryPolicyTest {

    @Test
    @DisplayName("THROTTLED: the delay is (requested - available) / restoreRate, or one second without cost data")
    void throttleDelayComesFromCostExtension() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        GraphQLResponse withCost = mapper.readValue("""
            {"errors":[{"message":"Throttled","extensions":{"code":"THROTTLED"}}],
             "extensions":{"cost":{"requestedQueryCost":100,"actualQueryCost":null,
               "throttleStatus":{"maximumAvailable":2000.0,"currentlyAvailable":60,"restoreRate":100.0}}}}
            """, GraphQLResponse.class);
        GraphQLResponse withoutCost = mapper.readValue(
            "{\"errors\":[{\"message\":\"Throttled\",\"extensions\":{\"code\":\"THROTTLED\"}}]}", GraphQLResponse.class);
        GraphQLResponse otherError = mapper.readValue(
            "{\"errors\":[{\"message\":\"Too expensive\",\"extensions\":{\"code\":\"MAX_COST_EXCEEDED\"}}]}", GraphQLResponse.class);

        assertThat(GraphQLRetryPolicy.isThrottled(withCost)).isTrue();
        assertThat(GraphQLRetryPolicy.throttleDelay(withCost)).isEqualTo(Duration.ofMillis(400));
        assertThat(GraphQLRetryPolicy.isThrottled(withoutCost)).isTrue();
        assertThat(GraphQLRetryPolicy.throttleDelay(withoutCost)).isEqualTo(Duration.ofSeconds(1));
        assertThat(GraphQLRetryPolicy.isThrottled(otherError)).isFalse();
    }
}
