package com.quadrilateral.kudi9ja;

import static org.assertj.core.api.Assertions.assertThat;

import com.quadrilateral.kudi9ja.domain.loan.Installment;
import com.quadrilateral.kudi9ja.domain.loan.InstallmentStatus;
import com.quadrilateral.kudi9ja.domain.loan.Loan;
import com.quadrilateral.kudi9ja.domain.loan.RepaymentFrequency;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

/** A repayment clears instalments already due, then late charges, then instalments still to come. */
class LoanPaymentOrderTest {

    private static final Instant PAID_OUT = Instant.parse("2026-10-29T11:00:00Z");

    private static Loan loan() {
        Loan loan = new Loan();
        loan.setPrincipal(new BigDecimal("300000.00"));
        loan.setTenureMonths(3);
        loan.setRepaymentFrequency(RepaymentFrequency.MONTHLY);
        loan.setFlatRate(new BigDecimal("0.05"));
        loan.setProcessingFee(BigDecimal.ZERO);
        loan.setDisbursedAt(PAID_OUT);
        loan.fixRepaymentTerms(PAID_OUT, BigDecimal.ZERO);
        loan.setAmountRepaid(BigDecimal.ZERO);
        loan.setRebateGranted(BigDecimal.ZERO);
        return loan;
    }

    @Test
    void lateChargePaidWithTheMissedInstalmentClearsTheArrears() {
        Loan loan = loan();
        Instant firstDue = loan.schedule(PAID_OUT).get(0).dueDate();
        BigDecimal instalment = loan.installmentAmount();
        Instant now = firstDue.plusSeconds(3 * 86400);

        loan.setLateCharges(new BigDecimal("500.00"));
        loan.setAmountRepaid(instalment.add(new BigDecimal("500.00")));

        List<Installment> schedule = loan.schedule(now);
        assertThat(schedule.get(0).status()).isEqualTo(InstallmentStatus.PAID);
        assertThat(schedule.get(1).amountPaid()).isZero();
        assertThat(loan.pastDue(now)).isZero();
    }

    @Test
    void lateChargeUnpaidIsStillPastDue() {
        Loan loan = loan();
        Instant firstDue = loan.schedule(PAID_OUT).get(0).dueDate();
        Instant now = firstDue.plusSeconds(3 * 86400);

        loan.setLateCharges(new BigDecimal("500.00"));
        loan.setAmountRepaid(loan.installmentAmount());

        assertThat(loan.pastDue(now)).isEqualByComparingTo("500");
    }

    @Test
    void extraBeyondDueAndLateGoesToTheNextInstalment() {
        Loan loan = loan();
        Instant firstDue = loan.schedule(PAID_OUT).get(0).dueDate();
        Instant now = firstDue.plusSeconds(3 * 86400);

        loan.setLateCharges(new BigDecimal("500.00"));
        loan.setAmountRepaid(loan.installmentAmount().add(new BigDecimal("1500.00")));

        assertThat(loan.schedule(now).get(1).amountPaid()).isEqualByComparingTo("1000");
        assertThat(loan.pastDue(now)).isZero();
    }
}
