package com.library.loans.dto;

import com.library.loans.entity.Loan;
import com.library.loans.entity.LoanStatus;
import java.time.LocalDate;

public record LoanResponse(
        String id,
        String memberId,
        String bookId,
        LocalDate loanDate,
        LocalDate dueDate,
        LocalDate returnDate,
        LoanStatus status,
        int renewalCount,
        boolean overdue
) {

    public static LoanResponse from(Loan loan) {
        boolean overdue = loan.getStatus() == LoanStatus.ACTIVE
                && loan.getDueDate() != null
                && loan.getDueDate().isBefore(LocalDate.now());
        return new LoanResponse(loan.getId(), loan.getMemberId(), loan.getBookId(),
                loan.getLoanDate(), loan.getDueDate(), loan.getReturnDate(), loan.getStatus(),
                loan.getRenewalCount(), overdue);
    }
}
