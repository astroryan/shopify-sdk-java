package io.github.astroryan.commerce.shopify.graphql;

import io.github.astroryan.commerce.error.FieldError;
import io.github.astroryan.commerce.error.ValidationException;
import io.github.astroryan.commerce.graphql.Operation;
import io.github.astroryan.commerce.shopify.MockShopify;
import io.github.astroryan.commerce.shopify.admin.ShopifyAdminClient;
import io.github.astroryan.commerce.shopify.admin.v2026_10.AdminMutations;
import io.github.astroryan.commerce.shopify.storefront.ShopifyStorefrontAccess;
import io.github.astroryan.commerce.shopify.storefront.ShopifyStorefrontClient;
import io.github.astroryan.commerce.shopify.storefront.v2026_10.StorefrontMutations;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

/**
 * A mutation that Shopify refuses answers HTTP 200 with the reason in its payload. Every generated
 * mutation that has such a field selects it and fails with it: a caller cannot take a refused write
 * for a successful one (review findings 3 and 4, formerly held per service by hand).
 */
class MutationUserErrorsTest {

    private final MockShopify mock = new MockShopify().withToken("access-1");

    @AfterEach
    void close() {
        mock.close();
    }

    @Test
    void everyAdminMutationFailsWithTheUserErrorsOfItsPayload() {
        ShopifyAdminClient admin = mock.shopify.admin(MockShopify.STORE);

        int[] counts = verify(AdminMutations.class, admin::execute);

        // mutations with a user error field, the fields in all, mutations without one
        assertThat(counts).containsExactly(537, 542, 0);
    }

    @Test
    void everyStorefrontMutationFailsWithTheUserErrorsOfItsPayload() {
        ShopifyStorefrontClient storefront = mock.shopify.storefront(MockShopify.STORE, ShopifyStorefrontAccess.publicToken("public-1"));

        int[] counts = verify(StorefrontMutations.class, storefront::execute);

        assertThat(counts).containsExactly(41, 52, 0);
    }

    private int[] verify(Class<?> mutations, Function<Operation<?>, Mono<?>> execute) {
        int withErrors = 0;
        int fields = 0;
        int without = 0;
        List<String> silent = new ArrayList<>();
        Method[] factories = mutations.getDeclaredMethods();
        Arrays.sort(factories, Comparator.comparing(Method::getName));
        for (Method factory : factories) {
            if (!Modifier.isStatic(factory.getModifiers()) || !Modifier.isPublic(factory.getModifiers())
                    || !Operation.class.isAssignableFrom(factory.getReturnType())) {
                continue;
            }
            Operation<?> mutation = create(factory);
            assertThat(mutation.mutation()).as(factory.getName()).isTrue();
            if (mutation.userErrorFields().isEmpty()) {
                without++;
                continue;
            }
            withErrors++;
            for (String field : mutation.userErrorFields()) {
                fields++;
                // the selection that makes Shopify report the refusal is part of the document
                assertThat(mutation.request().document()).as(factory.getName()).contains(field + " {");
                mock.enqueueJson("{\"data\": {\"" + mutation.operationName() + "\": {\"" + field
                    + "\": [{\"field\": [\"input\", \"id\"], \"message\": \"refused by Shopify\"}]}}}");
                Throwable failure = catchThrowable(() -> execute.apply(create(factory)).block());
                if (!(failure instanceof ValidationException invalid)
                        || !invalid.fieldErrors().equals(List.of(new FieldError("input.id", "refused by Shopify", null)))
                        || !invalid.getMessage().contains(mutation.operationName())) {
                    silent.add(mutation.operationName() + "." + field + ": " + failure);
                }
            }
        }
        assertThat(silent).as("mutations that do not fail with the user errors of their payload").isEmpty();
        assertThat(mock.server.getRequestCount()).isEqualTo(fields);
        return new int[] {withErrors, fields, without};
    }

    /** The mutation with no argument set: what it sends does not matter here. */
    private static Operation<?> create(Method factory) {
        Object[] arguments = Arrays.stream(factory.getParameterTypes()).map(type -> {
            if (type == boolean.class) {
                return (Object) false;
            }
            if (type == int.class) {
                return (Object) 0;
            }
            if (type == long.class) {
                return (Object) 0L;
            }
            if (type == double.class) {
                return (Object) 0.0;
            }
            return null;
        }).toArray();
        try {
            return (Operation<?>) factory.invoke(null, arguments);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(factory.getName(), e);
        }
    }
}
