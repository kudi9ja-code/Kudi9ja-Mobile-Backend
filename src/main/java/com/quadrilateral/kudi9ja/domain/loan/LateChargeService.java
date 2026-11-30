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
 * <p>The Controls rate (0.18% by default) of each missed instalment, first
 * added exactly 48 hours after it was due and again every 24 hours after that
 * until it is paid in full, with no cap. Nothing is added if it is paid within
 * the 48 hours. Nothing before late charges went live is charged. Each loan
 * remembers the moment it was last charged through, so running this often, or
 * after a missed run, adds each charge exactly once.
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

    /** Adds every charge not yet added, up to and including now. Returns how many loans were charged. */
    @Transactional
    public int accrue(Instant now) {
        Instant startsAt = startsOn(now).atStartOfDay(Dates.LAGOS).toInstant();
        BigDecimal rate = settings.currentReadOnly().getLateChargeDailyRate();
        if (rate == null || rate.signum() <= 0) {
            return 0;
        }
        int charged = 0;

        for (Loan loan : loans.findAllOpen()) {
            if (!Money.isPositive(loan.outstanding())) {
                continue;
            }
            List<Installment> schedule = loan.schedule(now);
            BigDecimal added = LateCharges.toCharge(schedule, loan.getLateChargedThrough(), startsAt, now, rate);
            if (!Money.isPositive(added)) {
                continue;
            }
            boolean first = !Money.isPositive(loan.lateCharges());
            loan.addLateCharges(added, now);
            loans.save(loan);
            charged++;

            if (first) {
                notifications.push(
                        loan.getUserId(),
                        NotifyKind.REPAYMENT_DUE,
                        "A late charge has been added to your loan",
                        "A repayment on your " + loan.getPurpose() + " loan is past its due date. A late charge of "
                                + LateCharges.label(rate) + " of each missed repayment ("
                                + Money.naira(LateCharges.dailyAt(schedule, now, rate))
                                + " a day for now) is added every 24 hours until it is paid. You now owe "
                                + Money.naira(loan.outstanding()) + ".",
                        added);
            }
        }

        for (ImportedLoan row : imports.findByClaimedAtIsNullOrderByImportedAtDesc()) {
            if (row.getDisbursedAt() == null || !Money.isPositive(row.outstanding())) {
                continue;
            }
            BigDecimal added = LateCharges.toCharge(row.schedule(now), row.getLateChargedThrough(), startsAt, now, rate);
            if (Money.isPositive(added)) {
                row.addLateCharges(added, now);
                imports.save(row);
                charged++;
            }
        }

        if (charged > 0) {
            log.info("Late charges added to {} loan(s) through {}", charged, now);
        }
        return charged;
    }
}
