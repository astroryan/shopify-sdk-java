package io.github.astroryan.commerce.shopify.model.order;

/**
 * The order's fulfillment status as displayed to the merchant (Order.displayFulfillmentStatus).
 */
public enum OrderDisplayFulfillmentStatus {
    /**
     * Displayed as Unfulfilled. None of the items in the order have been fulfilled.
     */
    UNFULFILLED,

    /**
     * Displayed as Partially fulfilled. Some of the items in the order have been fulfilled.
     */
    PARTIALLY_FULFILLED,

    /**
     * Displayed as Fulfilled. All the items in the order have been fulfilled.
     */
    FULFILLED,

    /**
     * Displayed as Restocked. All the items in the order have been restocked.
     */
    RESTOCKED,

    /**
     * Displayed as Pending fulfillment. A request for fulfillment has been sent to the fulfillment service.
     */
    PENDING_FULFILLMENT,

    /**
     * Displayed as Open. None of the items in the order have been fulfilled.
     */
    OPEN,

    /**
     * Displayed as In progress. Some of the items in the order have been fulfilled, or a request has been sent.
     */
    IN_PROGRESS,

    /**
     * Displayed as On hold. All of the unfulfilled items in this order are on hold.
     */
    ON_HOLD,

    /**
     * Displayed as Scheduled. All of the unfulfilled items in this order are scheduled for fulfillment at a later time.
     */
    SCHEDULED,

    /**
     * Displayed as Request declined. The fulfillment service declined the request.
     */
    REQUEST_DECLINED,

    /**
     * No fulfillment is required for the order (API version 2026-10 and later).
     */
    FULFILLMENT_NOT_REQUIRED
}
