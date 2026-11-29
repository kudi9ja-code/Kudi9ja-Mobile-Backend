package com.quadrilateral.kudi9ja;

import static org.assertj.core.api.Assertions.assertThat;

import com.quadrilateral.kudi9ja.domain.loan.Installment;
import com.quadrilateral.kudi9ja.domain.loan.InstallmentStatus;
import com.quadrilateral.kudi9ja.domain.loan.LateCharges;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 0.18% a day of each missed instalment, from the day after it was due until it is paid. */
class LateChargesTest {

    private static final BigDecimal RATE = LateCharges.DEFAULT_RATE;
    private static final BigDecimal HUNDRED_K = new BigDecimal("100000.00");

    // ₦300,000 over three months: ₦100,000 due at noon Lagos time on 10 Oct, 10 Nov and 10 Dec.
    private static Installment due(int n, String instant, InstallmentStatus status, String paid) {
        return new Installment(n, Instant.parse(instant), HUNDRED_K, new BigDecimal(paid), status, BigDecimal.ZERO);
    }

    private static final Installment OCT = due(1, "2026-10-10T11:00:00Z", InstallmentStatus.OVERDUE, "0");
    private static final Installment NOV = due(2, "2026-11-10T11:00:00Z", InstallmentStatus.OVERDUE, "0");
    private static final Installment DEC = due(3, "2026-12-10T11:00:00Z", InstallmentStatus.UPCOMING, "0");

    @Test
    void chargesPointEighteenPercentOfTheInstalmentADay() {
        assertThat(LateCharges.daily(HUNDRED_K, RATE)).isEqualByComparingTo("180");
        // Rounded up to the naira.
        assertThat(LateCharges.daily(new BigDecimal("55556"), RATE)).isEqualByComparingTo("101");
    }

    @Test
    void eachMissedInstalmentAddsItsOwnChargeFromTheDayAfterItWasDue() {
        List<Installment> schedule = List.of(OCT, NOV, DEC);
        // On its due day, nothing yet for November.
        assertThat(LateCharges.dailyOn(schedule, LocalDate.of(2026, 11, 10), RATE)).isEqualByComparingTo("180");
        // From the next day, both missed instalments: ₦360 a day.
        assertThat(LateCharges.dailyOn(schedule, LocalDate.of(2026, 11, 11), RATE)).isEqualByComparingTo("360");
    }

    @Test
    void aPaidInstalmentStopsBeingCharged() {
        Installment octPaid = due(1, "2026-10-10T11:00:00Z", InstallmentStatus.PAID, "100000");
        assertThat(LateCharges.dailyOn(List.of(octPaid, NOV, DEC), LocalDate.of(2026, 11, 11), RATE))
                .isEqualByComparingTo("180");
        // Part paid is still unpaid: charged on the whole instalment.
        Installment novPart = due(2, "2026-11-10T11:00:00Z", InstallmentStatus.OVERDUE, "40000");
        assertThat(LateCharges.dailyOn(List.of(octPaid, novPart, DEC), LocalDate.of(2026, 11, 11), RATE))
                .isEqualByComparingTo("180");
    }

    @Test
    void neverChargesDaysBeforeItWentLiveOrADayTwice() {
        List<Installment> schedule = List.of(OCT, NOV, DEC);
        LocalDate live = LocalDate.of(2026, 11, 23);
        // Both overdue long before, but the first day charged is the day it went live.
        assertThat(LateCharges.toCharge(schedule, null, live, live, RATE)).isEqualByComparingTo("360");
        assertThat(LateCharges.toCharge(schedule, null, live, live.plusDays(4), RATE)).isEqualByComparingTo("1800");
        // Already charged through today: nothing more.
        assertThat(LateCharges.toCharge(schedule, live.plusDays(4), live, live.plusDays(4), RATE)).isZero();
        assertThat(LateCharges.toCharge(schedule, live.plusDays(4), live, live.plusDays(6), RATE)).isEqualByComparingTo("720");
    }
}
