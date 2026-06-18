package kz.receiptcheck.parser;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class KaspiDateTimesTest {

    @Test
    void parsesWithFractionalSeconds() {
        LocalDateTime result = KaspiDateTimes.parseOrNull("2024-04-02 19:19:38.061000");
        assertThat(result).isEqualTo(LocalDateTime.of(2024, 4, 2, 19, 19, 38, 61_000_000));
    }

    @Test
    void parsesWithoutFraction() {
        LocalDateTime result = KaspiDateTimes.parseOrNull("2024-04-02 19:19:38");
        assertThat(result).isEqualTo(LocalDateTime.of(2024, 4, 2, 19, 19, 38));
    }

    @Test
    void parsesIsoStyleWithT() {
        assertThat(KaspiDateTimes.parseOrNull("2024-04-02T19:19:38")).isNotNull();
    }

    @Test
    void returnsNullForUnparseable() {
        assertThat(KaspiDateTimes.parseOrNull("not-a-date")).isNull();
        assertThat(KaspiDateTimes.parseOrNull(null)).isNull();
        assertThat(KaspiDateTimes.parseOrNull("")).isNull();
    }
}
