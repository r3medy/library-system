package com.library.members.dto;

public record TokenResponse(
        String accessToken,
        String tokenType,
        long expiresIn
) {
}
