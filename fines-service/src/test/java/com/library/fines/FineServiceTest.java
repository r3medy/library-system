package com.library.fines;

import com.library.shared.BusinessRuleException;
import com.library.fines.dto.FineRequest;
import com.library.fines.dto.FineResponse;
import com.library.fines.dto.UnpaidTotalResponse;
import com.library.fines.entity.Fine;
import com.library.fines.entity.FineStatus;
import com.library.fines.repository.FineRepository;
import com.library.fines.service.FineService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FineServiceTest {

    @Mock
    private FineRepository fineRepository;

    @InjectMocks
    private FineService fineService;

    private static Authentication auth(String name, String role) {
        return new UsernamePasswordAuthenticationToken(name, "n/a",
                List.of(new SimpleGrantedAuthority(role)));
    }

    private static Fine fine(String id, String memberId, FineStatus status) {
        Fine fine = new Fine();
        fine.setId(id);
        fine.setLoanId("loan-" + id);
        fine.setMemberId(memberId);
        fine.setAmount(new BigDecimal("2.00"));
        fine.setStatus(status);
        return fine;
    }

    @Test
    void create_calculatesAmountFromDaysOverdue() {
        when(fineRepository.findByLoanId("10")).thenReturn(Optional.empty());
        when(fineRepository.save(any(Fine.class))).thenAnswer(inv -> {
            Fine saved = inv.getArgument(0);
            saved.setId("1");
            return saved;
        });

        FineResponse response = fineService.create(new FineRequest("10", "5", 3));

        assertEquals(0, new BigDecimal("1.50").compareTo(response.amount()));
        assertEquals(FineStatus.UNPAID, response.status());
        assertEquals("5", response.memberId());
    }

    @Test
    void create_duplicateLoan_rejects() {
        when(fineRepository.findByLoanId("10")).thenReturn(Optional.of(fine("1", "5", FineStatus.UNPAID)));

        assertThrows(BusinessRuleException.class,
                () -> fineService.create(new FineRequest("10", "5", 3)));
        verify(fineRepository, never()).save(any());
    }

    @Test
    void pay_alreadyPaid_rejects() {
        when(fineRepository.findById("2")).thenReturn(Optional.of(fine("2", "5", FineStatus.PAID)));

        assertThrows(BusinessRuleException.class, () -> fineService.pay("2"));
        verify(fineRepository, never()).save(any());
    }

    @Test
    void pay_unpaid_setsPaidStatusAndTimestamp() {
        Fine unpaid = fine("2", "5", FineStatus.UNPAID);
        when(fineRepository.findById("2")).thenReturn(Optional.of(unpaid));
        when(fineRepository.save(any(Fine.class))).thenAnswer(inv -> inv.getArgument(0));

        FineResponse response = fineService.pay("2");

        assertEquals(FineStatus.PAID, response.status());
        assertNotNull(response.paidAt());
    }

    @Test
    void unpaidTotal_sumsUnpaidFines() {
        when(fineRepository.findByMemberIdAndStatus("5", FineStatus.UNPAID))
                .thenReturn(List.of(fine("1", "5", FineStatus.UNPAID), fine("2", "5", FineStatus.UNPAID)));

        UnpaidTotalResponse response = fineService.unpaidTotal("5", auth("5", "ROLE_MEMBER"));

        assertEquals("5", response.memberId());
        assertEquals(0, new BigDecimal("4.00").compareTo(response.unpaidTotal()));
    }

    @Test
    void get_otherMember_rejects() {
        when(fineRepository.findById("3")).thenReturn(Optional.of(fine("3", "7", FineStatus.UNPAID)));

        assertThrows(AccessDeniedException.class,
                () -> fineService.get("3", auth("9", "ROLE_MEMBER")));
    }

    @Test
    void get_staff_canReadAnyFine() {
        when(fineRepository.findById("3")).thenReturn(Optional.of(fine("3", "7", FineStatus.UNPAID)));

        FineResponse response = fineService.get("3", auth("1", "ROLE_LIBRARIAN"));

        assertEquals("3", response.id());
    }
}
