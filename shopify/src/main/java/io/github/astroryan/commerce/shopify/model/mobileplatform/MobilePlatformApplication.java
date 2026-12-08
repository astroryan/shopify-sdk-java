package io.github.astroryan.commerce.shopify.model.mobileplatform;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

import java.util.List;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class MobilePlatformApplication {
    private String id;
    private List<String> androidSha256CertFingerprints;
    private String androidPackageName;
    private String appStoreAppUrl;
    private String iosBundleId;
    private String universalLinksAppId;
}
