package io.github.astroryan.commerce.shopify.bulk;

import io.github.astroryan.commerce.json.CommerceJson;
import io.github.astroryan.commerce.shopify.admin.v2026_10.Product;
import io.github.astroryan.commerce.shopify.admin.v2026_10.ProductVariant;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The JSONL result of a bulk query, in the shape Shopify's bulk operations page shows. */
class BulkJsonlReaderTest {

    private static final String RESULT = """
        {"id":"gid://shopify/Product/1921569226808","title":"Board"}
        {"id":"gid://shopify/ProductVariant/19435458986040","title":"70","price":"10.00","__parentId":"gid://shopify/Product/1921569226808"}

        {"id":"gid://shopify/SomethingNew/1","__parentId":"gid://shopify/Product/1921569226808"}
        {"title":"no id selected"}
        """;

    private final BulkJsonlReader reader = new BulkJsonlReader(CommerceJson.mapper());

    @Test
    void eachLineIsReadIntoTheGeneratedTypeItsIdNames() {
        List<BulkJsonlReader.Line> lines;
        try (Stream<BulkJsonlReader.Line> stream = reader.lines(input(RESULT))) {
            lines = stream.toList();
        }

        assertThat(lines).hasSize(4);
        assertThat(lines.get(0).typeName()).isEqualTo("Product");
        assertThat(lines.get(0).parentId()).isNull();
        assertThat(lines.get(0).value()).isInstanceOfSatisfying(Product.class, product -> assertThat(product.title()).isEqualTo("Board"));
        assertThat(lines.get(1).parentId()).isEqualTo("gid://shopify/Product/1921569226808");
        assertThat(lines.get(1).value()).isInstanceOfSatisfying(ProductVariant.class,
            variant -> assertThat(variant.price()).isEqualTo(new BigDecimal("10.00")));
        // a type this SDK has no record for, and a line without an ID, keep their JSON
        assertThat(lines.get(2).value()).isNull();
        assertThat(lines.get(2).json().path("id").asText()).isEqualTo("gid://shopify/SomethingNew/1");
        assertThat(lines.get(3).typeName()).isNull();
        assertThat(lines.get(3).as(Product.class).title()).isEqualTo("no id selected");
    }

    @Test
    void theFileIsReadLazilyAndClosedWithTheStream() {
        AtomicBoolean closed = new AtomicBoolean();
        InputStream in = new ByteArrayInputStream((RESULT + "this line is not JSON\n").getBytes(StandardCharsets.UTF_8)) {
            @Override
            public void close() {
                closed.set(true);
            }
        };

        try (Stream<BulkJsonlReader.Line> stream = reader.lines(in)) {
            // the broken last line is never reached
            assertThat(stream.limit(2).map(BulkJsonlReader.Line::id)).hasSize(2);
        }

        assertThat(closed).isTrue();
        assertThatThrownBy(() -> reader.lines(input("not JSON")).toList()).isInstanceOf(UncheckedIOException.class);
    }

    private static InputStream input(String text) {
        return new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
    }
}
