package com.library.loans.service;

import com.library.shared.PageResponse;
import com.library.shared.BusinessRuleException;
import com.library.shared.NotFoundException;
import com.library.loans.client.BooksClient;
import com.library.loans.client.FineCommand;
import com.library.loans.client.FinesClient;
import com.library.loans.client.MembersClient;
import com.library.loans.dto.LoanResponse;
import com.library.loans.entity.Loan;
import com.library.loans.entity.LoanStatus;
import com.library.loans.repository.LoanRepository;
import feign.FeignException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
public class LoanService {
    static final int MAX_ACTIVE_LOANS = 5;
    static final int LOAN_DAYS = 14;
    static final int MAX_RENEWALS = 2;

    private final LoanRepository loanRepository;
    private final MembersClient membersClient;
    private final BooksClient booksClient;
    private final FinesClient finesClient;

    public LoanService(LoanRepository loanRepository, MembersClient membersClient,
                       BooksClient booksClient, FinesClient finesClient) {
        this.loanRepository = loanRepository;
        this.membersClient = membersClient;
        this.booksClient = booksClient;
        this.finesClient = finesClient;
    }

    public LoanResponse borrow(String memberId, String bookId) {
        var member = membersClient.getMember(memberId).data();
        if (!"ACTIVE".equals(member.status())) {
            throw new BusinessRuleException("Member is not active");
        }

        if (loanRepository.countByMemberIdAndStatus(memberId, LoanStatus.ACTIVE) >= MAX_ACTIVE_LOANS) {
            throw new BusinessRuleException("Member has reached the active loan limit");
        }

        LocalDate today = LocalDate.now();
        if (loanRepository.existsByMemberIdAndStatusAndDueDateBefore(memberId, LoanStatus.ACTIVE, today)) {
            throw new BusinessRuleException("Member has an overdue loan");
        }

        if (finesClient.getUnpaidTotal(memberId).data().unpaidTotal().signum() > 0) {
            throw new BusinessRuleException("Member has unpaid fines");
        }

        booksClient.checkout(bookId);

        Loan loan = new Loan(memberId, bookId, today, today.plusDays(LOAN_DAYS), LoanStatus.ACTIVE, 0);
        try {
            loan = loanRepository.save(loan);
        } catch (RuntimeException e) {
            // Known limit: no distributed transaction. Undo the remote copy checkout on local failure.
            booksClient.returnBook(bookId);
            throw e;
        }
        return LoanResponse.from(loan);
    }

    public LoanResponse returnLoan(String id) {
        Loan loan = loanRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Loan not found: " + id));
        if (loan.getStatus() != LoanStatus.ACTIVE) {
            throw new BusinessRuleException("Loan is not active");
        }

        LocalDate today = LocalDate.now();
        if (today.isAfter(loan.getDueDate())) {
            long daysOverdue = ChronoUnit.DAYS.between(loan.getDueDate(), today);
            try {
                finesClient.createFine(new FineCommand(loan.getId(), loan.getMemberId(), (int) daysOverdue));
            } catch (FeignException ex) {
                if (ex.status() != 409) {
                    throw ex;
                }
                // A fine for this loan already exists. Treat it as success.
            }
        }

        booksClient.returnBook(loan.getBookId());
        loan.setReturnDate(today);
        loan.setStatus(LoanStatus.RETURNED);
        return LoanResponse.from(loanRepository.save(loan));
    }

    public LoanResponse renew(String id) {
        Loan loan = loanRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Loan not found: " + id));
        checkOwner(loan);
        if (loan.getStatus() != LoanStatus.ACTIVE) {
            throw new BusinessRuleException("Loan is not active");
        }
        if (loan.getRenewalCount() >= MAX_RENEWALS) {
            throw new BusinessRuleException("Maximum renewals reached");
        }
        if (loan.getDueDate().isBefore(LocalDate.now())) {
            throw new BusinessRuleException("Overdue loan cannot be renewed");
        }
        loan.setDueDate(loan.getDueDate().plusDays(LOAN_DAYS));
        loan.setRenewalCount(loan.getRenewalCount() + 1);
        return LoanResponse.from(loanRepository.save(loan));
    }

    public LoanResponse get(String id) {
        Loan loan = loanRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Loan not found: " + id));
        checkOwner(loan);
        return LoanResponse.from(loan);
    }

    public PageResponse<LoanResponse> list(String memberId, LoanStatus status, Boolean overdue,
                                           int page, int size) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        boolean staff = isStaff(auth);
        String target = staff ? memberId : auth.getName();
        if (!staff && memberId != null && !memberId.equals(target)) {
            throw new AccessDeniedException("Access denied");
        }

        Page<Loan> result = loanRepository.search(target, status, overdue,
                LocalDate.now(), PageRequest.of(page, size));
        List<LoanResponse> content = result.getContent().stream().map(LoanResponse::from).toList();
        return new PageResponse<>(content, result.getNumber(), result.getSize(), result.getTotalElements());
    }

    private void checkOwner(Loan loan) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (!isStaff(auth) && (auth == null || !loan.getMemberId().equals(auth.getName()))) {
            throw new AccessDeniedException("Access denied");
        }
    }

    private boolean isStaff(Authentication auth) {
        return auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority())
                        || "ROLE_LIBRARIAN".equals(a.getAuthority()));
    }
}
