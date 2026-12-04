package com.quadrilateral.kudi9ja;

import static org.assertj.core.api.Assertions.assertThat;

import com.quadrilateral.kudi9ja.common.util.Dates;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DatesOverdueTest {

    // Due 4 Dec 2026 at 09:00 Lagos (08:00 UTC).
    private static final Instant DUE = Instant.parse("2026-12-04T08:00:00Z");

    @Test
    @DisplayName("the whole due day is on time")
    void dueDayIsOnTime() {
        assertThat(Dates.isOverdue(DUE, Instant.parse("2026-12-04T11:54:00Z"))).isFalse();
        assertThat(Dates.isOverdue(DUE, Instant.parse("2026-12-04T22:59:59Z"))).isFalse();
        assertThat(Dates.daysOverdue(DUE, Instant.parse("2026-12-04T22:59:59Z"))).isZero();
    }

    @Test
    @DisplayName("overdue from midnight Lagos after the due day, one day behind")
    void overdueFromMidnight() {
        assertThat(Dates.isOverdue(DUE, Instant.parse("2026-12-04T23:00:00Z"))).isTrue();
        assertThat(Dates.daysOverdue(DUE, Instant.parse("2026-12-04T23:00:00Z"))).isEqualTo(1);
        assertThat(Dates.daysOverdue(DUE, Instant.parse("2026-12-10T12:00:00Z"))).isEqualTo(6);
    }
}
