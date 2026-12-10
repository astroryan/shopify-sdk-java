package io.github.astroryan.commerce.contract;

import io.github.astroryan.commerce.api.Capability;
import io.github.astroryan.commerce.api.CapabilitySupport;
import io.github.astroryan.commerce.api.CommerceClient;
import io.github.astroryan.commerce.error.FieldError;
import io.github.astroryan.commerce.error.ValidationException;
import io.github.astroryan.commerce.extension.Extensions;
import io.github.astroryan.commerce.extension.ProductExtension;
import io.github.astroryan.commerce.model.CreateProduct;
import io.github.astroryan.commerce.model.CreateVariant;
import io.github.astroryan.commerce.model.Money;
import io.github.astroryan.commerce.model.Product;
import io.github.astroryan.commerce.model.ProductQuery;
import io.github.astroryan.commerce.model.UpdateProduct;
import io.github.astroryan.commerce.paging.Page;
import io.github.astroryan.commerce.spi.StoreFactCache;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

public abstract class ProductContract extends AbstractContract {

    @Test
    void createThenGetThenDelete() {
        String scenario = "product-create-get-delete";
        CommerceClient client = backend().client(scenario);
        assumeWritesAllowed();
        CreateProduct request = backend().sample(CreateProduct.class);
        if (refused(client, Capability.PRODUCT_CREATE, () -> client.products().create(request))) {
            return;
        }

        Product created = await(client.products().create(request));
        assertThat(created.id()).isNotBlank();
        assertThat(created.store()).isEqualTo(client.store());
        assertThat(created.title()).isEqualTo(request.title());
        assertThat(created.variants()).as("a product always shows at least one variant").isNotEmpty();
        assertOwnPlatformOnly(client, created.extensions());

        Product read = await(client.products().get(created.id()));
        assertThat(read).isNotNull();
        assertThat(read.id()).isEqualTo(created.id());
        assertThat(read.title()).isEqualTo(created.title());
        assertThat(read.variants()).isNotEmpty();

        await(client.products().delete(created.id()));
        assertThat(await(client.products().get(created.id()))).as("get after delete").isNull();
        backend().verifyRecordedRequests(scenario);
    }

    @Test
    void updateChangesOnlyTheFieldsThatAreSet() {
        String scenario = "product-update";
        CommerceClient client = backend().client(scenario);
        assumeWritesAllowed();
        CreateProduct request = backend().sample(CreateProduct.class);
        if (refused(client, Capability.PRODUCT_CREATE, () -> client.products().create(request))) {
            return;
        }
        Product created = await(client.products().create(request));
        String newTitle = created.title() + " updated";

        Product updated = await(client.products().update(created.id(), UpdateProduct.builder().title(newTitle).build()));
        assertThat(updated.id()).isEqualTo(created.id());
        assertThat(updated.title()).isEqualTo(newTitle);

        Product read = await(client.products().get(created.id()));
        assertThat(read.title()).isEqualTo(newTitle);
        assertThat(read.descriptionHtml()).isEqualTo(created.descriptionHtml());
        assertThat(read.status()).isEqualTo(created.status());

        await(client.products().delete(created.id()));
        backend().verifyRecordedRequests(scenario);
    }

    @Test
    void listReturnsProductsWithTheirVariants() {
        String scenario = "product-list";
        CommerceClient client = backend().client(scenario);
        if (refused(client, Capability.PRODUCT_LIST, () -> client.products().list(ProductQuery.builder().build()))) {
            return;
        }

        Page<Product> page = await(client.products().list(ProductQuery.builder().build()));
        assertThat(page.items()).isNotEmpty();
        assertThat(page.items()).extracting(Product::id).doesNotHaveDuplicates();
        assertThat(page.items()).allSatisfy(product -> {
            assertThat(product.id()).isNotBlank();
            assertThat(product.store()).isEqualTo(client.store());
            assertThat(product.variants()).isNotEmpty();
            assertOwnPlatformOnly(client, product.extensions());
        });
        backend().verifyRecordedRequests(scenario);
    }

    @Test
    void anExtensionOfAnotherPlatformIsIgnoredAndReported() {
        String scenario = "product-create-foreign-extension";
        CommerceClient client = backend().client(scenario);
        assumeWritesAllowed();
        ForeignExtension foreign = ForeignExtension.notOf(client.store().platform());
        CreateProduct sample = backend().sample(CreateProduct.class);
        CreateProduct request = withExtensions(sample, sample.extensions().with(foreign));
        if (refused(client, Capability.PRODUCT_CREATE, () -> client.products().create(request))) {
            return;
        }

        Product created = await(client.products().create(request));
        assertThat(backend().ignoredExtensions()).contains(ForeignExtension.class);
        assertThat(created.extension(ForeignExtension.class)).isEmpty();

        await(client.products().delete(created.id()));
        backend().verifyRecordedRequests(scenario);
    }

