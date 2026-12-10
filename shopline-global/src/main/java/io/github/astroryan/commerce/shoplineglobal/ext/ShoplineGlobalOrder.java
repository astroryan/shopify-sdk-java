package io.github.astroryan.commerce.shoplineglobal.ext;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.extension.OrderExtension;

/**
 * The fields of a SHOPLINE global order that the unified order does not have. All are read only: the unified
 * API changes an order only by cancelling it. The extension is always present on an order read from the
 * platform.
 *
 * @param note              {@code note}, the merchant's note
 * @param buyerNote         {@code buyer_note}
 * @param poNumber          {@code po_number}, the purchase order number of a B2B order
 * @param companyId         {@code company.id} of a B2B order
 * @param companyLocationId {@code company.location_id} of a B2B order
 * @param rawStatus         {@code status} as SHOPLINE sent it ({@code open}, {@code cancelled})
 * @param financialStatus   {@code financial_status} as SHOPLINE sent it ({@code unpaid}, {@code paid}, …)
 * @param fulfillmentStatus {@code fulfillment_status} as SHOPLINE sent it ({@code fulfilled}, {@code partial},
 *                          or nothing for an order of which nothing was shipped)
 */
public record ShoplineGlobalOrder(String note, String buyerNote, String poNumber, String companyId,
                                  String companyLocationId, String rawStatus, String financialStatus,
                                  String fulfillmentStatus) implements OrderExtension {

    @Override
    public Platform platform() {
        return Platform.SHOPLINE_GLOBAL;
    }
}
