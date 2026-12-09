package io.github.astroryan.commerce.cafe24;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.model.PostCancellationBody;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.model.PostProductsBody;
import io.github.astroryan.commerce.json.CommerceJson;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The adapter makes its request bodies from maps, with the mapper, so {@code Builder.build()} never sees
 * them (re-review of 2026-12-10). {@code requireRequiredMembers()} of the generated body is what checks the
 * members the specification requires; {@code Cafe24CommerceClient.body} calls it for every body it converts.
 */
class Cafe24RequiredMembersTest {

    private final ObjectMapper mapper = CommerceJson.mapper();

    @Test
    void aConvertedBodyIsCheckedForTheRequiredMembersOfTheModelItHolds() {
        // product_name and supply_price are required by the specification of "Create a product"
        PostProductsBody complete = mapper.convertValue(
            Map.of("request", Map.of("product_name", "Shirt", "supply_price", "9000.00", "display", "T")), PostProductsBody.class);
        PostProductsBody withoutSupplyPrice = mapper.convertValue(
            Map.of("request", Map.of("product_name", "Shirt", "display", "T")), PostProductsBody.class);

        assertThat(complete.requireRequiredMembers()).isSameAs(complete);
        assertThatThrownBy(withoutSupplyPrice::requireRequiredMembers)
            .isInstanceOf(NullPointerException.class).hasMessageContaining("PostProductsBodyRequest.supplyPrice");
        // The conversion itself does not check: that is why the adapter asks
        assertThat(withoutSupplyPrice.getRequest().getProductName()).isEqualTo("Shirt");
    }

    @Test
    void aConvertedBodyIsCheckedForTheRequiredMembersOfEveryElementOfAList() {
        Map<String, Object> first = Map.of("order_id", "20261210-0000011", "status", "canceled");
        PostCancellationBody complete = mapper.convertValue(Map.of("requests", List.of(first, first)), PostCancellationBody.class);
        PostCancellationBody secondWithoutStatus = mapper.convertValue(
            Map.of("requests", List.of(first, Map.of("order_id", "20261210-0000012"))), PostCancellationBody.class);

        assertThat(complete.requireRequiredMembers()).isSameAs(complete);
        assertThatThrownBy(secondWithoutStatus::requireRequiredMembers)
            .isInstanceOf(NullPointerException.class).hasMessageContaining("PostCancellationBodyRequestsItem.status");
    }
}
