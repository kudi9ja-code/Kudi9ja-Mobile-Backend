package com.quadrilateral.kudi9ja.web.dto;

import com.quadrilateral.kudi9ja.domain.loanapplication.Guarantor;
import com.quadrilateral.kudi9ja.domain.loanapplication.LoanApplication;
import com.quadrilateral.kudi9ja.domain.loanapplication.LoanApplicationStatus;
import com.quadrilateral.kudi9ja.domain.loanapplication.StoredDocument;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import com.quadrilateral.kudi9ja.domain.loan.RepaymentFrequency;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;

/** Applying to borrow, and the decision on it. */
public final class LoanApplicationDtos {

    private LoanApplicationDtos() {
    }

    /**
     * One guarantor, as the form sends them.
     *
     * <p>The BVN is validated for <b>shape</b> and nothing else. Eleven digits
     * is all we can honestly check about a number belonging to somebody who is
     * not our customer and has not consented to us asking about them.
     */
    public record GuarantorPayload(
            @NotBlank(message = "Enter the guarantor's full name.")
            @Size(max = 160, message = "That name is too long.")
            String fullName,

            @NotBlank(message = "Enter the guarantor's phone number.")
            @Pattern(regexp = "^0[7-9][01]\\d{8}$",
                    message = "A Nigerian mobile number is eleven digits.")
            String phone,

            @NotBlank(message = "Enter the guarantor's address.")
            @Size(max = 400, message = "That address is too long.")
            String address,

            @NotBlank(message = "Select the guarantor's state.")
            @Size(max = 60, message = "That state name is too long.")
            String state,

            @NotBlank(message = "Enter the guarantor's local government area.")
            @Size(max = 120, message = "That is too long.")
            String localGovernment,

            @NotBlank(message = "Give a landmark near the guarantor's address.")
            @Size(max = 200, message = "Keep the landmark to a short description.")
            String landmark,

            @NotBlank(message = "Say what this guarantor is to you.")
            @Size(max = 120, message = "Keep that to a few words.")
            String relationship,

            @NotBlank(message = "Enter the guarantor's BVN.")
            @Pattern(regexp = "^\\d{11}$", message = "A BVN is eleven digits.")
            String bvn,

            @Size(max = 160, message = "That is too long.")
            String occupation,

            @Email(message = "That email address does not look right.")
            @Size(max = 200, message = "That email address is too long.")
            String email) {

        public Guarantor toGuarantor() {
            Guarantor guarantor = new Guarantor();
            guarantor.setFullName(fullName.trim());
            guarantor.setPhone(phone.trim());
            guarantor.setAddress(address.trim());
            guarantor.setState(state.trim());
            guarantor.setLocalGovernment(localGovernment.trim());
            guarantor.setLandmark(landmark.trim());
            guarantor.setRelationship(relationship.trim());
            guarantor.setBvn(bvn.trim());
            guarantor.setOccupation(occupation == null ? null : occupation.trim());
            guarantor.setEmail(email == null || email.isBlank() ? null : email.trim());
            return guarantor;
        }

        public static GuarantorPayload from(Guarantor guarantor) {
            return new GuarantorPayload(
                    guarantor.getFullName(),
                    guarantor.getPhone(),
                    guarantor.getAddress(),
                    guarantor.getState(),
                    guarantor.getLocalGovernment(),
                    guarantor.getLandmark(),
                    guarantor.getRelationship(),
                    guarantor.getBvn(),
                    guarantor.getOccupation(),
                    guarantor.getEmail());
        }
    }

