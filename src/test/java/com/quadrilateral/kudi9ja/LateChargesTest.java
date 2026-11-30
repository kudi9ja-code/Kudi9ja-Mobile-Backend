package com.quadrilateral.kudi9ja;

import static org.assertj.core.api.Assertions.assertThat;

import com.quadrilateral.kudi9ja.domain.loan.Installment;
import com.quadrilateral.kudi9ja.domain.loan.InstallmentStatus;
import com.quadrilateral.kudi9ja.domain.loan.LateCharges;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 0.18% of each missed instalment 48 hours after it was due, then every 24 hours until it is paid. */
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

    private static final Instant LONG_AGO = Instant.parse("2026-01-01T00:00:00Z");

    @Test
    void chargesPointEighteenPercentOfTheInstalment() {
        assertThat(LateCharges.daily(HUNDRED_K, RATE)).isEqualByComparingTo("180");
        // Rounded up to the naira.
        assertThat(LateCharges.daily(new BigDecimal("55556"), RATE)).isEqualByComparingTo("101");
    }

    @Test
    void firstChargeExactly48HoursAfterDueThenEvery24Hours() {
        Instant due = NOV.dueDate();
        assertThat(LateCharges.chargesBy(due, due.plusSeconds(24 * 3600))).isZero();
        assertThat(LateCharges.chargesBy(due, due.plusSeconds(48 * 3600 - 1))).isZero();
        assertThat(LateCharges.chargesBy(due, due.plusSeconds(48 * 3600))).isEqualTo(1);
        assertThat(LateCharges.chargesBy(due, due.plusSeconds(72 * 3600 - 1))).isEqualTo(1);
        assertThat(LateCharges.chargesBy(due, due.plusSeconds(72 * 3600))).isEqualTo(2);

        List<Installment> novOnly = List.of(NOV);
        assertThat(LateCharges.toCharge(novOnly, null, LONG_AGO, due.plusSeconds(48 * 3600 - 1), RATE)).isZero();
        assertThat(LateCharges.toCharge(novOnly, null, LONG_AGO, due.plusSeconds(48 * 3600), RATE)).isEqualByComparingTo("180");
        assertThat(LateCharges.toCharge(novOnly, null, LONG_AGO, due.plusSeconds(96 * 3600), RATE)).isEqualByComparingTo("540");
    }

    @Test
    void paidWithin48HoursAddsNothing() {
        Installment novPaid = due(2, "2026-11-10T11:00:00Z", InstallmentStatus.PAID, "100000");
        Instant at = NOV.dueDate().plusSeconds(48 * 3600);
        assertThat(LateCharges.toCharge(List.of(novPaid), null, LONG_AGO, at, RATE)).isZero();
    }

    @Test
    void eachMissedInstalmentAddsItsOwnCharge() {
        List<Installment> schedule = List.of(OCT, NOV, DEC);
        // A day after November was due, only October is being charged.
        assertThat(LateCharges.dailyAt(schedule, NOV.dueDate().plusSeconds(24 * 3600), RATE)).isEqualByComparingTo("180");
        // From 48 hours, both: ₦360 each time.
        assertThat(LateCharges.dailyAt(schedule, NOV.dueDate().plusSeconds(48 * 3600), RATE)).isEqualByComparingTo("360");
    }

    @Test
    void aPaidInstalmentStopsBeingCharged() {
        Instant at = NOV.dueDate().plusSeconds(48 * 3600);
        Installment octPaid = due(1, "2026-10-10T11:00:00Z", InstallmentStatus.PAID, "100000");
        assertThat(LateCharges.dailyAt(List.of(octPaid, NOV, DEC), at, RATE)).isEqualByComparingTo("180");
        // Part paid is still unpaid: charged on the whole instalment.
        Installment novPart = due(2, "2026-11-10T11:00:00Z", InstallmentStatus.OVERDUE, "40000");
        assertThat(LateCharges.dailyAt(List.of(octPaid, novPart, DEC), at, RATE)).isEqualByComparingTo("180");
    }

    @Test
    void neverChargesBeforeItWentLiveOrTwice() {
        List<Installment> schedule = List.of(OCT, NOV, DEC);
        // Live from midnight Lagos time on 23 Nov; both overdue long before.
        Instant live = Instant.parse("2026-11-22T23:00:00Z");
        // Each charges at 11:00Z daily: by noon Lagos on the 23rd, one charge each.
        Instant noon23 = Instant.parse("2026-11-23T11:00:00Z");
        assertThat(LateCharges.toCharge(schedule, null, live, noon23, RATE)).isEqualByComparingTo("360");
        assertThat(LateCharges.toCharge(schedule, null, live, noon23.plusSeconds(4 * 86400), RATE)).isEqualByComparingTo("1800");
        // Already charged through now: nothing more.
        Instant through = noon23.plusSeconds(4 * 86400);
        assertThat(LateCharges.toCharge(schedule, through, live, through, RATE)).isZero();
        assertThat(LateCharges.toCharge(schedule, through, live, through.plusSeconds(2 * 86400), RATE)).isEqualByComparingTo("720");
    }
}
