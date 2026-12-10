package io.github.astroryan.commerce.cafe24.ext;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.extension.OrderExtension;
import io.github.astroryan.commerce.model.Address;

import java.math.BigDecimal;
import java.util.List;

/**
 * What a Cafe24 order has beyond the unified one. Read only; every value is Cafe24's own.
 *
 * @param orderPlaceId        where the order was placed: {@code cafe24}, {@code mobile}, {@code NCHECKOUT} …
 * @param marketId            the marketplace, {@code self} for the mall itself
 * @param paymentMethods      {@code card}, {@code cash} …
 * @param paymentGatewayNames as Cafe24 sends it; often null
 * @param shippingStatus      {@code F} awaiting shipment, {@code M} in transit, {@code T} delivered,
 *                            {@code W} on hold, {@code X} awaiting confirmation
 * @param paid                {@code T}, {@code F}, or {@code M} for partly paid
 * @param canceled            {@code T}, {@code F}, or {@code M} for partly cancelled
 * @param initialOrderAmount  the amount to pay when the order was placed, before cancellations and refunds
 * @param shopNo              the shop the order belongs to
 * @param receivers           every receiver of the order; the unified shipping address is the first
 */
public record Cafe24Order(String orderPlaceId, String marketId, List<String> paymentMethods,
                          List<String> paymentGatewayNames, String shippingStatus, String paid, String canceled,
                          @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal initialOrderAmount, Integer shopNo,
                          List<Address> receivers) implements OrderExtension {

    public Cafe24Order {
        paymentMethods = paymentMethods == null ? List.of() : List.copyOf(paymentMethods);
        paymentGatewayNames = paymentGatewayNames == null ? List.of() : List.copyOf(paymentGatewayNames);
        receivers = receivers == null ? List.of() : List.copyOf(receivers);
    }

    @Override
    @JsonIgnore
    public Platform platform() {
        return Platform.CAFE24;
    }
}
