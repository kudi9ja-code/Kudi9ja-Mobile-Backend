package com.quadrilateral.kudi9ja.domain.loan;

import com.quadrilateral.kudi9ja.common.util.Money;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * The late charge, per instalment: a share of each missed instalment (0.18% by
 * default, set in Controls).
 *
 * <p>Nothing is added in the first 48 hours after an instalment was due. The
 * first charge is added exactly 48 hours after it was due, and another every
 * 24 hours after that, until it is paid in full. Paid before the 48 hours are
 * up, nothing is added.
 *
 * <p>A missed ₦100,000 instalment adds ₦180 each time; two missed add ₦360.
 * Always on the instalment's full amount, never on what is left of it, and
 * rounded up to the whole naira like every other amount on a loan.
 */
public final class LateCharges {

    /** 0.18% a day, the starting value of the Controls setting. */
    public static final BigDecimal DEFAULT_RATE = new BigDecimal("0.0018");

    /** How long after the due time the first charge is added. */
    public static final Duration FIRST_CHARGE_AFTER = Duration.ofHours(48);

    /** How often a further charge is added after the first. */
    public static final Duration EVERY = Duration.ofHours(24);

    private LateCharges() {
    }

    /** What one charge on {@code amount} adds at {@code rate}. */
    public static BigDecimal daily(BigDecimal amount, BigDecimal rate) {
        BigDecimal r = rate == null ? DEFAULT_RATE : rate;
        return amount.multiply(r).setScale(0, RoundingMode.CEILING).setScale(2);
    }

    /** The rate as a percentage: "0.18%". */
    public static String label(BigDecimal rate) {
        BigDecimal r = rate == null ? DEFAULT_RATE : rate;
        return r.multiply(BigDecimal.valueOf(100)).stripTrailingZeros().toPlainString() + "%";
    }

    /** How many charges on an instalment due at {@code due} fall at or before {@code at}. */
    public static long chargesBy(Instant due, Instant at) {
        Instant first = due.plus(FIRST_CHARGE_AFTER);
        if (at.isBefore(first)) {
            return 0;
        }
        return Duration.between(first, at).toMillis() / EVERY.toMillis() + 1;
    }

    private static boolean unpaid(Installment i) {
        return i.status() != InstallmentStatus.PAID && Money.isPositive(i.outstanding());
    }

    /**
     * What each further 24 hours adds right now: the charge on every
     * instalment not paid in full whose first 48 hours have passed.
     */
    public static BigDecimal dailyAt(List<Installment> schedule, Instant now, BigDecimal rate) {
        BigDecimal total = Money.zero();
        for (Installment i : schedule) {
            if (unpaid(i) && chargesBy(i.dueDate(), now) > 0) {
                total = Money.add(total, daily(i.amount(), rate));
            }
        }
        return total;
    }

    /**
     * Every charge still to be added: those falling after {@code chargedThrough}
     * up to and including {@code now}, on instalments still unpaid. Never a
     * charge before late charges went live ({@code startsAt}) and never one
     * already added.
     */
    public static BigDecimal toCharge(
            List<Installment> schedule, Instant chargedThrough, Instant startsAt, Instant now, BigDecimal rate) {
        if (startsAt == null) {
            return Money.zero();
        }
        // Charges at or after startsAt count, so count from just before it.
        Instant from = startsAt.minusMillis(1);
        if (chargedThrough != null && chargedThrough.isAfter(from)) {
            from = chargedThrough;
        }
        if (!now.isAfter(from)) {
            return Money.zero();
        }
        BigDecimal total = Money.zero();
        for (Installment i : schedule) {
            if (!unpaid(i)) {
                continue;
            }
            long n = chargesBy(i.dueDate(), now) - chargesBy(i.dueDate(), from);
            if (n > 0) {
                total = Money.add(total, daily(i.amount(), rate).multiply(BigDecimal.valueOf(n)));
            }
        }
        return total;
    }
}
