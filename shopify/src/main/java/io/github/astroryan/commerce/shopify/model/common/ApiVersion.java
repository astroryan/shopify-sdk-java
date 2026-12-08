package io.github.astroryan.commerce.shopify.model.common;

/**
 * Available Shopify API versions.
 * Maps to Node.js ApiVersion enum.
 */
public enum ApiVersion {
    // Versions before 2026-01 are retired: Shopify serves them with the oldest supported version.
    OCTOBER_22("2022-10"),
    JANUARY_23("2023-01"),
    APRIL_23("2023-04"),
    JULY_23("2023-07"),
    OCTOBER_23("2023-10"),
    JANUARY_24("2024-01"),
    APRIL_24("2024-04"),
    JULY_24("2024-07"),
    OCTOBER_24("2024-10"),
    JANUARY_25("2025-01"),
    APRIL_25("2025-04"),
    JULY_25("2025-07"),
    OCTOBER_25("2025-10"),
    JANUARY_26("2026-01"),
    APRIL_26("2026-04"),
    JULY_26("2026-07"),
    OCTOBER_26("2026-10"),
    JANUARY_27("2027-01"),
    UNSTABLE("unstable");

    private final String version;

    ApiVersion(String version) {
        this.version = version;
    }

    public String getVersion() {
        return version;
    }

    @Override
    public String toString() {
        return version;
    }

    public static ApiVersion fromString(String version) {
        for (ApiVersion apiVersion : values()) {
            if (apiVersion.version.equals(version)) {
                return apiVersion;
            }
        }
        throw new IllegalArgumentException("Unknown API version: " + version);
    }

    public static final ApiVersion LATEST = OCTOBER_26;
    public static final ApiVersion RELEASE_CANDIDATE = JANUARY_27;
}