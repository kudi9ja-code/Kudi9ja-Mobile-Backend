package com.quadrilateral.kudi9ja.domain.admin;

import com.quadrilateral.kudi9ja.domain.loan.ImportedLoan;
import com.quadrilateral.kudi9ja.domain.loan.ImportedLoanRepository;
import com.quadrilateral.kudi9ja.domain.loanapplication.LoanApplication;
import com.quadrilateral.kudi9ja.domain.loanapplication.LoanApplicationRepository;
import com.quadrilateral.kudi9ja.domain.user.User;
import com.quadrilateral.kudi9ja.domain.user.UserRepository;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Who works under SUBEB, the State Universal Basic Education Board.
 *
 * <p>There is no field for it, so a person counts when SUBEB is written in
 * their own details: on the account, in the file an admin entered for them, or
 * as the business on one of their applications. Guarantors and loan purposes
 * are left out, because those can name SUBEB for somebody who is not there.
 *
 * <p>The Overview tile and the customer filter both ask here, so the number on
 * one is always the list behind the other.
 */
@Service
public class SubebService {

    private final UserRepository users;
    private final ImportedLoanRepository imports;
    private final LoanApplicationRepository applications;

    public SubebService(
            UserRepository users, ImportedLoanRepository imports, LoanApplicationRepository applications) {
        this.users = users;
        this.imports = imports;
        this.applications = applications;
    }

    /** Every account whose holder is under SUBEB. */
    @Transactional(readOnly = true)
    public Set<UUID> customerIds() {
        Set<UUID> ids = new HashSet<>();
        for (User u : users.findAll()) {
            if (mentions(u.getFullName(), u.getEmail(), u.getAddress())) {
                ids.add(u.getId());
            }
        }
        for (ImportedLoan paper : imports.findAll()) {
            if (paper.getUserId() != null && matches(paper)) {
                ids.add(paper.getUserId());
            }
        }
        for (LoanApplication a : applications.findAll()) {
            if (mentions(a.getBusinessName(), a.getBusinessAddress())) {
                ids.add(a.getUserId());
            }
        }
        return ids;
    }

    /** Whether the borrower on a loan entered by hand is under SUBEB. */
    public static boolean matches(ImportedLoan paper) {
        return mentions(
                paper.getFullName(), paper.getEmail(), paper.getAddress(), paper.getOccupation(),
                paper.getBusinessName(), paper.getBusinessAddress(), paper.getNotes());
    }

    static boolean mentions(String... details) {
        for (String detail : details) {
            if (detail == null) {
                continue;
            }
            String text = detail.toLowerCase(Locale.ROOT);
            // "S.U.B.E.B" is the same board; so is its name in full.
            if (text.replace(".", "").contains("subeb")
                    || text.replaceAll("\\s+", " ").contains("universal basic education")) {
                return true;
            }
        }
        return false;
    }
}
