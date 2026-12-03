package com.library.members.dto;

import jakarta.validation.constraints.NotBlank;

public record UpdateMemberRequest(
        @NotBlank String fullName,
        @NotBlank String phone
) {
}
