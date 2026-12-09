package io.github.astroryan.commerce.cafe24.http;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.json.CommerceJson;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/** Offset paging that knows the caps of a list, and that the caps are the ones the specification states. */
class Cafe24PagingLimitsTest {

    private final List<String> asked = new ArrayList<>();

    /** A list of {@code total} rows, read by limit and offset. */
    private Mono<List<Integer>> page(int total, int limit, int offset) {
        asked.add(limit + "@" + offset);
        return Mono.just(IntStream.range(offset, Math.min(total, offset + limit)).boxed().toList());
    }

    @Test
    void aListIsReadUntilAShortPage() {
        Cafe24PagingLimits limits = new Cafe24PagingLimits(100, 5000);

        StepVerifier.create(limits.readAll(100, (limit, offset) -> page(250, limit, offset))).expectNextCount(250).verifyComplete();

        assertThat(asked).containsExactly("100@0", "100@100", "100@200");
    }

    @Test
    void aPageSizeAboveTheMaximumIsReducedToIt() {
        Cafe24PagingLimits limits = new Cafe24PagingLimits(100, 5000);

        StepVerifier.create(limits.readAll(1000, (limit, offset) -> page(30, limit, offset))).expectNextCount(30).verifyComplete();

        assertThat(asked).containsExactly("100@0");
        assertThat(limits.limit(1000)).isEqualTo(100);
        assertThat(limits.limit(20)).isEqualTo(20);
        assertThat(limits.limit(0)).isEqualTo(1);
    }

    @Test
    void theLastReachableOffsetIsAskedForAndTheOneBeyondItIsNot() {
        Cafe24PagingLimits limits = new Cafe24PagingLimits(100, 300);

        // Rows 0 to 399 can be reached; the list has more
        StepVerifier.create(limits.readAll(100, (limit, offset) -> page(1000, limit, offset)))
            .expectNextCount(400)
            .verifyErrorSatisfies(error -> {
                assertThat(error).isInstanceOf(CommerceException.class);
                assertThat(((CommerceException) error).kind()).isEqualTo(ErrorKind.VALIDATION);
                assertThat(error).hasMessageContaining("offset 300");
            });

        assertThat(asked).containsExactly("100@0", "100@100", "100@200", "100@300");
        assertThat(limits.allows(300)).isTrue();
        assertThat(limits.allows(301)).isFalse();
    }

    @Test
    void aListThatEndsExactlyAtTheCapCompletes() {
        Cafe24PagingLimits limits = new Cafe24PagingLimits(100, 300);

        StepVerifier.create(limits.readAll(100, (limit, offset) -> page(350, limit, offset))).expectNextCount(350).verifyComplete();
    }

    @Test
    void theConstantsAreTheMaximaOfTheCommittedSpecification() throws IOException {
        assertThat(maxima("admin", "/orders")).isEqualTo(Cafe24PagingLimits.ADMIN_ORDERS);
        assertThat(maxima("admin", "/products")).isEqualTo(Cafe24PagingLimits.ADMIN_PRODUCTS);
        assertThat(maxima("admin", "/customersprivacy")).isEqualTo(Cafe24PagingLimits.ADMIN_CUSTOMERS_PRIVACY);
        assertThat(maxima("front", "/products")).isEqualTo(Cafe24PagingLimits.FRONT_PRODUCTS);
    }

    private static Cafe24PagingLimits maxima(String api, String path) throws IOException {
        JsonNode operation = CommerceJson.mapper().readTree(Path.of("spec", api + "-2026-09-01.json").toFile())
            .get("paths").get(path).get("get");
        int limit = 0;
        int offset = 0;
        for (JsonNode parameter : operation.get("parameters")) {
            if (parameter.get("name").asText().equals("limit")) {
                limit = parameter.get("schema").get("maximum").asInt();
            } else if (parameter.get("name").asText().equals("offset")) {
                offset = parameter.get("schema").get("maximum").asInt();
            }
        }
        return new Cafe24PagingLimits(limit, offset);
    }
}
