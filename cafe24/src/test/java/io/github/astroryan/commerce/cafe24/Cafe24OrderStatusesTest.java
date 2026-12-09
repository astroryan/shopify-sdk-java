package io.github.astroryan.commerce.cafe24;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.astroryan.commerce.json.CommerceJson;
import io.github.astroryan.commerce.model.FulfillmentStatus;
import io.github.astroryan.commerce.model.OrderStatus;
import io.github.astroryan.commerce.model.PaymentStatus;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

class Cafe24OrderStatusesTest {

    @Test
    void theTableHoldsEveryStatusCodeOfTheCommittedSpecification() throws IOException {
        JsonNode parameters = CommerceJson.mapper().readTree(Path.of("spec", "admin-2026-09-01.json").toFile())
            .get("paths").get("/orders").get("get").get("parameters");
        Set<String> documented = new TreeSet<>();
        for (JsonNode parameter : parameters) {
            if (parameter.path("name").asText().equals("order_status")) {
                Matcher code = Pattern.compile("\\b([NCRE]\\d{2}):").matcher(parameter.path("description").asText());
                while (code.find()) {
                    documented.add(code.group(1));
                }
            }
        }

        assertThat(documented).hasSize(52);
        assertThat(new TreeSet<>(Cafe24OrderStatuses.ITEM_CODES.keySet())).isEqualTo(documented);
    }

    @Test
    void theFulfillmentOfAnOrderComesFromTheCodesOfItsItems() {
        assertThat(Cafe24OrderStatuses.fulfillment(List.of("N10", "N20", "N22"))).isEqualTo(FulfillmentStatus.UNFULFILLED);
        assertThat(Cafe24OrderStatuses.fulfillment(List.of("N30", "N40", "N50"))).isEqualTo(FulfillmentStatus.FULFILLED);
        assertThat(Cafe24OrderStatuses.fulfillment(List.of("N21", "N30"))).isEqualTo(FulfillmentStatus.PARTIALLY_FULFILLED);
        // A cancelled item does not count; a returned or exchanged one was shipped
        assertThat(Cafe24OrderStatuses.fulfillment(List.of("C40", "N40"))).isEqualTo(FulfillmentStatus.FULFILLED);
        assertThat(Cafe24OrderStatuses.fulfillment(List.of("C40", "C47"))).isEqualTo(FulfillmentStatus.UNFULFILLED);
        assertThat(Cafe24OrderStatuses.fulfillment(List.of("R40", "E10"))).isEqualTo(FulfillmentStatus.FULFILLED);
        // A code Cafe24 adds later, or an order read without items, is not guessed
        assertThat(Cafe24OrderStatuses.fulfillment(List.of("N40", "X99"))).isEqualTo(FulfillmentStatus.UNKNOWN);
        assertThat(Cafe24OrderStatuses.fulfillment(List.of())).isEqualTo(FulfillmentStatus.UNKNOWN);
    }

    @Test
    void theOrderFlagsAndTheShipmentStatesAreMapped() {
        assertThat(Cafe24OrderStatuses.order("T")).isEqualTo(OrderStatus.CANCELLED);
        assertThat(Cafe24OrderStatuses.order("M")).isEqualTo(OrderStatus.OPEN);
        assertThat(Cafe24OrderStatuses.order("F")).isEqualTo(OrderStatus.OPEN);
        assertThat(Cafe24OrderStatuses.order(null)).isEqualTo(OrderStatus.UNKNOWN);
        assertThat(Cafe24OrderStatuses.payment("T")).isEqualTo(PaymentStatus.PAID);
        assertThat(Cafe24OrderStatuses.payment("M")).isEqualTo(PaymentStatus.PARTIALLY_PAID);
        assertThat(Cafe24OrderStatuses.payment("F")).isEqualTo(PaymentStatus.PENDING);
        assertThat(Cafe24OrderStatuses.payment("?")).isEqualTo(PaymentStatus.UNKNOWN);
        // The documentation's own example writes "shipping " with a space
        assertThat(Cafe24OrderStatuses.shipment(List.of("standby", "shipping "))).isEqualTo(FulfillmentStatus.PARTIALLY_FULFILLED);
        assertThat(Cafe24OrderStatuses.shipment(List.of("shipped"))).isEqualTo(FulfillmentStatus.FULFILLED);
        assertThat(Cafe24OrderStatuses.shipment(List.of("standby"))).isEqualTo(FulfillmentStatus.UNFULFILLED);
    }

    @Test
    void anOrderWindowIsAtMostThreeMonthsAndTheNextOneStartsWhereItEnds() {
        Instant now = Instant.parse("2026-12-09T03:00:00.500Z");
        Cafe24OrderWindow newest = Cafe24OrderWindow.newest(Cafe24OrderWindow.EARLIEST, now);

        assertThat(newest.endDate()).isEqualTo("2026-12-09 12:00:00");
        assertThat(newest.startDate()).isEqualTo("2026-09-10 12:00:00");
        Cafe24OrderWindow before = newest.before(Cafe24OrderWindow.EARLIEST);
        assertThat(before.endDate()).isEqualTo("2026-09-10 11:59:59");
        Cafe24OrderWindow half = newest.newerHalf();
        assertThat(half.end()).isEqualTo(newest.end());
        assertThat(half.start()).isAfter(newest.start());
        assertThat(half.before(Cafe24OrderWindow.EARLIEST).end()).isEqualTo(half.start().minusSeconds(1));
        // The last window stops at the lower bound, and nothing lies before it
        Cafe24OrderWindow last = Cafe24OrderWindow.newest(now.minusSeconds(10), now);
        assertThat(last.startDate()).isEqualTo("2026-12-09 11:59:50");
        assertThat(last.before(now.minusSeconds(10))).isNull();
        assertThat(new Cafe24OrderWindow(now, now).canHalve()).isFalse();
        // A filter bound in the middle of a second leaves that second out on its side
        assertThat(Cafe24OrderWindow.wholeSecond(now, true)).isEqualTo(Instant.parse("2026-12-09T03:00:01Z"));
        assertThat(Cafe24OrderWindow.wholeSecond(now, false)).isEqualTo(Instant.parse("2026-12-09T03:00:00Z"));
    }
}
