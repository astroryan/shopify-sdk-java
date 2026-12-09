package io.github.astroryan.commerce.cafe24.ext;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.extension.FulfillmentExtension;

/**
 * What a Cafe24 shipment has beyond the unified fulfillment.
 *
 * @param shippingCompanyCode <b>required on create and on a tracking update</b>: Cafe24 names the
 *                            carrier by its code ({@code 0001} …), not by a name, and takes a
 *                            tracking number only together with it
 * @param carrierId           the mall's own carrier entry; optional on create
 * @param status              read only: {@code standby}, {@code shipping} or {@code shipped}; null
 *                            when the items of the shipment differ
 */
public record Cafe24Fulfillment(String shippingCompanyCode, Integer carrierId, String status)
    implements FulfillmentExtension {

    /** The extension a create or a tracking update needs. */
    public static Cafe24Fulfillment of(String shippingCompanyCode) {
        return new Cafe24Fulfillment(shippingCompanyCode, null, null);
    }

    @Override
    @JsonIgnore
    public Platform platform() {
        return Platform.CAFE24;
    }
}
