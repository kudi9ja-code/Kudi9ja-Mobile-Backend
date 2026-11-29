package com.quadrilateral.kudi9ja.domain.loan;

import com.quadrilateral.kudi9ja.common.util.Dates;
import com.quadrilateral.kudi9ja.common.util.Money;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

/**
 * The late charge, per instalment: a share of each missed instalment (0.18% by
 * default, set in Controls), added every day from the day after that
 * instalment was due until it is paid in full.
 *
 * <p>A missed ₦100,000 instalment adds ₦180 a day; two missed add ₦360 a day.
 * Always on the instalment's full amount, never on what is left of it, and
 * rounded up to the whole naira like every other amount on a loan.
 */
public final class LateCharges {

    /** 0.18% a day, the starting value of the Controls setting. */
    public static final BigDecimal DEFAULT_RATE = new BigDecimal("0.0018");

    private LateCharges() {
    }

    /** What one overdue day of {@code amount} adds at {@code rate}. */
    public static BigDecimal daily(BigDecimal amount, BigDecimal rate) {
        BigDecimal r = rate == null ? DEFAULT_RATE : rate;
        return amount.multiply(r).setScale(0, RoundingMode.CEILING).setScale(2);
    }

    /** The rate as a percentage: "0.18%". */
    public static String label(BigDecimal rate) {
        BigDecimal r = rate == null ? DEFAULT_RATE : rate;
        return r.multiply(BigDecimal.valueOf(100)).stripTrailingZeros().toPlainString() + "%";
    }

    /**
     * What {@code day} adds: the daily charge on every instalment that is not
     * paid in full and was due before that day (Lagos time).
     */
    public static BigDecimal dailyOn(List<Installment> schedule, LocalDate day, BigDecimal rate) {
        BigDecimal total = Money.zero();
        for (Installment i : schedule) {
            if (i.status() == InstallmentStatus.PAID || !Money.isPositive(i.outstanding())) {
                continue;
            }
            LocalDate dueDay = i.dueDate().atZone(Dates.LAGOS).toLocalDate();
            if (day.isAfter(dueDay)) {
                total = Money.add(total, daily(i.amount(), rate));
            }
        }
        return total;
    }

    /**
     * Everything still to be charged, from the first day not yet charged up to
     * and including {@code today}. Never a day before late charges went live
     * ({@code startsOn}) and never a day already charged.
     */
    public static BigDecimal toCharge(
            List<Installment> schedule, LocalDate chargedThrough, LocalDate startsOn, LocalDate today, BigDecimal rate) {
        if (startsOn == null) {
            return Money.zero();
        }
        LocalDate day = chargedThrough == null ? startsOn : chargedThrough.plusDays(1);
        if (day.isBefore(startsOn)) {
            day = startsOn;
        }
        BigDecimal total = Money.zero();
        for (; !day.isAfter(today); day = day.plusDays(1)) {
            total = Money.add(total, dailyOn(schedule, day, rate));
        }
        return total;
    }
}
