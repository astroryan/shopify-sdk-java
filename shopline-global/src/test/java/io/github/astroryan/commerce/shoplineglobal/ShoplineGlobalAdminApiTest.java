package io.github.astroryan.commerce.shoplineglobal;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.auth.StoreToken;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.http.RestResponse;
import io.github.astroryan.commerce.shoplineglobal.admin.ShoplineGlobalLinkHeader;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.ShoplineGlobalAdminApi;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.api.CustomerAddressApi.DeleteACustomerAddress20Request;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.api.PaymentsAppApiApi.PaymentSuccessfulNoticeRequest;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.api.ProductApi.CreateAProductRequest;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.api.ProductApi.DeleteAProductRequest;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.api.ProductApi.GetProductsRequest;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.api.ProductApi.UpdateAProductRequest;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.CreateAProductBody;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.CreateAProductBodyProduct;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.CreateAProductResponse;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.GetProductsResponse;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.UpdateAProductBody;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.UpdateAProductBodyProduct;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.UpdateAProductResponse;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The generated Admin REST client, obtained from the entry class and called against a mock server: one
 * call per verb, the paths the normaliser rules repaired, and the hand-written pipeline around them.
 * Response bodies are shaped after the examples of the reference pages; none comes from a real store.
 */
class ShoplineGlobalAdminApiTest extends MockStoreTest {

    private static final String ID = "16070259818748421542564095";

    private ShoplineGlobalAdminApi api() {
        return shoplineGlobal.admin(STORE);
    }

    @Test
    void allOperationsOfTheSpecificationAreGenerated() throws Exception {
        int apiClasses = 0;
        int operations = 0;
        for (Method accessor : ShoplineGlobalAdminApi.class.getDeclaredMethods()) {
            if (accessor.getParameterCount() == 0 && accessor.getReturnType().getSimpleName().endsWith("Api")) {
                apiClasses++;
                operations += (int) Arrays.stream(accessor.getReturnType().getDeclaredMethods())
                    .filter(method -> method.getName().endsWith("WithResponse")).count();
            }
        }
        // The stored file has 65 tags and 446 operations, each with one tag
        assertThat(apiClasses).isEqualTo(65);
        assertThat(operations).isEqualTo(446);
    }

    @Test
    void getReadsATypedListWithTheBearerTokenAndTheNextPageFromTheLinkHeader() throws Exception {
        storeToken("token-1");
        String next = baseUrl + "/admin/openapi/v20260901/products/products.json?limit=2&page_info=eyJuZXh0IjoxfQ%3D%3D";
        server.enqueue(json(200, "{\"products\":[{\"id\":\"" + ID + "\",\"title\":\"Shirt\",\"tags\":\"a, b\","
            + "\"variants\":[{\"id\":\"18070259818753958024324095\",\"price\":\"100.00\",\"option4\":\"XL\"}],\"future_field\":1}]}")
            .setHeader("link", "<" + next + ">; rel=\"next\"").setHeader("traceId", "trace-1"));

        RestResponse<GetProductsResponse> response = api().product()
            .getProductsWithResponse(GetProductsRequest.builder().limit("2").status("active").build()).block(TIMEOUT);

        RecordedRequest request = takeRequest();
        assertThat(request.getMethod()).isEqualTo("GET");
        assertThat(request.getPath()).isEqualTo("/admin/openapi/v20260901/products/products.json?limit=2&status=active");
        assertThat(request.getHeader("Authorization")).isEqualTo("Bearer token-1");
        assertThat(request.getHeader("sign")).as("data calls are not signed").isNull();
        assertThat(response.body().getProducts()).hasSize(1);
        assertThat(response.body().getProducts().get(0).getId()).isEqualTo(ID);
        assertThat(response.body().getProducts().get(0).getTags()).isEqualTo("a, b");
        assertThat(response.body().getProducts().get(0).getVariants().get(0).getPrice()).isEqualTo("100.00");
        assertThat(response.body().getProducts().get(0).getVariants().get(0).getOption4()).isEqualTo("XL");
        assertThat(response.header("traceId")).isEqualTo("trace-1");
        assertThat(ShoplineGlobalLinkHeader.nextPageInfo(response)).isEqualTo("eyJuZXh0IjoxfQ==");
        assertThat(ShoplineGlobalLinkHeader.previousPageInfo(response)).isNull();
    }

