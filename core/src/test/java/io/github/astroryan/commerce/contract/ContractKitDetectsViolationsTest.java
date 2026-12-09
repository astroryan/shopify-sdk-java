package io.github.astroryan.commerce.contract;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.api.CommerceClient;
import io.github.astroryan.commerce.contract.fake.FakeBackend;
import io.github.astroryan.commerce.contract.fake.FakeCommerceClient.Profile;
import io.github.astroryan.commerce.contract.fake.FakeProductExtension;
import io.github.astroryan.commerce.model.CreateProduct;
import io.github.astroryan.commerce.model.OrderQuery;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The contract scenarios fail for an adapter that breaks a rule. Each test wraps the fake adapter so
 * that it breaks exactly one rule, and runs the scenario that must catch it.
 */
class ContractKitDetectsViolationsTest {

    /** Changes the arguments or the result of one operation, named like {@code ProductOperations.get}. */
    private interface Fault {
        Object apply(String operation, Object target, Method method, Object[] args) throws Throwable;
    }

    @Test
    void theUnchangedFakePassesTheScenariosUsedHere() {
        ContractBackend backend = new FakeBackend(Platform.CAFE24, Profile.RESTRICTED);

        assertThatCode(() -> errors(backend).getOfAMissingProductIsEmpty()).doesNotThrowAnyException();
        assertThatCode(() -> products(backend).anExtensionOfAnotherPlatformIsIgnoredAndReported()).doesNotThrowAnyException();
        assertThatCode(() -> products(backend).aMissingRequiredExtensionFailsBeforeAnyRequest()).doesNotThrowAnyException();
        assertThatCode(() -> orders(backend).createdBeforeIsAppliedOrRefused()).doesNotThrowAnyException();
        assertThatCode(() -> capabilities(backend).everyUnsupportedOperationIsRefusedBeforeAnyRequest()).doesNotThrowAnyException();
    }

