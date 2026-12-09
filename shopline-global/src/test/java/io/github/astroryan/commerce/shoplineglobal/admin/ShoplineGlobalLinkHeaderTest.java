package io.github.astroryan.commerce.shoplineglobal.admin;

import io.github.astroryan.commerce.http.RestResponse;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The header values are those of SHOPLINE's page "Paging mechanism" and of the OpenAPI file's example. */
class ShoplineGlobalLinkHeaderTest {

    private static final String BASE = "https://example.myshopline.com/admin/openapi/v20260901/products/products.json";
    private static final String NEXT = "eyJzaW5jZUlkIjoiMTYwNTc1OTAxNTM4OTA4Mjk1MjExMTI3ODgiLCJkaXJlY3Rpb24iOiJuZXh0IiwibGltaXQiOjF9";
    private static final String PREVIOUS = "eyJzaW5jZUlkIjoiMTYwNTc1OTAxNTM4OTA4Mjk1MjExMTI3ODgiLCJkaXJlY3Rpb24iOiJwcmUiLCJsaW1pdCI6MX0=";

    private static RestResponse<Void> response(String name, String link) {
        return new RestResponse<>(200, link == null ? Map.of() : Map.of(name, List.of(link)), null);
    }

    @Test
    void theFirstPageHasOnlyANextLink() {
        RestResponse<Void> response = response("link", "<" + BASE + "?limit=1&page_info=" + NEXT + ">; rel=\"next\"");

        assertThat(ShoplineGlobalLinkHeader.nextPageInfo(response)).isEqualTo(NEXT);
        assertThat(ShoplineGlobalLinkHeader.previousPageInfo(response)).isNull();
    }

    @Test
    void aMiddlePageHasBothLinksInAnyOrderAndSpacing() {
        // With a space after the comma (the paging page) and without (the OpenAPI file's example)
        RestResponse<Void> spaced = response("Link", "<" + BASE + "?limit=1&page_info=" + NEXT + ">; rel=\"next\", <"
            + BASE + "?limit=1&page_info=" + PREVIOUS + ">; rel=\"previous\"");
        RestResponse<Void> tight = response("link", "<" + BASE + "?limit=20&page_info=" + PREVIOUS + ">; rel=\"previous\",<"
            + BASE + "?page_info=" + NEXT + "&limit=20>;rel=\"next\"");

        assertThat(ShoplineGlobalLinkHeader.nextPageInfo(spaced)).isEqualTo(NEXT);
        assertThat(ShoplineGlobalLinkHeader.previousPageInfo(spaced)).isEqualTo(PREVIOUS);
        assertThat(ShoplineGlobalLinkHeader.nextPageInfo(tight)).isEqualTo(NEXT);
        assertThat(ShoplineGlobalLinkHeader.previousPageInfo(tight)).isEqualTo(PREVIOUS);
    }

    @Test
    void theLastPageHasNoNextLinkOrNoHeader() {
        assertThat(ShoplineGlobalLinkHeader.nextPageInfo(response("link", null))).isNull();
        assertThat(ShoplineGlobalLinkHeader.nextPageInfo(
            response("link", "<" + BASE + "?page_info=" + PREVIOUS + ">; rel=\"prev\""))).isNull();
        assertThat(ShoplineGlobalLinkHeader.previousPageInfo(
            response("link", "<" + BASE + "?page_info=" + PREVIOUS + ">; rel=\"prev\""))).isEqualTo(PREVIOUS);
    }

    @Test
    void anEncodedCursorIsDecoded() {
        assertThat(ShoplineGlobalLinkHeader.pageInfo("<" + BASE + "?page_info=abc%3D%3D&limit=5>; rel=\"next\"", "next")).isEqualTo("abc==");
    }
}
