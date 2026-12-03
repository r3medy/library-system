package com.library.fines.dto;

import java.math.BigDecimal;

public record UnpaidTotalResponse(
        String memberId,
        BigDecimal unpaidTotal
) {
}
