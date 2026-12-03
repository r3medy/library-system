package com.library.fines.service;

import com.library.shared.PageResponse;
import com.library.shared.BusinessRuleException;
import com.library.shared.NotFoundException;
import com.library.fines.dto.FineRequest;
import com.library.fines.dto.FineResponse;
import com.library.fines.dto.UnpaidTotalResponse;
import com.library.fines.entity.Fine;
import com.library.fines.entity.FineStatus;
import com.library.fines.repository.FineRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Example;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;

@Service
public class FineService {

    private static final BigDecimal RATE_PER_DAY = new BigDecimal("0.50");

    private final FineRepository fineRepository;

    public FineService(FineRepository fineRepository) {
        this.fineRepository = fineRepository;
    }

    public FineResponse create(FineRequest request) {
        if (fineRepository.findByLoanId(request.loanId()).isPresent()) {
            throw new BusinessRuleException("Fine already exists for loan " + request.loanId());
        }
        Fine fine = new Fine();
        fine.setLoanId(request.loanId());
        fine.setMemberId(request.memberId());
        fine.setAmount(RATE_PER_DAY.multiply(BigDecimal.valueOf(request.daysOverdue())));
        fine.setStatus(FineStatus.UNPAID);
        fine.setCreatedAt(Instant.now());
        try {
            return FineResponse.from(fineRepository.save(fine));
        } catch (DataIntegrityViolationException e) {
            throw new BusinessRuleException("Fine already exists for loan " + request.loanId());
        }
    }

    public FineResponse get(String id, Authentication auth) {
        Fine fine = fineRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Fine not found: " + id));
        checkOwner(fine.getMemberId(), auth);
        return FineResponse.from(fine);
    }

    public PageResponse<FineResponse> list(String memberId, FineStatus status, int page, int size, Authentication auth) {
        if (!isStaff(auth)) {
            if (memberId != null) {
                checkOwner(memberId, auth);
            }
            memberId = auth.getName();
        }
        Fine probe = new Fine();
        probe.setMemberId(memberId);
        probe.setStatus(status);
        Page<Fine> fines = fineRepository.findAll(Example.of(probe), PageRequest.of(page, size));
        return new PageResponse<>(fines.map(FineResponse::from).getContent(), page, size, fines.getTotalElements());
    }

    public UnpaidTotalResponse unpaidTotal(String memberId, Authentication auth) {
        checkOwner(memberId, auth);
        BigDecimal total = fineRepository.findByMemberIdAndStatus(memberId, FineStatus.UNPAID).stream()
                .map(Fine::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new UnpaidTotalResponse(memberId, total);
    }

    public FineResponse pay(String id) {
        Fine fine = requireUnpaid(id);
        fine.setStatus(FineStatus.PAID);
        fine.setPaidAt(Instant.now());
        return FineResponse.from(fineRepository.save(fine));
    }

    public FineResponse waive(String id) {
        Fine fine = requireUnpaid(id);
        fine.setStatus(FineStatus.WAIVED);
        return FineResponse.from(fineRepository.save(fine));
    }

    private Fine requireUnpaid(String id) {
        Fine fine = fineRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Fine not found: " + id));
        if (fine.getStatus() != FineStatus.UNPAID) {
            throw new BusinessRuleException("Fine is not unpaid: " + id);
        }
        return fine;
    }

    private void checkOwner(String memberId, Authentication auth) {
        if (isStaff(auth)) {
            return;
        }
        if (memberId == null || !memberId.equals(auth.getName())) {
            throw new AccessDeniedException("Access denied");
        }
    }


    private boolean isStaff(Authentication auth) {
        return auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(a -> "ROLE_ADMIN".equals(a) || "ROLE_LIBRARIAN".equals(a));
    }
}
