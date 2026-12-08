package io.github.astroryan.commerce.contract.fake;

import io.github.astroryan.commerce.api.standin.Platform;
import io.github.astroryan.commerce.extension.FulfillmentExtension;

/** The fake platform's fulfillment extension; {@code carrierCode} is required on create in the restricted profile. */
public record FakeFulfillmentExtension(Platform platform, String carrierCode) implements FulfillmentExtension {
}