    /**
     * The part of the form that is not a file.
     *
     * <p>Sent as one JSON part alongside the uploads, rather than as a dozen
     * form fields: the guarantors are a repeated structure, and flattening them
     * into {@code guarantor1Bvn}, {@code guarantor2Bvn} makes the shape a
     * naming convention that both sides have to remember.
     */
    public record ApplicationFormRequest(
            @NotNull(message = "How much do you need?")
            @DecimalMin(value = "0.01", message = "An amount must be above zero.")
            BigDecimal amount,

            @NotNull(message = "Over how many months?")
            @Min(value = 1, message = "A loan runs for at least a month.")
            @Max(value = 60, message = "That tenure is not offered.")
            Integer months,

            /** Weekly or monthly. The customer has to choose. */
            @NotNull(message = "Choose whether you will repay weekly or monthly.")
            RepaymentFrequency repaymentFrequency,

            @NotBlank(message = "Say what the loan is for.")
            @Size(max = 200, message = "Keep the purpose short.")
            String purpose,

            @NotBlank(message = "Enter the name of your business.")
            @Size(max = 200, message = "That name is too long.")
            String businessName,

            @NotBlank(message = "Enter the address of your business.")
            @Size(max = 400, message = "That address is too long.")
            String businessAddress,

            @DecimalMin(value = "0", message = "An income cannot be negative.")
            BigDecimal monthlyIncome,

            @NotNull(message = "A guarantor is needed.")
            @Size(min = 1, max = 1, message = "One guarantor, with their full details.")
            List<@Valid GuarantorPayload> guarantors,

            /**
             * What opens the bank statement, if the bank locked it. Optional:
             * a screenshot has no password, and neither do most spreadsheets.
             */
            @Size(max = 64, message = "That password is longer than any bank uses.")
            String statementPassword,

            @NotBlank(message = "Enter your PIN.")
            String pin) {
    }

    /** One uploaded document, as the panel receives it. */
    public record ApplicationDocument(
            String label,
            String contentType,
            Long sizeBytes,
            String url) {

        static ApplicationDocument of(
                String label, StoredDocument document, Function<String, String> urlFor) {
            return new ApplicationDocument(
                    label,
                    document.getContentType(),
                    document.getSizeBytes(),
                    urlFor.apply(document.getKey()));
        }
    }

    /**
     * One file the customer sent, as they see it. The URL is their own
     * endpoint, which needs their session and serves only their application;
     * no signed link is minted.
     */
    public record CustomerDocument(String label, String contentType, Long sizeBytes, String url) {
    }

    /**
     * What the customer sees of their own application: everything they sent,
     * the files included, and what became of it.
     */
    public record LoanApplicationResponse(
            UUID id,
            BigDecimal amount,
            int tenureMonths,
            RepaymentFrequency repaymentFrequency,
            String purpose,
            String businessName,
            String businessAddress,
            BigDecimal monthlyIncome,
            List<GuarantorPayload> guarantors,
            int documentsAttached,
            List<CustomerDocument> documents,
            String statementPassword,
            LoanApplicationStatus status,
            String statusLabel,
            Instant submittedAt,
            Instant reviewedAt,
            String rejectionReason,
            UUID loanId,
            TermsOffer offer) {

        public static LoanApplicationResponse from(LoanApplication application) {
            List<CustomerDocument> docs = new java.util.ArrayList<>();
            String base = "/api/v1/loans/applications/" + application.getId() + "/documents/";
            int n = 0;
            if (application.getBankStatement() != null) {
                StoredDocument d = application.getBankStatement();
                docs.add(new CustomerDocument("Bank statement", d.getContentType(), d.getSizeBytes(), base + n++));
            }
            if (application.getSelfie() != null) {
                StoredDocument d = application.getSelfie();
                docs.add(new CustomerDocument("Your photo", d.getContentType(), d.getSizeBytes(), base + n++));
            }
            List<StoredDocument> photos = application.getBusinessPhotos();
            for (int i = 0; i < photos.size(); i++) {
                StoredDocument d = photos.get(i);
                docs.add(new CustomerDocument("Business premises " + (i + 1), d.getContentType(), d.getSizeBytes(), base + n++));
            }
            return new LoanApplicationResponse(
                    application.getId(),
                    application.getAmount(),
                    application.getTenureMonths(),
                    application.getRepaymentFrequency(),
                    application.getPurpose(),
                    application.getBusinessName(),
                    application.getBusinessAddress(),
                    application.getMonthlyIncome(),
                    application.getGuarantors().stream().map(GuarantorPayload::from).toList(),
                    application.allDocuments().size(),
                    docs,
                    application.getStatementPassword(),
                    application.getStatus(),
                    application.getStatus().label(),
                    application.getSubmittedAt(),
                    application.getReviewedAt(),
                    application.getRejectionReason(),
                    application.getLoanId(),
                    TermsOffer.forCustomer(application));
        }
    }

