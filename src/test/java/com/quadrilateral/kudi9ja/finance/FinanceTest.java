package com.quadrilateral.kudi9ja.finance;

import static org.assertj.core.api.Assertions.assertThat;

import com.quadrilateral.kudi9ja.domain.settings.PlatformSettings;
import com.quadrilateral.kudi9ja.domain.settings.SettingsDefaults;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * The money formulas, checked against the figures the product publishes.
 *
 * <p>These are not tests of the implementation so much as of the promises. Each
 * one pins a number the app shows a customer, or an invariant the rate card has
 * to satisfy for the pricing to make sense at all, the sort of thing that
 * would still "work" if it broke, and would simply be quietly wrong.
 */
class FinanceTest {

    private final PlatformSettings settings = SettingsDefaults.first();

    // ── Lending: flat interest, priced per tenure ──────────────────────────

    @Nested
    @DisplayName("The loan rate card holds its two invariants")
    class LoanRateCard {

        /**
         * <b>Nobody is better off borrowing for longer than they need.</b>
         *
         * <p>If the total ever fell as the tenure rose, a customer who needed
         * three months would be right to take six, which is the opposite of
         * what the pricing intends.
         */
        @Test
        @DisplayName("the total always rises with the tenure")
        void totalRisesWithTenure() {
            BigDecimal principal = new BigDecimal("1000000");
            BigDecimal previous = BigDecimal.ZERO;

            for (int months = 1; months <= settings.getMaxLoanTenureMonths(); months++) {
                BigDecimal total = Finance.loanTotal(settings, principal, months);

                assertThat(total)
                        .as("total at %d months must exceed the total at %d", months, months - 1)
                        .isGreaterThan(previous);
                previous = total;
            }
        }

        /**
         * <b>The cost per month always falls.</b>
         *
         * <p>12.50% a month at one month, 8.33% at three, 6.50% at twelve,
         * 5.58% at twenty-four. Borrowing for longer costs more in total and
         * less per month, which is what makes a longer tenure a real choice
         * rather than a trap.
         */
        @Test
        @DisplayName("the cost per month always falls")
        void costPerMonthFalls() {
            BigDecimal previous = null;

            for (int months = 1; months <= settings.getMaxLoanTenureMonths(); months++) {
                BigDecimal perMonth = settings.loanRateFor(months)
                        .divide(BigDecimal.valueOf(months), 6, RoundingMode.HALF_UP);

                if (previous != null) {
                    assertThat(perMonth)
                            .as("monthly cost at %d months must be below the cost at %d",
                                    months, months - 1)
                            .isLessThan(previous);
                }
                previous = perMonth;
            }
        }

        @Test
        @DisplayName("every selectable tenure has a rate")
        void everyTenureIsPriced() {
            for (int months = 1; months <= settings.getMaxLoanTenureMonths(); months++) {
                assertThat(settings.getLoanRates())
                        .as("tenure %d must be priced", months)
                        .containsKey(months);
            }
        }

        @ParameterizedTest(name = "{0} months is priced at {1}")
        @CsvSource({"1, 0.125", "2, 0.17", "3, 0.25", "12, 0.78", "24, 1.34"})
        void matchesThePublishedCard(int months, BigDecimal expected) {
            assertThat(settings.loanRateFor(months)).isEqualByComparingTo(expected);
        }

        @Test
        @DisplayName("interest is flat: it does not grow with time elapsed")
        void interestIsFlat() {
            BigDecimal principal = new BigDecimal("500000");

            // Three months at 25% is ₦125,000 whether it is repaid on day one
            // or on the last day. Nothing accrues.
            assertThat(Finance.loanInterest(settings, principal, 3))
                    .isEqualByComparingTo("125000.00");
            assertThat(Finance.loanTotal(settings, principal, 3))
                    .isEqualByComparingTo("625000.00");
        }
    }

    // ── The management fee ─────────────────────────────────────────────────

    @Nested
    @DisplayName("The management fee is continuous at the threshold")
    class ManagementFee {

        /**
         * The two rules meet exactly at ₦250,000, because 2% of ₦250,000 <i>is</i>
         * ₦5,000. A discontinuity here would mean borrowing one naira more cost
         * a step change in fee, and customers would learn to borrow ₦249,999.
         */
        @Test
        @DisplayName("flat and percentage meet exactly at ₦250,000")
        void curveIsContinuousAtTheThreshold() {
            assertThat(Finance.processingFee(settings, new BigDecimal("250000")))
                    .isEqualByComparingTo("5000.00");
            assertThat(Finance.processingFee(settings, new BigDecimal("250001")))
                    .isEqualByComparingTo("5000.02");
        }

        @ParameterizedTest(name = "₦{0} attracts a fee of ₦{1}")
        @CsvSource({
                "50000,   5000.00",
                "200000,  5000.00",
                "250000,  5000.00",
                "251000,  5020.00",
                "500000,  10000.00",
                "1000000, 20000.00",
                "5000000, 100000.00"
        })
        void followsTheTwoRules(BigDecimal principal, BigDecimal expected) {
            assertThat(Finance.processingFee(settings, principal)).isEqualByComparingTo(expected);
        }

        /**
         * Above the threshold the fee is 2% of the <b>whole</b> principal, not
         * of the excess over ₦250,000.
         */
        @Test
        @DisplayName("above the threshold the fee is 2% of the whole principal")
        void percentageAppliesToTheWholePrincipal() {
            assertThat(Finance.processingFee(settings, new BigDecimal("1000000")))
                    .isEqualByComparingTo("20000.00")
                    // 2% of the excess would be ₦15,000. It is not that.
                    .isNotEqualByComparingTo("15000.00");
        }

        /**
         * What reaches the wallet: the loan, less the management fee (₦5,000 up
         * to ₦250,000, then 2%). Nothing else comes off: the transaction fee is
         * paid with each repayment.
         */
        @ParameterizedTest(name = "₦{0} borrowed → ₦{1} received")
        @CsvSource({
                "100000, 95000.00",
                "250000, 245000.00",
                "500000, 490000.00",
                "600000, 588000.00"
        })
        @DisplayName("only the management fee comes off what is paid out")
        void onlyTheManagementFeeComesOff(BigDecimal principal, BigDecimal received) {
            assertThat(Finance.repaymentFeeRate(settings)).isEqualByComparingTo("0.02");
            assertThat(Finance.netDisbursed(settings, principal)).isEqualByComparingTo(received);
        }

        /**
         * The fees come out of the disbursement and are never added to the debt.
         * Somebody borrowing ₦500,000 owes interest on ₦500,000 and receives
         * ₦490,000.
         */
        @Test
        @DisplayName("the management fee is deducted from the disbursement, never added to the debt")
        void feeIsNettedFromDisbursement() {
            BigDecimal principal = new BigDecimal("500000");

            assertThat(Finance.netDisbursed(settings, principal))
                    .isEqualByComparingTo("490000.00");
            // The debt is priced on the gross principal, not the net.
            assertThat(Finance.loanTotal(settings, principal, 3))
                    .isEqualByComparingTo("625000.00");
        }
    }
}
