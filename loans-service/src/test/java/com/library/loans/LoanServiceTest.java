package com.library.loans;

import com.library.shared.ApiResponse;
import com.library.shared.BusinessRuleException;
import com.library.loans.client.BooksClient;
import com.library.loans.client.FineCommand;
import com.library.loans.client.FinesClient;
import com.library.loans.client.MemberSummary;
import com.library.loans.client.MembersClient;
import com.library.loans.client.UnpaidTotal;
import com.library.loans.dto.LoanResponse;
import com.library.loans.entity.Loan;
import com.library.loans.entity.LoanStatus;
import com.library.loans.repository.LoanRepository;
import com.library.loans.service.LoanService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LoanServiceTest {

    @Mock
    private LoanRepository loanRepository;
    @Mock
    private MembersClient membersClient;
    @Mock
    private BooksClient booksClient;
    @Mock
    private FinesClient finesClient;
    @InjectMocks
    private LoanService loanService;

    private static final String MEMBER_ID = "1";
    private static final String BOOK_ID = "2";

    @BeforeEach
    void setUp() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("1", "token",
                        List.of(new SimpleGrantedAuthority("ROLE_LIBRARIAN"))));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void borrow_fiveActiveLoans_throws409() {
        activeMember();
        when(loanRepository.countByMemberIdAndStatus(MEMBER_ID, LoanStatus.ACTIVE)).thenReturn(5L);

        BusinessRuleException ex = assertThrows(BusinessRuleException.class,
                () -> loanService.borrow(MEMBER_ID, BOOK_ID));

        assertTrue(ex.getMessage().contains("limit"));
        verify(booksClient, never()).checkout(anyString());
    }

    @Test
    void borrow_overdueLoan_throws409() {
        activeMember();
        when(loanRepository.countByMemberIdAndStatus(MEMBER_ID, LoanStatus.ACTIVE)).thenReturn(0L);
        when(loanRepository.existsByMemberIdAndStatusAndDueDateBefore(
                eq(MEMBER_ID), eq(LoanStatus.ACTIVE), any(LocalDate.class))).thenReturn(true);

        assertThrows(BusinessRuleException.class, () -> loanService.borrow(MEMBER_ID, BOOK_ID));
        verify(booksClient, never()).checkout(anyString());
    }

    @Test
    void borrow_unpaidFine_throws409() {
        activeMember();
        when(loanRepository.countByMemberIdAndStatus(MEMBER_ID, LoanStatus.ACTIVE)).thenReturn(0L);
        when(loanRepository.existsByMemberIdAndStatusAndDueDateBefore(
                eq(MEMBER_ID), eq(LoanStatus.ACTIVE), any(LocalDate.class))).thenReturn(false);
        when(finesClient.getUnpaidTotal(MEMBER_ID)).thenReturn(ApiResponse.ok(200,
                new UnpaidTotal(new BigDecimal("5.00"))));

        assertThrows(BusinessRuleException.class, () -> loanService.borrow(MEMBER_ID, BOOK_ID));
        verify(booksClient, never()).checkout(anyString());
    }

    @Test
    void borrow_success_setsDueDatePlus14AndActiveStatus() {
        activeMember();
        when(loanRepository.countByMemberIdAndStatus(MEMBER_ID, LoanStatus.ACTIVE)).thenReturn(0L);
        when(loanRepository.existsByMemberIdAndStatusAndDueDateBefore(
                eq(MEMBER_ID), eq(LoanStatus.ACTIVE), any(LocalDate.class))).thenReturn(false);
        when(finesClient.getUnpaidTotal(MEMBER_ID)).thenReturn(ApiResponse.ok(200, noUnpaid()));
        when(loanRepository.save(any(Loan.class))).thenAnswer(inv -> inv.getArgument(0));

        LoanResponse response = loanService.borrow(MEMBER_ID, BOOK_ID);

        ArgumentCaptor<Loan> captor = ArgumentCaptor.forClass(Loan.class);
        verify(loanRepository).save(captor.capture());
        Loan saved = captor.getValue();
        assertEquals(saved.getLoanDate().plusDays(14), saved.getDueDate());
        assertEquals(LoanStatus.ACTIVE, saved.getStatus());
        assertEquals(0, saved.getRenewalCount());
        assertEquals(saved.getDueDate(), response.dueDate());
        verify(booksClient).checkout(BOOK_ID);
    }

    @Test
    void borrow_saveFails_compensatesBookCheckout() {
        activeMember();
        when(loanRepository.countByMemberIdAndStatus(MEMBER_ID, LoanStatus.ACTIVE)).thenReturn(0L);
        when(loanRepository.existsByMemberIdAndStatusAndDueDateBefore(
                eq(MEMBER_ID), eq(LoanStatus.ACTIVE), any(LocalDate.class))).thenReturn(false);
        when(finesClient.getUnpaidTotal(MEMBER_ID)).thenReturn(ApiResponse.ok(200, noUnpaid()));
        when(loanRepository.save(any(Loan.class))).thenThrow(new RuntimeException("db down"));

        assertThrows(RuntimeException.class, () -> loanService.borrow(MEMBER_ID, BOOK_ID));
        verify(booksClient).returnBook(BOOK_ID);
    }

    @Test
    void returnLoan_late_createsFine() {
        LocalDate dueDate = LocalDate.now().minusDays(16);
        Loan loan = activeLoan("10", dueDate, 0);
        when(loanRepository.findById("10")).thenReturn(Optional.of(loan));
        when(loanRepository.save(any(Loan.class))).thenAnswer(inv -> inv.getArgument(0));

        LoanResponse response = loanService.returnLoan("10");

        ArgumentCaptor<FineCommand> captor = ArgumentCaptor.forClass(FineCommand.class);
        verify(finesClient).createFine(captor.capture());
        assertEquals("10", captor.getValue().loanId());
        assertEquals(16, captor.getValue().daysOverdue());
        assertEquals(LocalDate.now(), loan.getReturnDate());
        assertEquals(LoanStatus.RETURNED, loan.getStatus());
        assertEquals(false, response.overdue());
        verify(booksClient).returnBook(BOOK_ID);
    }

    @Test
    void returnLoan_secondReturn_throws409() {
        Loan loan = new Loan(MEMBER_ID, BOOK_ID, LocalDate.now().minusDays(9),
                LocalDate.now().plusDays(5), LoanStatus.RETURNED, 0);
        loan.setReturnDate(LocalDate.now());
        ReflectionTestUtils.setField(loan, "id", "10");
        when(loanRepository.findById("10")).thenReturn(Optional.of(loan));

        assertThrows(BusinessRuleException.class, () -> loanService.returnLoan("10"));
        verifyNoInteractions(finesClient, booksClient);
    }

    @Test
    void renew_thirdRenewal_throws409() {
        Loan loan = activeLoan("10", LocalDate.now().plusDays(10), 2);
        when(loanRepository.findById("10")).thenReturn(Optional.of(loan));

        assertThrows(BusinessRuleException.class, () -> loanService.renew("10"));
        verify(loanRepository, never()).save(any(Loan.class));
    }

    private void activeMember() {
        when(membersClient.getMember(MEMBER_ID)).thenReturn(ApiResponse.ok(200, new MemberSummary("ACTIVE")));
    }

    private UnpaidTotal noUnpaid() {
        return new UnpaidTotal(BigDecimal.ZERO);
    }

    private Loan activeLoan(String id, LocalDate dueDate, int renewals) {
        Loan loan = new Loan(MEMBER_ID, BOOK_ID, dueDate.minusDays(14), dueDate,
                LoanStatus.ACTIVE, renewals);
        ReflectionTestUtils.setField(loan, "id", id);
        return loan;
    }
}