    @Test
    void getThatFailsForAMissingResourceIsCaught() {
        ContractBackend backend = faulty(Profile.FULL, "ProductOperations.get", (operation, target, method, args) ->
                ((Mono<?>) method.invoke(target, args)).switchIfEmpty(Mono.error(new IllegalStateException("not found"))));

        assertThatThrownBy(() -> errors(backend).getOfAMissingProductIsEmpty()).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void getOfAMissingVariantThatFailsOrAnswersWithAnotherVariantIsCaught() {
        ContractBackend failing = faulty(Profile.FULL, "VariantOperations.get", (operation, target, method, args) ->
                ((Mono<?>) method.invoke(target, args)).switchIfEmpty(Mono.error(new IllegalStateException("not found"))));
        ContractBackend another = faulty(Profile.FULL, "VariantOperations.get", (operation, target, method, args) ->
                method.invoke(target, args[0], "variant-1"));

        assertThatCode(() -> errors(new FakeBackend(Platform.CAFE24, Profile.FULL)).getOfAMissingVariantOfAnExistingProductIsEmpty())
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> errors(failing).getOfAMissingVariantOfAnExistingProductIsEmpty())
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> errors(another).getOfAMissingVariantOfAnExistingProductIsEmpty())
                .isInstanceOf(AssertionError.class);
    }

    @Test
    void aForeignExtensionThatIsNotReportedIsCaught() {
        ContractBackend silent = new Delegating(new FakeBackend(Platform.SHOPIFY, Profile.FULL)) {
            @Override
            public List<Class<?>> ignoredExtensions() {
                return List.of();
            }
        };

        assertThatThrownBy(() -> products(silent).anExtensionOfAnotherPlatformIsIgnoredAndReported())
                .isInstanceOf(AssertionError.class);
    }

    @Test
    void aMissingRequiredExtensionThatIsNotRefusedIsCaught() {
        ContractBackend backend = faulty(Profile.RESTRICTED, "ProductOperations.create", (operation, target, method, args) -> {
            CreateProduct request = (CreateProduct) args[0];
            CreateProduct repaired = new CreateProduct(request.title(), request.descriptionHtml(), request.handle(),
                    request.status(), request.vendor(), request.tags(), request.options(), request.variants(),
                    request.images(), request.extensions().isEmpty()
                    ? request.extensions().with(new FakeProductExtension(Platform.CAFE24, "guessed")) : request.extensions(),
                    request.scope());
            return method.invoke(target, repaired);
        });

        assertThatThrownBy(() -> products(backend).aMissingRequiredExtensionFailsBeforeAnyRequest())
                .isInstanceOf(AssertionError.class);
    }

    @Test
    void aFilterThatIsIgnoredIsCaught() {
        ContractBackend backend = faulty(Profile.FULL, "OrderOperations.list", (operation, target, method, args) ->
                method.invoke(target, OrderQuery.builder().build()));

        assertThatThrownBy(() -> orders(backend).createdBeforeIsAppliedOrRefused()).isInstanceOf(AssertionError.class);
    }

    @Test
    void anUnsupportedOperationThatDoesNotFailIsCaught() {
        ContractBackend backend = faulty(Profile.RESTRICTED, "InventoryOperations.locations",
                (operation, target, method, args) -> Flux.empty());

        assertThatThrownBy(() -> capabilities(backend).everyUnsupportedOperationIsRefusedBeforeAnyRequest())
                .isInstanceOf(AssertionError.class);
    }

    private static ContractBackend faulty(Profile profile, String operation, Fault fault) {
        return new Delegating(new FakeBackend(Platform.CAFE24, profile)) {
            @Override
            public CommerceClient client(String scenario) {
                CommerceClient client = super.client(scenario);
                return proxy(CommerceClient.class, (proxy, method, args) -> {
                    Object result = invoke(method, client, args);
                    Class<?> type = method.getReturnType();
                    if (!type.getSimpleName().endsWith("Operations")) {
                        return result;
                    }
                    return proxy(type, (operations, called, arguments) ->
                            (type.getSimpleName() + "." + called.getName()).equals(operation)
                                    ? fault.apply(operation, result, called, arguments)
                                    : invoke(called, result, arguments));
                });
            }
        };
    }

    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, handler));
    }

    private static Object invoke(Method method, Object target, Object[] args) throws Throwable {
        try {
            return method.invoke(target, args);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }

    private static ErrorContract errors(ContractBackend backend) {
        return new ErrorContract() {
            @Override
            protected ContractBackend backend() {
                return backend;
            }
        };
    }

    private static ProductContract products(ContractBackend backend) {
        return new ProductContract() {
            @Override
            protected ContractBackend backend() {
                return backend;
            }
        };
    }

    private static OrderContract orders(ContractBackend backend) {
        return new OrderContract() {
            @Override
            protected ContractBackend backend() {
                return backend;
            }
        };
    }

    private static CapabilityContract capabilities(ContractBackend backend) {
        return new CapabilityContract() {
            @Override
            protected ContractBackend backend() {
                return backend;
            }
        };
    }

    private static class Delegating implements ContractBackend {

        private final ContractBackend delegate;

        Delegating(ContractBackend delegate) {
            this.delegate = delegate;
        }

        @Override
        public CommerceClient client(String scenario) {
            return delegate.client(scenario);
        }

        @Override
        public <T> T sample(Class<T> requestType) {
            return delegate.sample(requestType);
        }

        @Override
        public String seedId(Seed seed) {
            return delegate.seedId(seed);
        }

        @Override
        public String missingId(Seed kind) {
            return delegate.missingId(kind);
        }

        @Override
        public int requestCount() {
            return delegate.requestCount();
        }

        @Override
        public List<Class<?>> ignoredExtensions() {
            return delegate.ignoredExtensions();
        }

        @Override
        public void verifyRecordedRequests(String scenario) {
            delegate.verifyRecordedRequests(scenario);
        }
    }
}
