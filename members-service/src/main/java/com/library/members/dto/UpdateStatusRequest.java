package com.library.members.dto;

import com.library.members.entity.MemberStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateStatusRequest(
        @NotNull MemberStatus status
) {
}
