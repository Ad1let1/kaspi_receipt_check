package kz.receiptcheck.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class AmountsTest {

    @Test
    void normalisesSpacesAndDecimalComma() {
        assertThat(Amounts.normalize("1 000,50")).isEqualByComparingTo(new BigDecimal("1000.50"));
    }

    @Test
    void normalisesNonBreakingSpaces() {
        // Kaspi uses U+00A0 as the thousands separator.
        String withNbsp = "1 000,50";
        assertThat(Amounts.normalize(withNbsp)).isEqualByComparingTo(new BigDecimal("1000.50"));
    }

    @Test
    void handlesPlainNumber() {
        assertThat(Amounts.normalize("1000.50")).isEqualByComparingTo(new BigDecimal("1000.50"));
    }

    @Test
    void returnsNullForGarbage() {
        assertThat(Amounts.normalize("abc")).isNull();
        assertThat(Amounts.normalize("")).isNull();
        assertThat(Amounts.normalize(null)).isNull();
    }
}
