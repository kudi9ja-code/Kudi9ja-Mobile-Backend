package com.quadrilateral.kudi9ja.jobs;

import com.quadrilateral.kudi9ja.config.Kudi9jaProperties;
import com.quadrilateral.kudi9ja.domain.audit.AuditCategory;
import com.quadrilateral.kudi9ja.domain.audit.AuditService;
import com.quadrilateral.kudi9ja.domain.loan.LateChargeService;
import com.quadrilateral.kudi9ja.domain.loan.LoanService;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * The lending sweeps.
 *
 * <p>The late-charge job adds 0.18% of each missed instalment 48 hours after
 * it was due, then every 24 hours. It runs every five minutes and on startup;
 * each loan records the moment it was last charged through, so no charge is
 * ever added twice.
 */
@Component
@ConditionalOnProperty(prefix = "kudi9ja.jobs", name = "enabled", havingValue = "true", matchIfMissing = true)
public class LendingJobs {

    private static final Logger log = LoggerFactory.getLogger(LendingJobs.class);

    private final LoanService loans;
    private final LateChargeService lateCharges;
    private final AuditService audit;
    private final Kudi9jaProperties properties;

    public LendingJobs(
            LoanService loans, LateChargeService lateCharges, AuditService audit, Kudi9jaProperties properties) {
        this.loans = loans;
        this.lateCharges = lateCharges;
        this.audit = audit;
        this.properties = properties;
    }

    /** Marks loans past their due date with a balance still outstanding. */
    @Scheduled(cron = "0 25 * * * *", zone = "Africa/Lagos")
    public void sweepOverdue() {
        try {
            int overdue = loans.sweepOverdue(Instant.now());
            if (overdue > 0) {
                audit.recordSystem(
                        AuditCategory.LOAN,
                        "Overdue sweep",
                        overdue + (overdue == 1 ? " loan" : " loans")
                                + " passed the due date with a balance outstanding.");
            }
        } catch (RuntimeException e) {
            log.error("Overdue sweep failed", e);
        }
    }

    /**
     * Adds late charges on missed repayments. Every five minutes, so each
     * lands within minutes of its time, and once as soon as the server is up.
     */
    @org.springframework.context.event.EventListener(org.springframework.boot.context.event.ApplicationReadyEvent.class)
    @Scheduled(cron = "0 */5 * * * *", zone = "Africa/Lagos")
    public void addLateCharges() {
        try {
            int charged = lateCharges.accrue(Instant.now());
            if (charged > 0) {
                audit.recordSystem(
                        AuditCategory.LOAN,
                        "Late charges",
                        "A late charge of 0.18% of each missed repayment was added to "
                                + charged + (charged == 1 ? " loan" : " loans") + ".");
            }
        } catch (RuntimeException e) {
            log.error("Late charges failed", e);
        }
    }

    /**
     * Reminds borrowers of an instalment coming up.
     *
     * <p>Runs at 9am Lagos time: inside the 8am–8pm contact window the Privacy
     * Policy commits to, and early enough in the day to be acted on.
     */
    @Scheduled(cron = "0 0 9 * * *", zone = "Africa/Lagos")
    public void sendRepaymentReminders() {
        try {
            int days = properties.jobs().repaymentReminderDays();
            int sent = loans.remindUpcomingRepayments(Instant.now(), days);
            if (sent > 0) {
                audit.recordSystem(
                        AuditCategory.LOAN,
                        "Repayment reminders",
                        sent + " borrower(s) were reminded of an instalment due within "
                                + days + (days == 1 ? " day." : " days."));
            }
        } catch (RuntimeException e) {
            log.error("Repayment reminders failed", e);
        }
    }
}
