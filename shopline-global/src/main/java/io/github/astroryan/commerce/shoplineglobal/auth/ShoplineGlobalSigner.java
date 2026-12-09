package io.github.astroryan.commerce.shoplineglobal.auth;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import java.util.StringJoiner;
import java.util.TreeMap;

/**
 * SHOPLINE global's request signature: HMAC-SHA256 with the app secret, written as lower-case hex.
 * The rules are those of the page "Generate and verify signatures" and its Go sample.
 */
public final class ShoplineGlobalSigner {

    /** The query parameter that carries the signature of a GET request. */
    public static final String SIGN = "sign";

    private static final String ALGORITHM = "HmacSHA256";

    private final byte[] secret;

    public ShoplineGlobalSigner(String appSecret) {
        this.secret = appSecret.getBytes(StandardCharsets.UTF_8);
    }

    /**
     * The signature of a GET request: the parameters without {@code sign}, sorted by name and joined as
     * {@code name=value&name=value}.
     *
     * @param parameters the query parameters, decoded
     */
    public String signQuery(Map<String, String> parameters) {
        StringJoiner source = new StringJoiner("&");
        new TreeMap<>(parameters).forEach((name, value) -> {
            if (!name.equals(SIGN)) {
                source.add(name + "=" + value);
            }
        });
        return hex(hmacSha256(source.toString().getBytes(StandardCharsets.UTF_8)));
    }

    /** Whether the {@code sign} parameter of a GET request SHOPLINE sent is the signature of the others. */
    public boolean verifyQuery(Map<String, String> parameters) {
        String sign = parameters.get(SIGN);
        return sign != null && sameText(sign, signQuery(parameters));
    }

    /**
     * The signature of a POST request: the body followed by the timestamp. It is sent in the header
     * {@code sign}, next to the header {@code timestamp}.
     *
     * @param body      the request body exactly as sent; empty for a request without one
     * @param timestamp milliseconds since the epoch, as text
     */
    public String signBody(String body, String timestamp) {
        return hex(hmacSha256((body + timestamp).getBytes(StandardCharsets.UTF_8)));
    }

    /** The raw HMAC-SHA256 of the data with the app secret; the webhook verifier compares it in two encodings. */
    public byte[] hmacSha256(byte[] data) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(new SecretKeySpec(secret, ALGORITHM));
            return mac.doFinal(data);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA256 is not available", e);
        }
    }

    public static String hex(byte[] bytes) {
        return HexFormat.of().formatHex(bytes);
    }

    /** Compares in constant time. */
    public static boolean sameText(String received, String expected) {
        return MessageDigest.isEqual(received.getBytes(StandardCharsets.UTF_8), expected.getBytes(StandardCharsets.UTF_8));
    }
}
