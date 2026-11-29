package com.quadrilateral.kudi9ja.domain.loan;

import com.quadrilateral.kudi9ja.common.util.Dates;
import com.quadrilateral.kudi9ja.common.util.Money;
import com.quadrilateral.kudi9ja.domain.notification.NotificationService;
import com.quadrilateral.kudi9ja.domain.notification.NotifyKind;
import com.quadrilateral.kudi9ja.domain.settings.SettingsService;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Adds the daily late charge for every missed instalment.
 *
 * <p>The Controls rate (0.18% by default) of each missed instalment per day, from the day after it was due
 * until it is paid in full, with no cap. Days before late charges went
 * live are never charged. Each loan remembers the last day charged, so running
 * this more than once a day, or after a missed run, charges each day exactly once.
 */
@Service
public class LateChargeService {

    private static final Logger log = LoggerFactory.getLogger(LateChargeService.class);

    private final LateChargePolicyRepository policy;
    private final LoanRepository loans;
    private final ImportedLoanRepository imports;
    private final NotificationService notifications;
    private final SettingsService settings;

    public LateChargeService(
            LateChargePolicyRepository policy,
            LoanRepository loans,
            ImportedLoanRepository imports,
            NotificationService notifications,
            SettingsService settings) {
        this.policy = policy;
        this.loans = loans;
        this.imports = imports;
        this.notifications = notifications;
        this.settings = settings;
    }

    /** The first day charged. Set to today the first time it is asked for: the day this went live. */
    @Transactional
    public LocalDate startsOn(Instant now) {
        LateChargePolicy row = policy.findById(LateChargePolicy.ID).orElseGet(() -> {
            LateChargePolicy p = new LateChargePolicy();
            p.setId(LateChargePolicy.ID);
            return p;
        });
        if (row.getStartsOn() == null) {
            row.setStartsOn(now.atZone(Dates.LAGOS).toLocalDate());
            policy.save(row);
            log.info("Late charges start on {}", row.getStartsOn());
        }
        return row.getStartsOn();
    }

    /** Charges every day not yet charged, up to and including today. Returns how many loans were charged. */
    @Transactional
    public int accrue(Instant now) {
        LocalDate startsOn = startsOn(now);
        LocalDate today = now.atZone(Dates.LAGOS).toLocalDate();
        BigDecimal rate = settings.currentReadOnly().getLateChargeDailyRate();
        if (rate == null || rate.signum() <= 0) {
            return 0;
        }
        int charged = 0;

        for (Loan loan : loans.findAllOpen()) {
            if (!Money.isPositive(loan.outstanding())) {
                continue;
            }
            if (loan.getLateChargedThrough() != null && !loan.getLateChargedThrough().isBefore(today)) {
                continue;
            }
            List<Installment> schedule = loan.schedule(now);
            BigDecimal added = LateCharges.toCharge(schedule, loan.getLateChargedThrough(), startsOn, today, rate);
            boolean first = !Money.isPositive(loan.lateCharges());
            loan.addLateCharges(added, today);
            loans.save(loan);
            if (!Money.isPositive(added)) {
                continue;
            }
            charged++;

            if (first) {
                notifications.push(
                        loan.getUserId(),
                        NotifyKind.REPAYMENT_DUE,
                        "A late charge has been added to your loan",
                        "A repayment on your " + loan.getPurpose() + " loan is past its due date. A late charge of "
                                + LateCharges.label(rate) + " of each missed repayment ("
                                + Money.naira(LateCharges.dailyOn(schedule, today, rate))
                                + " a day for now) is added every day until it is paid. You now owe "
                                + Money.naira(loan.outstanding()) + ".",
                        added);
            }
        }

        for (ImportedLoan row : imports.findByClaimedAtIsNullOrderByImportedAtDesc()) {
            if (row.getDisbursedAt() == null || !Money.isPositive(row.outstanding())) {
                continue;
            }
            if (row.getLateChargedThrough() != null && !row.getLateChargedThrough().isBefore(today)) {
                continue;
            }
            BigDecimal added = LateCharges.toCharge(row.schedule(now), row.getLateChargedThrough(), startsOn, today, rate);
            row.addLateCharges(added, today);
            imports.save(row);
            if (Money.isPositive(added)) {
                charged++;
            }
        }

        if (charged > 0) {
            log.info("Late charges added to {} loan(s) through {}", charged, today);
        }
        return charged;
    }
}
