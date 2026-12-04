package com.quadrilateral.kudi9ja.domain.loanapplication;

import jakarta.persistence.AttributeOverride;
import jakarta.persistence.AttributeOverrides;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import com.quadrilateral.kudi9ja.domain.loan.RepaymentFrequency;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * A request to borrow, with everything a person needs in order to decide it.
 *
 * <p><b>No money moves on this row.</b> Borrowing used to be settled by the
 * server the moment it was asked for: affordability computed, the offer
 * checked, and the wallet credited in the same request. That arithmetic still
 * runs, but the arithmetic was never the whole decision — whether the business
 * exists, whether the statement shows what the applicant says it shows, whether
 * the person named will really stand behind it. Those are questions for a
 * person, so the application waits until one has answered them.
 *
 * <p>What it carries beyond the figures:
 *
 * <ul>
 *   <li><b>A bank statement.</b> The one document that says what actually goes
 *       through the applicant's hands, as against what they report.
 *   <li><b>A photograph of the applicant.</b> A selfie or a passport picture,
 *       taken now. The account was opened against a BVN, but a BVN is a
 *       number and a loan is money handed to a person — this is the face the
 *       admin is lending to, and the face a guarantor will be asked about.
 *   <li><b>Three photographs of the business.</b> Cheap to ask for, hard to
 *       fake convincingly, and the quickest way to tell a going concern from a
 *       description of one.
 *   <li><b>A guarantor.</b> Recorded in full, verified nowhere — see
 *       {@link Guarantor}.
 * </ul>
 *
 * <p>A rejection carries a reason and the customer is shown it. A refusal
 * somebody can act on is worth more than one they can only resent, and applying
 * again after fixing what was wrong is expected rather than grudgingly allowed.
 *
 * <p>The documents are kept after a decision, approval or refusal alike. They
 * are the evidence the decision was made on, and a lender that cannot say why
 * it lent — or why it did not — has no answer for a regulator or for the
 * customer.
 */
@Entity
@Table(
        name = "loan_application",
        indexes = {
                @Index(name = "ix_loanapp_user", columnList = "user_id, submitted_at"),
                @Index(name = "ix_loanapp_status", columnList = "status, submitted_at")
        })
@Getter
@Setter
@NoArgsConstructor
public class LoanApplication {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    /** Copied at submission so the queue reads without a join, as elsewhere. */
    @Column(name = "customer_name", nullable = false, length = 160, updatable = false)
    private String customerName;

    @Column(name = "customer_ref", nullable = false, length = 16, updatable = false)
    private String customerRef;

    // -- What is being asked for --------------------------------------------

    @Column(name = "amount", nullable = false, precision = 19, scale = 2, updatable = false)
    private BigDecimal amount;

    @Column(name = "tenure_months", nullable = false, updatable = false)
    private int tenureMonths;

    @jakarta.persistence.Enumerated(jakarta.persistence.EnumType.STRING)
    @Column(name = "repayment_frequency", nullable = false, length = 16, updatable = false)
    private RepaymentFrequency repaymentFrequency = RepaymentFrequency.MONTHLY;

    @Column(name = "purpose", nullable = false, length = 200, updatable = false)
    private String purpose;

    // -- The business the money is for --------------------------------------

    @Column(name = "business_name", nullable = false, length = 200, updatable = false)
    private String businessName;

    @Column(name = "business_address", nullable = false, length = 400, updatable = false)
    private String businessAddress;

    /**
     * What the applicant says they take in a month.
     *
     * <p>Their claim, not a finding — the bank statement is what it is checked
     * against, and the gap between the two is often the most informative thing
     * on the application.
     */
    @Column(name = "monthly_income", precision = 19, scale = 2, updatable = false)
    private BigDecimal monthlyIncome;

    // -- Evidence -----------------------------------------------------------

    @Embedded
    @AttributeOverrides({
            @AttributeOverride(name = "key", column = @Column(name = "statement_key",
                    nullable = false, length = 300, updatable = false)),
            @AttributeOverride(name = "contentType", column = @Column(name = "statement_content_type",
                    length = 120, updatable = false)),
            @AttributeOverride(name = "sizeBytes", column = @Column(name = "statement_size_bytes",
                    updatable = false))
    })
    private StoredDocument bankStatement;

    /**
     * What opens the statement, if it is locked.
     *
     * <p>Banks send statements as PDFs locked with the customer's date of
     * birth or phone number, and the file is kept exactly as sent. Without
     * this an admin held a document they could not read and had to go back
     * to the customer to ask. Null for a file that has no lock.
     *
     * <p>Served only on the admin's view of the application — the customer
     * already knows it, and it is theirs.
     */
    @Column(name = "statement_password", length = 64, updatable = false)
    private String statementPassword;

