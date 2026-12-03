package com.library.books.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record BookRequest(

        @NotBlank
        @Pattern(regexp = "^[0-9Xx\\-]{10,17}$", message = "must be a valid ISBN")
        String isbn,

        @NotBlank
        String title,

        @NotBlank
        String author,

        String category,

        @Min(value = 1400, message = "must be a valid publication year")
        Integer publishedYear,

        @Min(value = 1, message = "must be at least 1")
        int totalCopies
) {
}
