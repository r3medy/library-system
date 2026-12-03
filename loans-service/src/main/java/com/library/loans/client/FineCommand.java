package com.library.loans.client;

public record FineCommand(String loanId, String memberId, int daysOverdue) {
}
