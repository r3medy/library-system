package com.library.fines.dto;

import com.library.fines.entity.Fine;
import com.library.fines.entity.FineStatus;
import java.math.BigDecimal;
import java.time.Instant;

public record FineResponse(
        String id,
        String loanId,
        String memberId,
        BigDecimal amount,
        FineStatus status,
        Instant createdAt,
        Instant paidAt
) {
    public static FineResponse from(Fine fine) {
        return new FineResponse(
                fine.getId(),
                fine.getLoanId(),
                fine.getMemberId(),
                fine.getAmount(),
                fine.getStatus(),
                fine.getCreatedAt(),
                fine.getPaidAt()
        );
    }
}