    @Test
    void postSendsTheBodyWithoutNullFields() throws Exception {
        storeToken("token-1");
        server.enqueue(json(200, "{\"product\":{\"id\":\"" + ID + "\",\"title\":\"sdk-contract-shirt\"}}"));

        CreateAProductResponse created = api().product().createAProduct(CreateAProductRequest.builder()
            .body(CreateAProductBody.builder().product(CreateAProductBodyProduct.builder()
                .title("sdk-contract-shirt").tags(List.of("a", "b")).build()).build()).build()).block(TIMEOUT);

        RecordedRequest request = takeRequest();
        assertThat(request.getMethod()).isEqualTo("POST");
        assertThat(request.getPath()).isEqualTo("/admin/openapi/v20260901/products/products.json");
        assertThat(request.getHeader("Content-Type")).startsWith("application/json");
        assertThat(request.getBody().readUtf8()).isEqualTo("{\"product\":{\"tags\":[\"a\",\"b\"],\"title\":\"sdk-contract-shirt\"}}");
        assertThat(created.getProduct().getId()).isEqualTo(ID);
    }

    @Test
    void putSendsThePathParameterAndTheBody() throws Exception {
        storeToken("token-1");
        server.enqueue(json(200, "{\"product\":{\"id\":\"" + ID + "\",\"title\":\"New\"}}"));

        UpdateAProductResponse updated = api().product().updateAProduct(UpdateAProductRequest.builder().productId(ID)
            .body(UpdateAProductBody.builder().product(UpdateAProductBodyProduct.builder().title("New").build()).build())
            .build()).block(TIMEOUT);

        RecordedRequest request = takeRequest();
        assertThat(request.getMethod()).isEqualTo("PUT");
        assertThat(request.getPath()).isEqualTo("/admin/openapi/v20260901/products/" + ID + ".json");
        assertThat(request.getBody().readUtf8()).isEqualTo("{\"product\":{\"title\":\"New\"}}");
        assertThat(updated.getProduct().getTitle()).isEqualTo("New");
    }

    @Test
    void deleteCompletesEmpty() throws Exception {
        storeToken("token-1");
        server.enqueue(new MockResponse().setResponseCode(200));

        Object result = api().product().deleteAProduct(DeleteAProductRequest.builder().productId(ID).build()).block(TIMEOUT);

        RecordedRequest request = takeRequest();
        assertThat(request.getMethod()).isEqualTo("DELETE");
        assertThat(request.getPath()).isEqualTo("/admin/openapi/v20260901/products/" + ID + ".json");
        assertThat(result).isNull();
    }

    @Test
    void aPathParameterTheSpecificationMisnamedFillsTheVariableOfThePath() throws Exception {
        storeToken("token-1");
        server.enqueue(new MockResponse().setResponseCode(200));

        // The stored file declares the path parameter "id" for the variable {customer_id}
        api().customerAddress().deleteACustomerAddress20(DeleteACustomerAddress20Request.builder()
            .customerId("4201057495").addressId("SL201UA592875161232815849").build()).block(TIMEOUT);

        assertThat(takeRequest().getPath())
            .isEqualTo("/admin/openapi/v20260901/customers/4201057495/addresses/SL201UA592875161232815849.json");
    }

    @Test
    void anOperationOfThePaymentsAppServerGoesToItsOwnBasePath() throws Exception {
        storeToken("token-1");
        server.enqueue(new MockResponse().setResponseCode(200));

        // The body and its five members are required by the specification; a request without them is not built
        assertThatThrownBy(() -> PaymentSuccessfulNoticeRequest.builder().channelId("ch-1").paymentMethod("card").build())
            .isInstanceOf(NullPointerException.class).hasMessageContaining("body");
        api().paymentsAppApi().paymentSuccessfulNotice(PaymentSuccessfulNoticeRequest.builder()
            .channelId("ch-1").paymentMethod("card")
            .body(io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.PaymentSuccessfulNoticeBody.builder()
                .channelOrderTransactionId("ch-tx-1").orderTransactionId("tx-1").amount("1000").currency("USD").status("SUCCEEDED")
                .build())
            .build()).block(TIMEOUT);

        assertThat(takeRequest().getPath()).isEqualTo("/payments_apps/openapi/v20260901/payment/notify/ch-1/card/pay.json");
    }

