package com.library.loans.controller;

import com.library.loans.dto.LoanRequest;
import com.library.loans.dto.LoanResponse;
import com.library.loans.entity.LoanStatus;
import com.library.loans.service.LoanService;
import com.library.shared.ApiResponse;
import com.library.shared.PageResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/loans")
public class LoanController {

    private final LoanService loanService;

    public LoanController(LoanService loanService) {
        this.loanService = loanService;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','LIBRARIAN')")
    public ResponseEntity<ApiResponse<LoanResponse>> borrow(@Valid @RequestBody LoanRequest request) {
        LoanResponse data = loanService.borrow(request.memberId(), request.bookId());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(201, data));
    }

    @PostMapping("/{id}/return")
    @PreAuthorize("hasAnyRole('ADMIN','LIBRARIAN')")
    public ResponseEntity<ApiResponse<LoanResponse>> returnLoan(
            @PathVariable String id) {
        return ResponseEntity.ok(ApiResponse.ok(200, loanService.returnLoan(id)));
    }

    @PostMapping("/{id}/renew")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<LoanResponse>> renew(
            @PathVariable String id) {
        return ResponseEntity.ok(ApiResponse.ok(200, loanService.renew(id)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<LoanResponse>> get(
            @PathVariable String id) {
        return ResponseEntity.ok(ApiResponse.ok(200, loanService.get(id)));
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<PageResponse<LoanResponse>>> list(
            @RequestParam(required = false) String memberId,
            @RequestParam(required = false) LoanStatus status,
            @RequestParam(required = false) Boolean overdue,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ApiResponse.ok(200, loanService.list(memberId, status, overdue, page, size)));
    }
}
