package io.github.astroryan.commerce.cafe24.auth;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Base64;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * The signature of the request with which Cafe24 opens an app from the mall admin: the parameters
 * other than {@code hmac}, sorted by name into a URL-encoded query string, signed with HMAC-SHA256
 * and written as Base64.
 *
 * Not confirmed with a real mall: that the key is the client secret (the documentation's wording
 * is garbled) and how a space is encoded. Both are decided here and nowhere else.
 */
final class Cafe24AppLaunch {

    static final String SIGNATURE_PARAMETER = "hmac";

    private Cafe24AppLaunch() {
    }

    static String signature(String clientSecret, Map<String, String> parameters) {
        String message = new TreeMap<>(parameters).entrySet().stream()
            .filter(parameter -> !parameter.getKey().equals(SIGNATURE_PARAMETER))
            .map(parameter -> parameter.getKey() + "=" + URLEncoder.encode(parameter.getValue(), StandardCharsets.UTF_8))
            .collect(Collectors.joining("&"));
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(clientSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return Base64.getEncoder().encodeToString(mac.doFinal(message.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
