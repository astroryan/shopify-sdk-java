package io.github.astroryan.commerce.shoplineglobal.ext;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.extension.CustomerExtension;

/**
 * The fields of a SHOPLINE global customer that the unified customer does not have. On a request, a field
 * that is not set is not sent; on a customer read from the platform the extension is always present.
 *
 * @param note             {@code note}, the merchant's note
 * @param tags             {@code tags}, as SHOPLINE writes them: one text with commas ({@code "vip,loyal"})
 * @param acceptsMarketing {@code accepts_marketing}: whether the customer takes marketing e-mail
 * @param state            read only: {@code state}, the number of the account state
 * @param ordersCount      read only: {@code orders_count}
 * @param totalSpent       read only: {@code total_spent}, an amount in {@code currency}
 * @param currency         read only: {@code currency}
 */
public record ShoplineGlobalCustomer(String note, String tags, Boolean acceptsMarketing, Integer state,
                                     Long ordersCount, String totalSpent, String currency) implements CustomerExtension {

    @Override
    public Platform platform() {
        return Platform.SHOPLINE_GLOBAL;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {

        private String note;
        private String tags;
        private Boolean acceptsMarketing;

        private Builder() {
        }

        public Builder note(String note) {
            this.note = note;
            return this;
        }

        public Builder tags(String tags) {
            this.tags = tags;
            return this;
        }

        public Builder acceptsMarketing(Boolean acceptsMarketing) {
            this.acceptsMarketing = acceptsMarketing;
            return this;
        }

        public ShoplineGlobalCustomer build() {
            return new ShoplineGlobalCustomer(note, tags, acceptsMarketing, null, null, null, null);
        }
    }
}