    /**
     * Terms the reviewing admin changed, as a whole set. Null on an
     * application priced as asked.
     *
     * @param amount           in naira, the amount lent: the amount applied for unless changed
     * @param flatRate         flat interest for the whole loan, as a fraction
     * @param repaymentFeeRate on each repayment, as a fraction of the instalment
     * @param agreedAt         when the customer agreed; null while they have not
     */
    public record TermsOffer(
            BigDecimal amount,
            int months,
            BigDecimal flatRate,
            BigDecimal managementFee,
            BigDecimal repaymentFeeRate,
            String note,
            Instant offeredAt,
            String offeredBy,
            Instant agreedAt) {

        public static TermsOffer of(LoanApplication application) {
            if (!application.hasProposal()) {
                return null;
            }
            return new TermsOffer(
                    application.offeredAmount(),
                    application.getProposedMonths(),
                    application.getProposedFlatRate(),
                    application.getProposedManagementFee(),
                    application.getProposedRepaymentFeeRate(),
                    application.getProposalNote(),
                    application.getProposedAt(),
                    application.getProposedBy(),
                    application.getTermsAgreedAt());
        }

        /** The same, without which admin sent it: the customer is told by the team, not a person's email. */
        public static TermsOffer forCustomer(LoanApplication application) {
            TermsOffer offer = of(application);
            return offer == null ? null : new TermsOffer(offer.amount(), offer.months(), offer.flatRate(), offer.managementFee(),
                    offer.repaymentFeeRate(), offer.note(), offer.offeredAt(), null, offer.agreedAt());
        }
    }

    /** A row in the admin queue. Enough to triage, not enough to decide on. */
    public record AdminApplicationRow(
            UUID id,
            UUID userId,
            String customerName,
            String customerRef,
            BigDecimal amount,
            int tenureMonths,
            RepaymentFrequency repaymentFrequency,
            String purpose,
            String businessName,
            LoanApplicationStatus status,
            String statusLabel,
            Instant submittedAt,
            Instant reviewedAt,
            String reviewedBy,
            boolean termsChanged,
            boolean termsAgreed) {

        public static AdminApplicationRow from(LoanApplication application) {
            return new AdminApplicationRow(
                    application.getId(),
                    application.getUserId(),
                    application.getCustomerName(),
                    application.getCustomerRef(),
                    application.getAmount(),
                    application.getTenureMonths(),
                    application.getRepaymentFrequency(),
                    application.getPurpose(),
                    application.getBusinessName(),
                    application.getStatus(),
                    application.getStatus().label(),
                    application.getSubmittedAt(),
                    application.getReviewedAt(),
                    application.getReviewedBy(),
                    application.hasProposal(),
                    application.hasAgreedTerms());
        }
    }

