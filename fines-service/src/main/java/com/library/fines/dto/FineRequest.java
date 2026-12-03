package com.library.fines.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

public record FineRequest(
        @NotBlank String loanId,
        @NotBlank String memberId,
        @Min(1) int daysOverdue
) {
}