    /** The applicant, as they look today. */
    @Embedded
    @AttributeOverrides({
            @AttributeOverride(name = "key", column = @Column(name = "selfie_key",
                    nullable = false, length = 300, updatable = false)),
            @AttributeOverride(name = "contentType", column = @Column(name = "selfie_content_type",
                    length = 120, updatable = false)),
            @AttributeOverride(name = "sizeBytes", column = @Column(name = "selfie_size_bytes",
                    updatable = false))
    })
    private StoredDocument selfie;

    /**
     * Photographs of the business premises, in the order they were uploaded.
     *
     * <p>A collection rather than three columns: three is what is asked for
     * today, and a table does not have to be altered when that becomes two or
     * four.
     */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(
            name = "loan_application_photo",
            joinColumns = @JoinColumn(name = "application_id", nullable = false),
            indexes = @Index(name = "ix_loanapp_photo", columnList = "application_id"))
    @OrderColumn(name = "position")
    private List<StoredDocument> businessPhotos = new ArrayList<>();

    /**
     * Whoever vouches for this borrower.
     *
     * <p>One today. Still a collection, because a table does not have to be
     * altered when that becomes two.
     *
     * <p>Eager, and deliberately: an application is never read without them —
     * they are half of what the admin is deciding on.
     */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(
            name = "loan_application_guarantor",
            joinColumns = @JoinColumn(name = "application_id", nullable = false),
            indexes = @Index(name = "ix_loanapp_guarantor", columnList = "application_id"))
    @OrderColumn(name = "position")
    private List<Guarantor> guarantors = new ArrayList<>();

    // -- The decision -------------------------------------------------------

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private LoanApplicationStatus status = LoanApplicationStatus.PENDING;

    @Column(name = "submitted_at", nullable = false, updatable = false)
    private Instant submittedAt = Instant.now();

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    /** Which admin decided it, by name and email, as the audit log records. */
    @Column(name = "reviewed_by", length = 200)
    private String reviewedBy;

    /**
     * Why it was turned down, in words written for the customer who reads it.
     * Empty on an approval.
     */
    @Column(name = "rejection_reason", length = 1000)
    private String rejectionReason;

    /** The loan this became, once approved. Null until then. */
    @Column(name = "loan_id")
    private UUID loanId;

    // -- Terms the admin changed --------------------------------------------
    //
    // Set together when a reviewing admin changes the amount, the rate, the management fee,
    // the transaction fee or the months. The whole set is kept, changed or not,
    // so the loan is priced from one place. Lent on only once the customer has
    // agreed (termsAgreedAt); null on an application priced as asked.

    /** In naira, the amount lent. Null on offers made before amounts could change: the amount applied for. */
    @Column(name = "proposed_amount", precision = 19, scale = 2)
    private BigDecimal proposedAmount;

    @Column(name = "proposed_months")
    private Integer proposedMonths;

    /** Flat interest for the whole loan, as a fraction: 0.25 for 25%. */
    @Column(name = "proposed_flat_rate", precision = 12, scale = 6)
    private BigDecimal proposedFlatRate;

    /** In naira, taken from the payout. */
    @Column(name = "proposed_management_fee", precision = 19, scale = 2)
    private BigDecimal proposedManagementFee;

    /** On each repayment, as a fraction of the instalment: 0.02 for 2%. */
    @Column(name = "proposed_repayment_fee_rate", precision = 12, scale = 6)
    private BigDecimal proposedRepaymentFeeRate;

    /** What the admin told the customer about the change. */
    @Column(name = "proposal_note", length = 1000)
    private String proposalNote;

    @Column(name = "proposed_at")
    private Instant proposedAt;

    @Column(name = "proposed_by", length = 200)
    private String proposedBy;

    /** When the customer agreed to the changed terms. */
    @Column(name = "terms_agreed_at")
    private Instant termsAgreedAt;

    @Version
    @Column(name = "row_version", nullable = false)
    private long rowVersion;

    public boolean isPending() {
        return status == LoanApplicationStatus.PENDING;
    }

    public boolean hasProposal() {
        return proposedAt != null;
    }

    /** Changed terms the customer has agreed to, which the loan is lent on. */
    public boolean hasAgreedTerms() {
        return hasProposal() && termsAgreedAt != null;
    }

    /** The amount offered: the changed one, or the amount applied for. */
    public BigDecimal offeredAmount() {
        return proposedAmount != null ? proposedAmount : amount;
    }

    /** The amount lent if approved now. */
    public BigDecimal lendingAmount() {
        return hasAgreedTerms() ? offeredAmount() : amount;
    }

    /** The months the loan runs for if approved now. */
    public int lendingMonths() {
        return hasAgreedTerms() ? proposedMonths : tenureMonths;
    }

    /** Every uploaded document on this application, the statement first. */
    public List<StoredDocument> allDocuments() {
        List<StoredDocument> all = new ArrayList<>();
        if (bankStatement != null) {
            all.add(bankStatement);
        }
        if (selfie != null) {
            all.add(selfie);
        }
        all.addAll(businessPhotos);
        return all;
    }
}
