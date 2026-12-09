package io.github.astroryan.commerce.model;

/** @param countryCode the ISO 3166-1 alpha-2 code */
public record Address(String name, String company, String address1, String address2, String city, String province,
                      String postalCode, String countryCode, String phone) {

    /** The record's text with the addresses in it cut down to scheme, host and path ({@link DiagnosticText}). */
    @Override
    public String toString() {
        return DiagnosticText.of(this);
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {

        private String name;
        private String company;
        private String address1;
        private String address2;
        private String city;
        private String province;
        private String postalCode;
        private String countryCode;
        private String phone;

        private Builder() {
        }

        public Builder name(String name) {
            this.name = name;
            return this;
        }

        public Builder company(String company) {
            this.company = company;
            return this;
        }

        public Builder address1(String address1) {
            this.address1 = address1;
            return this;
        }

        public Builder address2(String address2) {
            this.address2 = address2;
            return this;
        }

        public Builder city(String city) {
            this.city = city;
            return this;
        }

        public Builder province(String province) {
            this.province = province;
            return this;
        }

        public Builder postalCode(String postalCode) {
            this.postalCode = postalCode;
            return this;
        }

        public Builder countryCode(String countryCode) {
            this.countryCode = countryCode;
            return this;
        }

        public Builder phone(String phone) {
            this.phone = phone;
            return this;
        }

        public Address build() {
            return new Address(name, company, address1, address2, city, province, postalCode, countryCode, phone);
        }
    }
}
