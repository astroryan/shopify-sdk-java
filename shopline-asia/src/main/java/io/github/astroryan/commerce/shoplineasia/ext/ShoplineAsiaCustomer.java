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
 * @param sendWelcome         write only, on a create: true lets the platform send its welcome e-mail
 *                            or SMS to the new customer. Not set means no message: the SDK sends
 *                            {@code send_notification = false}, where the platform's own default is
 *                            to send it. Null on a read
 */
public record ShoplineAsiaCustomer(String phoneCountryCode, List<String> tags, String memo, Boolean member,
                                   Boolean mobilePhoneVerified, String membershipTierId, Long creditBalance,
                                   Long memberPointBalance, Boolean blacklisted, String localeCode, String refUserId,
                                   Boolean sendWelcome)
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
        private Boolean sendWelcome;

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

        /** On a create: true sends the platform's welcome message to the new customer; without it none is sent. */
        public Builder sendWelcome(Boolean sendWelcome) {
            this.sendWelcome = sendWelcome;
            return this;
        }

        public ShoplineAsiaCustomer build() {
            return new ShoplineAsiaCustomer(phoneCountryCode, tags, memo, member, null, null, null, null, null, null, null,
                sendWelcome);
        }
    }
}