    /**
     * The whole file, for the admin who has to decide it.
     *
     * <p>The document URLs are signed and expiring, and opening one is written
     * to the audit log. A bank statement says more about a person than anything
     * else they will ever send us.
     */
    public record AdminApplicationDetail(
            UUID id,
            UUID userId,
            String customerName,
            String customerRef,
            BigDecimal amount,
            int tenureMonths,
            RepaymentFrequency repaymentFrequency,
            String purpose,
            String businessName,
            String businessAddress,
            BigDecimal monthlyIncome,
            List<GuarantorPayload> guarantors,
            ApplicationDocument bankStatement,
            String statementPassword,
            ApplicationDocument selfie,
            List<ApplicationDocument> businessPhotos,
            LoanApplicationStatus status,
            String statusLabel,
            Instant submittedAt,
            Instant reviewedAt,
            String reviewedBy,
            String rejectionReason,
            UUID loanId,
            /** True when the applicant borrows on the loan-group terms. */
            boolean groupPricing,
            TermsOffer offer) {

        public static AdminApplicationDetail from(
                LoanApplication application, Function<String, String> urlFor, boolean groupPricing) {

            List<ApplicationDocument> photos = new java.util.ArrayList<>();
            List<StoredDocument> stored = application.getBusinessPhotos();
            for (int i = 0; i < stored.size(); i++) {
                photos.add(ApplicationDocument.of(
                        "Business premises " + (i + 1), stored.get(i), urlFor));
            }

            return new AdminApplicationDetail(
                    application.getId(),
                    application.getUserId(),
                    application.getCustomerName(),
                    application.getCustomerRef(),
                    application.getAmount(),
                    application.getTenureMonths(),
                    application.getRepaymentFrequency(),
                    application.getPurpose(),
                    application.getBusinessName(),
                    application.getBusinessAddress(),
                    application.getMonthlyIncome(),
                    application.getGuarantors().stream().map(GuarantorPayload::from).toList(),
                    application.getBankStatement() == null
                            ? null
                            : ApplicationDocument.of(
                                    "Bank statement", application.getBankStatement(), urlFor),
                    application.getStatementPassword(),
                    application.getSelfie() == null
                            ? null
                            : ApplicationDocument.of(
                                    "The applicant", application.getSelfie(), urlFor),
                    photos,
                    application.getStatus(),
                    application.getStatus().label(),
                    application.getSubmittedAt(),
                    application.getReviewedAt(),
                    application.getReviewedBy(),
                    application.getRejectionReason(),
                    application.getLoanId(),
                    groupPricing,
                    TermsOffer.of(application));
        }
    }

    /** An approval, with an optional note for the record. */
    public record ApproveApplicationRequest(
            @Size(max = 1000, message = "That note is too long.")
            String note) {
    }

    /**
     * A refusal.
     *
     * <p>The reason is required and is shown to the customer verbatim. Write it
     * for them.
     */
    /**
     * Changed terms to send back to the customer. Rates are percentages here,
     * as an admin types them: 30 for 30%. Any left out keep what it has now.
     */
    public record OfferTermsRequest(
            @DecimalMin(value = "1", message = "Enter the amount to lend.")
            BigDecimal amount,

            @Min(value = 1, message = "A loan runs for at least a month.")
            @Max(value = 60, message = "That tenure is not offered.")
            Integer months,

            @DecimalMin(value = "0", message = "The interest rate cannot be negative.")
            @jakarta.validation.constraints.DecimalMax(value = "100", message = "The interest rate cannot be above 100%.")
            BigDecimal interestRatePct,

            @DecimalMin(value = "0", message = "The management fee cannot be negative.")
            BigDecimal managementFee,

            @DecimalMin(value = "0", message = "The transaction fee cannot be negative.")
            @jakarta.validation.constraints.DecimalMax(value = "20", message = "The transaction fee cannot be above 20%.")
            BigDecimal transactionFeePct,

            @Size(max = 1000, message = "That note is too long.")
            String note) {
    }

    public record AgreeTermsRequest(
            @NotBlank(message = "Enter your PIN.")
            String pin) {
    }

    public record RejectApplicationRequest(
            @NotBlank(message = "Say why this was declined. The customer is shown what you write.")
            @Size(min = 10, max = 1000,
                    message = "Give the customer a sentence they can act on.")
            String reason) {
    }
}