    @Test
    void anErrorCarriesShoplinesTextStatusAndTraceId() {
        storeToken("token-1");
        server.enqueue(json(404, "{\"errors\":\"The product does not exist.\"}").setHeader("traceId", "trace-404"));

        assertThatThrownBy(() -> api().product().deleteAProduct(DeleteAProductRequest.builder().productId("1").build()).block(TIMEOUT))
            .isInstanceOfSatisfying(CommerceException.class, e -> {
                assertThat(e.kind()).isEqualTo(ErrorKind.NOT_FOUND);
                assertThat(e.httpStatus()).isEqualTo(404);
                assertThat(e.getMessage()).contains("The product does not exist.");
                assertThat(e.requestId()).isEqualTo("trace-404");
                assertThat(e.store()).isEqualTo(STORE);
            });
    }

    @Test
    void aTokenAboutToExpireIsRefreshedBeforeTheCall() throws Exception {
        runtime.tokenStore().save(STORE, new StoreToken("old-token", Instant.now().plusSeconds(60), null, null, null)).block(TIMEOUT);
        server.enqueue(json(200, tokenEnvelope("new-token", "2030-01-02T03:04:05.678+00:00")));
        server.enqueue(json(200, "{\"products\":[]}"));

        api().product().getProducts(GetProductsRequest.builder().build()).block(TIMEOUT);

        assertThat(takeRequest().getPath()).isEqualTo("/admin/oauth/token/refresh");
        assertThat(takeRequest().getHeader("Authorization")).isEqualTo("Bearer new-token");
        assertThat(runtime.tokenStore().load(STORE).block(TIMEOUT).accessToken()).isEqualTo("new-token");
    }

    @Test
    void aRejectedTokenIsRefreshedOnceAndTheCallIsSentAgain() throws Exception {
        storeToken("stale-token");
        server.enqueue(json(401, "{\"errors\":\"ACCESS_TOKEN_IS_EXPIRED\"}"));
        server.enqueue(json(200, tokenEnvelope("new-token", "2030-01-02T03:04:05.678+00:00")));
        server.enqueue(json(200, "{\"product\":{\"id\":\"" + ID + "\"}}"));

        api().product().createAProduct(CreateAProductRequest.builder().body(CreateAProductBody.builder().build()).build())
            .block(TIMEOUT);

        assertThat(takeRequest().getHeader("Authorization")).isEqualTo("Bearer stale-token");
        assertThat(takeRequest().getPath()).isEqualTo("/admin/oauth/token/refresh");
        RecordedRequest again = takeRequest();
        assertThat(again.getMethod()).isEqualTo("POST");
        assertThat(again.getHeader("Authorization")).isEqualTo("Bearer new-token");
    }

    @Test
    void aThrottledWriteIsSentAgainAndAWriteAnsweredWith502IsNot() {
        storeToken("token-1");
        server.enqueue(json(429, "{\"errors\":\"Too many request\"}"));
        server.enqueue(json(200, "{\"product\":{\"id\":\"" + ID + "\"}}"));
        server.enqueue(json(502, "{\"errors\":\"bad gateway\"}"));
        CreateAProductRequest request = CreateAProductRequest.builder().body(CreateAProductBody.builder().build()).build();

        assertThat(api().product().createAProduct(request).block(TIMEOUT).getProduct().getId()).isEqualTo(ID);
        assertThat(server.getRequestCount()).isEqualTo(2);

        assertThatThrownBy(() -> api().product().createAProduct(request).block(TIMEOUT))
            .isInstanceOfSatisfying(CommerceException.class, e -> assertThat(e.kind()).isEqualTo(ErrorKind.SERVER));
        assertThat(server.getRequestCount()).isEqualTo(3);
    }

    @Test
    void aStoreOfShoplineAsiaOrAnotherPlatformIsRefused() {
        assertThatThrownBy(() -> shoplineGlobal.admin(StoreRef.of(Platform.SHOPLINE_GLOBAL, "acme.shoplineapp.com")))
            .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("shopline-asia").hasMessageContaining("ShoplineAsia");
        assertThatThrownBy(() -> shoplineGlobal.adminGraphQl(StoreRef.of(Platform.SHOPLINE_ASIA, "5f1e9a0c8b7d6e5f4a3b2c1d")))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> shoplineGlobal.admin(StoreRef.of(Platform.SHOPLINE_GLOBAL, "acme.myshopline.com")))
            .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("handle");
    }
}
