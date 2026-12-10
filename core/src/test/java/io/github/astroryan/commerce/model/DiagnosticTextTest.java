package io.github.astroryan.commerce.model;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** What is left of an address in the text of a record. */
class DiagnosticTextTest {

    private static String redacted(String text) {
        return DiagnosticText.withoutUrlSecrets(text);
    }

    @Test
    @DisplayName("An address keeps its scheme, host, port and path and loses its user information, query and fragment")
    void theFormsOfAnAddress() {
        Map<String, String> expected = Map.ofEntries(
            Map.entry("https://example.test/a/b.png", "https://example.test/a/b.png"),
            Map.entry("https://example.test", "https://example.test"),
            Map.entry("https://example.test:8443/a?token=S3CRET", "https://example.test:8443/a?***"),
            Map.entry("https://example.test/a?token=S3CRET&x=1#S3CRET", "https://example.test/a?***"),
            Map.entry("https://example.test/a#S3CRET", "https://example.test/a?***"),
            Map.entry("https://example.test?token=S3CRET", "https://example.test?***"),
            Map.entry("https://example.test/a?", "https://example.test/a?***"),
            Map.entry("https://user:S3CRET@example.test/a", "https://example.test/a"),
            Map.entry("https://S3CRET@example.test/a?b=S3CRET", "https://example.test/a?***"),
            Map.entry("https://user:S3C@RET@example.test/a", "https://example.test/a"),
            Map.entry("http://[2001:db8::1]:8080/a?token=S3CRET", "http://[2001:db8::1]:8080/a?***"),
            Map.entry("s3://bucket/key?versionId=S3CRET", "s3://bucket/key?***"),
            Map.entry("https://example.test/a?ids=1,2,S3CRET&list=[S3CRET]&x=(S3CRET);S3CRET", "https://example.test/a?***"),
            Map.entry("https://example.test/a?next=https://other.test/b?token=S3CRET", "https://example.test/a?***"),
            Map.entry("https://example.test/a%20b/c?sig=S3CRET%2F", "https://example.test/a%20b/c?***"));

        expected.forEach((address, text) -> {
            assertThat(redacted(address)).as(address).isEqualTo(text);
            assertThat(redacted(URI.create(address.replace("S3C@RET", "S3C%40RET").replace("[S3CRET]", "%5BS3CRET%5D")).toString()))
                .as("as a URI: " + address).doesNotContain("S3CRET", "S3C");
        });
    }

    @Test
    @DisplayName("Addresses inside text are cut down where they stand, and the text around them stays")
    void addressesInsideText() {
        assertThat(redacted("See https://example.test/a?token=S3CRET and https://u:S3CRET@other.test/b?x=S3CRET for more"))
            .isEqualTo("See https://example.test/a?*** and https://other.test/b?*** for more");
        assertThat(redacted("<a href=\"https://example.test/a?token=S3CRET\">a</a><img src='https://example.test/i.png?sig=S3CRET'>"))
            .isEqualTo("<a href=\"https://example.test/a?***\">a</a><img src='https://example.test/i.png?***'>");
        assertThat(redacted("{\"url\":\"https://example.test/a?token=S3CRET\",\"n\":1}"))
            .isEqualTo("{\"url\":\"https://example.test/a?***\",\"n\":1}");
        // The text of a list, a map and a record: the punctuation after an address is not part of it
        assertThat(redacted(List.of("https://example.test/a?t=S3CRET", "https://example.test/b?t=S3CRET").toString()))
            .isEqualTo("[https://example.test/a?***, https://example.test/b?***]");
        assertThat(redacted(Map.of("k", "https://example.test/a?t=S3CRET").toString())).isEqualTo("{k=https://example.test/a?***}");
        assertThat(redacted("Outer[inner=Inner[url=https://example.test/a?t=S3CRET], other=1]"))
            .isEqualTo("Outer[inner=Inner[url=https://example.test/a?***], other=1]");
        assertThat(redacted("(https://example.test/a?t=S3CRET); next")).isEqualTo("(https://example.test/a?***); next");
        assertThat(redacted("line one https://example.test/a?t=S3CRET\nline two")).isEqualTo("line one https://example.test/a?***\nline two");
    }

    @Test
    @DisplayName("Text without an address is not changed")
    void textWithoutAnAddress() {
        for (String text : new String[] {"", "Board", "Is it in stock? Yes #1", "a@b.example", "12:30 // lunch?", "gid://shopify/Product/1",
            "mailto:someone@example.test?subject=hello", "a ://b?c", "C:\\files\\a?b"}) {
            assertThat(redacted(text)).isEqualTo(text);
        }
        assertThat(redacted(null)).isNull();
    }

    @Test
    @DisplayName("A record's text is the text records have by default, with its addresses cut down")
    void theTextOfARecord() {
        record Plain(String name, Integer count, List<String> tags) {
        }

        Plain plain = new Plain("Board", 3, List.of("a", "b"));
        Location location = new Location("1", "Main");
        Money money = Money.of("12.50", "KRW");

        // The same text as the default for a record without an address
        assertThat(location.toString()).isEqualTo("Location[id=1, name=Main]");
        assertThat(money.toString()).isEqualTo("Money[amount=12.50, currency=KRW]");
        assertThat(DiagnosticText.of(new Location(null, "https://u:S3CRET@example.test/a?t=S3CRET")))
            .isEqualTo("Location[id=null, name=https://example.test/a?***]");
        // Also for a record that is not public, and with a null
        assertThat(DiagnosticText.of(plain)).isEqualTo(plain.toString()).isEqualTo("Plain[name=Board, count=3, tags=[a, b]]");
        assertThat(DiagnosticText.of(new Plain(null, null, null))).isEqualTo("Plain[name=null, count=null, tags=null]");
    }
}
