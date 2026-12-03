package com.library.members.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank String fullName,
        @NotBlank @Email String email,
        @Size(min = 8, max = 72) String password,
        @Pattern(regexp = "^[0-9+\\-\\s()]{7,20}$") String phone
) {
}
