package io.github.astroryan.commerce.shoplineglobal.auth;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The expected signatures were computed outside the SDK, with Python's {@code hmac} module and the secret
 * {@code test-app-secret}: SHOPLINE's documentation gives the rules and no test vector.
 */
class ShoplineGlobalSignerTest {

    private final ShoplineGlobalSigner signer = new ShoplineGlobalSigner("test-app-secret");

    @Test
    void theSignatureIsHmacSha256InLowerCaseHex() {
        // RFC 4231, test case 2
        ShoplineGlobalSigner rfc = new ShoplineGlobalSigner("Jefe");
        assertThat(ShoplineGlobalSigner.hex(rfc.hmacSha256("what do ya want for nothing?".getBytes(StandardCharsets.UTF_8))))
            .isEqualTo("5bdcc146bf60754e6a042426089575c75a003f089d2739839dec58b964ec3843");
    }

    @Test
    void aGetRequestIsSignedOverItsParametersSortedByNameWithoutSign() {
        Map<String, String> callback = new LinkedHashMap<>();
        callback.put("timestamp", "1700000000000");
        callback.put("sign", "to-be-ignored");
        callback.put("handle", "acme");
        callback.put("appkey", "key");
        callback.put("code", "c0de");

        // HMAC of "appkey=key&code=c0de&handle=acme&timestamp=1700000000000"
        assertThat(signer.signQuery(callback)).isEqualTo("de862f2be5aed25b64906f3048ea018639d44acfaf62936b8d673a8ac8a06e68");
    }

    @Test
    void aGetRequestIsVerifiedByItsSignParameter() {
        Map<String, String> query = new LinkedHashMap<>();
        query.put("appkey", "key");
        query.put("code", "c0de");
        query.put("handle", "acme");
        query.put("timestamp", "1700000000000");
        assertThat(signer.verifyQuery(query)).as("no sign").isFalse();

        query.put("sign", "de862f2be5aed25b64906f3048ea018639d44acfaf62936b8d673a8ac8a06e68");
        assertThat(signer.verifyQuery(query)).isTrue();

        query.put("handle", "other");
        assertThat(signer.verifyQuery(query)).as("a changed parameter").isFalse();
    }

    @Test
    void aPostRequestIsSignedOverItsBodyFollowedByTheTimestamp() {
        // HMAC of {"code":"c0de"}1700000000000
        assertThat(signer.signBody("{\"code\":\"c0de\"}", "1700000000000"))
            .isEqualTo("2c9fd7d20aab6d090cbfbf4721eb32bbc98b02cdf0b1f8245582e17933598941");
    }
}
