package io.github.astroryan.commerce.shopify.integration;

import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.checkout.CheckoutBrandingInput;
import io.github.astroryan.commerce.shopify.model.collection.CollectionInput;
import io.github.astroryan.commerce.shopify.model.refund.RefundInput;
import io.github.astroryan.commerce.shopify.model.returns.ReturnDeclineReason;
import io.github.astroryan.commerce.shopify.model.storefront.cart.CartInput;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The seven services that selected {@code userErrors} and never read them: a mutation that Shopify
 * refuses must reach the caller as {@link ShopifyApiException} with Shopify's message, not as a
 * {@code NullPointerException} from an empty result.
 */
@DisplayName("User Errors Integration Tests")
public class UserErrorsIntegrationTest extends BaseIntegrationTest {

    private static final String STOREFRONT_TOKEN = "test-storefront-token";

    /** A mutation payload as Shopify returns it when it refuses the mutation: the object is null, userErrors is filled. */
    private void enqueueUserErrors(String mutation, String payloadField, String message) {
        enqueueJson("{\"data\":{\"" + mutation + "\":{\"" + payloadField + "\":null,"
            + "\"userErrors\":[{\"field\":[\"input\"],\"message\":\"" + message + "\"}]}}}");
    }

    private void assertUserErrorReachesCaller(Mono<?> call, String message) {
        StepVerifier.create(call)
            .expectErrorSatisfies(error -> assertThat(error)
                .isInstanceOf(ShopifyApiException.class)
                .hasMessageContaining(message))
            .verify(TIMEOUT);
        // A user error is final: the mutation is sent once
        assertThat(mockWebServer.getRequestCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("CollectionService: collectionCreate")
    void testCollectionCreate() {
        enqueueUserErrors("collectionCreate", "collection", "Title can't be blank");
        assertUserErrorReachesCaller(
            shopifyApi.getCollections().createCollection(shop, ACCESS_TOKEN, new CollectionInput()), "Title can't be blank");
    }

    @Test
    @DisplayName("CollectionService: collectionUpdate")
    void testCollectionUpdate() {
        enqueueUserErrors("collectionUpdate", "collection", "Collection does not exist");
        assertUserErrorReachesCaller(
            shopifyApi.getCollections().updateCollection(shop, ACCESS_TOKEN, "gid://shopify/Collection/1", new CollectionInput()),
            "Collection does not exist");
    }

    @Test
    @DisplayName("CollectionService: collectionDelete")
    void testCollectionDelete() {
        enqueueUserErrors("collectionDelete", "deletedCollectionId", "Collection does not exist");
        assertUserErrorReachesCaller(
            shopifyApi.getCollections().deleteCollection(shop, ACCESS_TOKEN, "gid://shopify/Collection/1"), "Collection does not exist");
    }

    @Test
    @DisplayName("CollectionService: collectionAddProducts")
    void testCollectionAddProducts() {
        enqueueUserErrors("collectionAddProducts", "collection", "Can't manually add products to a smart collection");
        assertUserErrorReachesCaller(
            shopifyApi.getCollections().addProductsToCollection(shop, ACCESS_TOKEN, "gid://shopify/Collection/1",
                List.of("gid://shopify/Product/1")),
            "Can't manually add products to a smart collection");
    }

    @Test
    @DisplayName("CollectionService: collectionRemoveProducts does not go on to read the collection")
    void testCollectionRemoveProducts() {
        enqueueUserErrors("collectionRemoveProducts", "job", "Can't manually remove products from a smart collection");
        assertUserErrorReachesCaller(
            shopifyApi.getCollections().removeProductsFromCollection(shop, ACCESS_TOKEN, "gid://shopify/Collection/1",
                List.of("gid://shopify/Product/1")),
            "Can't manually remove products from a smart collection");
    }

    @Test
    @DisplayName("CollectionService: publishablePublish")
    void testCollectionPublish() {
        enqueueUserErrors("publishablePublish", "publishable", "Publication does not exist");
        assertUserErrorReachesCaller(
            shopifyApi.getCollections().publishCollection(shop, ACCESS_TOKEN, "gid://shopify/Collection/1",
                List.of("gid://shopify/Publication/1")),
            "Publication does not exist");
    }

    @Test
    @DisplayName("ReturnService: returnApproveRequest")
    void testReturnApprove() {
        enqueueUserErrors("returnApproveRequest", "return", "Return is not in a requested state");
        assertUserErrorReachesCaller(
            shopifyApi.getReturns().approveReturn(shop, ACCESS_TOKEN, "gid://shopify/Return/1"), "Return is not in a requested state");
    }

    @Test
    @DisplayName("ReturnService: returnDeclineRequest")
    void testReturnDecline() {
        enqueueUserErrors("returnDeclineRequest", "return", "Return is not declinable");
        assertUserErrorReachesCaller(
            shopifyApi.getReturns().declineReturn(shop, ACCESS_TOKEN, "gid://shopify/Return/1", ReturnDeclineReason.OTHER, null),
            "Return is not declinable");
    }

    @Test
    @DisplayName("ReturnService: returnClose")
    void testReturnClose() {
        enqueueUserErrors("returnClose", "return", "Return cannot be closed");
        assertUserErrorReachesCaller(
            shopifyApi.getReturns().closeReturn(shop, ACCESS_TOKEN, "gid://shopify/Return/1"), "Return cannot be closed");
    }

    @Test
    @DisplayName("SubscriptionService: subscriptionContractPause")
    void testSubscriptionContractPause() {
        enqueueUserErrors("subscriptionContractPause", "contract", "Subscription contract is not active");
        assertUserErrorReachesCaller(
            shopifyApi.getSubscriptions().pauseSubscriptionContract(shop, ACCESS_TOKEN, "gid://shopify/SubscriptionContract/1"),
            "Subscription contract is not active");
    }

    @Test
    @DisplayName("SubscriptionService: subscriptionContractCancel")
    void testSubscriptionContractCancel() {
        enqueueUserErrors("subscriptionContractCancel", "contract", "Subscription contract is already cancelled");
        assertUserErrorReachesCaller(
            shopifyApi.getSubscriptions().cancelSubscriptionContract(shop, ACCESS_TOKEN, "gid://shopify/SubscriptionContract/1"),
            "Subscription contract is already cancelled");
    }

    @Test
    @DisplayName("CheckoutBrandingService: checkoutBrandingUpsert")
    void testCheckoutBrandingUpsert() {
        enqueueUserErrors("checkoutBrandingUpsert", "checkoutBranding", "Checkout profile does not exist");
        assertUserErrorReachesCaller(
            shopifyApi.getCheckoutBranding().upsertCheckoutBranding(shop, ACCESS_TOKEN, "gid://shopify/CheckoutProfile/1",
                new CheckoutBrandingInput()),
            "Checkout profile does not exist");
    }

    @Test
    @DisplayName("RefundService: refundCreate")
    void testRefundCreate() {
        enqueueUserErrors("refundCreate", "refund", "Refund amount exceeds the amount available to refund");
        assertUserErrorReachesCaller(
            shopifyApi.getRefunds().createRefund(shop, ACCESS_TOKEN, new RefundInput()),
            "Refund amount exceeds the amount available to refund");
    }

    @Test
    @DisplayName("TransactionService: orderCapture")
    void testOrderCapture() {
        enqueueUserErrors("orderCapture", "transaction", "The authorization has expired");
        assertUserErrorReachesCaller(
            shopifyApi.getTransactions().captureTransaction(shop, ACCESS_TOKEN, "gid://shopify/Order/1",
                "gid://shopify/OrderTransaction/1", "10.00"),
            "The authorization has expired");
    }

    @Test
    @DisplayName("StorefrontCartService: cartCreate")
    void testCartCreate() {
        enqueueUserErrors("cartCreate", "cart", "The merchandise with id gid://shopify/ProductVariant/1 does not exist.");
        assertUserErrorReachesCaller(
            shopifyApi.getStorefrontCart().createCart(shop, STOREFRONT_TOKEN, new CartInput()),
            "The merchandise with id gid://shopify/ProductVariant/1 does not exist.");
    }

    @Test
    @DisplayName("StorefrontCartService: cartDiscountCodesUpdate and cartNoteUpdate")
    void testCartUpdates() {
        enqueueUserErrors("cartDiscountCodesUpdate", "cart", "The specified cart does not exist.");
        assertUserErrorReachesCaller(
            shopifyApi.getStorefrontCart().updateDiscountCodes(shop, STOREFRONT_TOKEN, "gid://shopify/Cart/1", List.of("WINTER20")),
            "The specified cart does not exist.");

        enqueueUserErrors("cartNoteUpdate", "cart", "Note is too long");
        StepVerifier.create(shopifyApi.getStorefrontCart().updateNote(shop, STOREFRONT_TOKEN, "gid://shopify/Cart/1", "x"))
            .expectErrorSatisfies(error -> assertThat(error).isInstanceOf(ShopifyApiException.class).hasMessageContaining("Note is too long"))
            .verify(TIMEOUT);
    }
}
