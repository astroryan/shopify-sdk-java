package io.github.astroryan.commerce.shoplineasia.ext;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.extension.CustomerExtension;

import java.util.List;

/**
 * What a SHOPLINE Asia customer has beyond the unified {@code Customer}.
 *
 * @param phoneCountryCode    the calling code of the unified {@code phone}, without a plus sign
 *                            ({@code 886}). <b>Required on an update that sets {@code phone}.</b>
 *                            On a read it belongs to the phone the unified field shows
 * @param member              whether the customer is a registered member
 * @param mobilePhoneVerified read only: true when the unified {@code phone} is the verified mobile phone
 * @param membershipTierId    read only
 * @param creditBalance       read only: store credits
 * @param memberPointBalance  read only
 * @param blacklisted         read only
 * @param localeCode          read only: the language the customer uses in the storefront
 * @param refUserId           read only: the ID a third party stored on the customer
 */
public record ShoplineAsiaCustomer(String phoneCountryCode, List<String> tags, String memo, Boolean member,
                                   Boolean mobilePhoneVerified, String membershipTierId, Long creditBalance,
                                   Long memberPointBalance, Boolean blacklisted, String localeCode, String refUserId)
    implements CustomerExtension {

    @Override
    public Platform platform() {
        return Platform.SHOPLINE_ASIA;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {

        private String phoneCountryCode;
        private List<String> tags;
        private String memo;
        private Boolean member;

        private Builder() {
        }

        public Builder phoneCountryCode(String phoneCountryCode) {
            this.phoneCountryCode = phoneCountryCode;
            return this;
        }

        public Builder tags(List<String> tags) {
            this.tags = tags;
            return this;
        }

        public Builder memo(String memo) {
            this.memo = memo;
            return this;
        }

        public Builder member(Boolean member) {
            this.member = member;
            return this;
        }

        public ShoplineAsiaCustomer build() {
            return new ShoplineAsiaCustomer(phoneCountryCode, tags, memo, member, null, null, null, null, null, null, null);
        }
    }
}
