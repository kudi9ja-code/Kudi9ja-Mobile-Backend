package com.quadrilateral.kudi9ja.domain.loan;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * The terms a loan was written on, kept when it is closed early on new ones,
 * with the reason. They go back on the loan if the closing payment is removed.
 */
@Embeddable
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class OriginalTerms {

    @Column(name = "original_tenure_months")
    private Integer tenureMonths;

    @Column(name = "original_flat_rate", precision = 12, scale = 6)
    private BigDecimal flatRate;

    @Column(name = "original_installment_count")
    private Integer installmentCount;

    @Column(name = "original_repayment_fee_rate", precision = 12, scale = 6)
    private BigDecimal repaymentFeeRate;

    @Column(name = "original_repayment_fees", precision = 19, scale = 2)
    private BigDecimal repaymentFees;

    @Column(name = "original_whole_naira")
    private Boolean wholeNaira;

    @Column(name = "original_due_date")
    private Instant dueDate;

    @Column(name = "early_close_reason", length = 500)
    private String reason;
}