    @Test
    void aMissingRequiredExtensionFailsBeforeAnyRequest() {
        CommerceClient client = backend().client("product-create-missing-extension");
        CapabilitySupport support = client.capabilities().describe(Capability.PRODUCT_CREATE);
        Assumptions.assumeTrue(support.requiredExtension().isPresent(), "product creation requires no extension here");
        CreateProduct request = withExtensions(backend().sample(CreateProduct.class), Extensions.none());

        assertMissingExtensionRefused(support.requiredExtension().get(), () -> client.products().create(request));
    }

    /**
     * A price is in the store's currency. The amount of another currency is never written as if it
     * were the store's: the request fails on the price, and the product is not created. The adapter
     * may read the store's currency first, which the fixtures of the scenario hold; nothing else is sent.
     */
    @Test
    void aPriceInAnotherCurrencyIsRefusedBeforeTheWrite() {
        String scenario = "product-create-other-currency";
        CommerceClient client = backend().client(scenario);
        assumeWritesAllowed();
        CreateProduct request = pricedInAnotherCurrency(backend().sample(CreateProduct.class));
        if (refused(client, Capability.PRODUCT_CREATE, () -> client.products().create(request))) {
            return;
        }

        assertRefusedForItsPrice(client.products().create(request));
        backend().verifyRecordedRequests(scenario);
    }

    /**
     * The store's currency an adapter has read is trusted for five minutes
     * ({@code StoreFactCache.STORE_CURRENCY_MAX_AGE}): a second write with a price within that time
     * reads nothing again, and the first one after it reads the currency again before it decides.
     * The fixtures of the scenario hold the read twice.
     */
    @Test
    void theStoresCurrencyIsReadAgainForAWriteAfterFiveMinutes() {
        String scenario = "product-create-currency-reread";
        CommerceClient client = backend().client(scenario);
        assumeWritesAllowed();
        CreateProduct request = pricedInAnotherCurrency(backend().sample(CreateProduct.class));
        if (refused(client, Capability.PRODUCT_CREATE, () -> client.products().create(request))) {
            return;
        }

        assertRefusedForItsPrice(client.products().create(request));
        int forOneRead = backend().requestCount();

        backend().advanceClock(StoreFactCache.STORE_CURRENCY_MAX_AGE.minusSeconds(1));
        assertRefusedForItsPrice(client.products().create(request));
        assertThat(backend().requestCount()).as("requests while the currency read is younger than five minutes")
                .isEqualTo(forOneRead);

        backend().advanceClock(Duration.ofSeconds(1));
        assertRefusedForItsPrice(client.products().create(request));
        assertThat(backend().requestCount()).as("requests once the currency read is five minutes old")
                .isEqualTo(2 * forOneRead);
        backend().verifyRecordedRequests(scenario);
    }

    private static CreateProduct pricedInAnotherCurrency(CreateProduct sample) {
        CreateVariant priced = sample.variants().get(0);
        Money other = new Money(priced.price().amount(), priced.price().currency().equals("USD") ? "KRW" : "USD");
        return new CreateProduct(sample.title(), sample.descriptionHtml(), sample.handle(), sample.status(),
                sample.vendor(), sample.tags(), sample.options(),
                List.of(new CreateVariant(priced.sku(), priced.barcode(), other, priced.compareAtPrice(), priced.optionValues(),
                        priced.extensions(), priced.scope())),
                sample.images(), sample.extensions(), sample.scope());
    }

    private static void assertRefusedForItsPrice(Mono<Product> create) {
        Throwable failure = failureOf(create);
        assertThat(failure).isInstanceOf(ValidationException.class);
        assertThat(((ValidationException) failure).fieldErrors()).extracting(FieldError::field)
                .as("the refusal names the price").anyMatch(field -> field.endsWith("price"));
    }

    private static CreateProduct withExtensions(CreateProduct request, Extensions<ProductExtension> extensions) {
        return new CreateProduct(request.title(), request.descriptionHtml(), request.handle(), request.status(),
                request.vendor(), request.tags(), request.options(), request.variants(), request.images(), extensions,
                request.scope());
    }
}
