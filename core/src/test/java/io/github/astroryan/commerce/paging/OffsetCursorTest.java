package io.github.astroryan.commerce.paging;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OffsetCursorTest {

    @Test
    void anOffsetAloneSurvivesTheRoundTrip() {
        OffsetCursor cursor = OffsetCursor.of(200);

        assertThat(OffsetCursor.decode(cursor.encode())).isEqualTo(cursor);
        assertThat(OffsetCursor.decode(cursor.encode()).windowStart()).isNull();
        assertThat(OffsetCursor.decode(cursor.encode()).windowEnd()).isNull();
    }

    @Test
    void anOffsetWithADateWindowSurvivesTheRoundTrip() {
        OffsetCursor cursor = new OffsetCursor(7900, "2026-09-01T00:00:00+09:00", "2026-11-30T23:59:59+09:00");

        assertThat(OffsetCursor.decode(cursor.encode())).isEqualTo(cursor);
    }

    @Test
    void aKeysetWithOnlyALowerBoundSurvivesTheRoundTrip() {
        OffsetCursor cursor = new OffsetCursor(0, "128", null);

        assertThat(OffsetCursor.decode(cursor.encode())).isEqualTo(cursor);
    }

    @Test
    void windowBoundsMayHoldAnyCharacter() {
        OffsetCursor cursor = new OffsetCursor(Long.MAX_VALUE, "a.b|c d/+=é한", ".");

        assertThat(OffsetCursor.decode(cursor.encode())).isEqualTo(cursor);
    }

    @Test
    void theEncodedFormHasOnlyCharactersThatAreSafeInAUrl() {
        String encoded = new OffsetCursor(40, "2026-09-01 00:00:00", "é/+").encode();

        assertThat(encoded).matches("[A-Za-z0-9._-]+");
    }

    @Test
    void aNegativePositionIsRejected() {
        assertThatThrownBy(() -> OffsetCursor.of(-1)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void anEmptyWindowBoundIsRejectedBecauseItWouldBeReadBackAsNull() {
        assertThatThrownBy(() -> new OffsetCursor(0, "", null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new OffsetCursor(0, null, "")).isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {
            "", "o1", "o1.5", "o1.5...extra", "o2.5..", "o1.x..", "o1.-5..", "o1.5.!!!.",
            "eyJsYXN0X2lkIjo0MDk1fQ==", "page_info=abc"})
    void aStringThatIsNotACursorOfThisCodecIsRejected(String cursor) {
        assertThatThrownBy(() -> OffsetCursor.decode(cursor)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Not a cursor");
    }
}
