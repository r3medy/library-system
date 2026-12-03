package com.library.fines.controller;

import com.library.fines.dto.FineRequest;
import com.library.fines.dto.FineResponse;
import com.library.fines.dto.UnpaidTotalResponse;
import com.library.fines.entity.FineStatus;
import com.library.fines.service.FineService;
import com.library.shared.ApiResponse;
import com.library.shared.PageResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/fines")
public class FineController {

    private final FineService fineService;

    public FineController(FineService fineService) {
        this.fineService = fineService;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','LIBRARIAN')")
    public ResponseEntity<ApiResponse<FineResponse>> create(@Valid @RequestBody FineRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(201, fineService.create(request)));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','LIBRARIAN','MEMBER')")
    public ResponseEntity<ApiResponse<PageResponse<FineResponse>>> list(
            @RequestParam(required = false) String memberId,
            @RequestParam(required = false) FineStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            Authentication auth) {
        return ResponseEntity.ok(ApiResponse.ok(200, fineService.list(memberId, status, page, size, auth)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','LIBRARIAN','MEMBER')")
    public ResponseEntity<ApiResponse<FineResponse>> get(
            @PathVariable String id, Authentication auth) {
        return ResponseEntity.ok(ApiResponse.ok(200, fineService.get(id, auth)));
    }

    @GetMapping("/members/{memberId}/unpaid-total")
    @PreAuthorize("hasAnyRole('ADMIN','LIBRARIAN') or #memberId == authentication.name")
    public ResponseEntity<ApiResponse<UnpaidTotalResponse>> unpaidTotal(
            @PathVariable String memberId, Authentication auth) {
        return ResponseEntity.ok(ApiResponse.ok(200, fineService.unpaidTotal(memberId, auth)));
    }

    @PostMapping("/{id}/pay")
    @PreAuthorize("hasAnyRole('ADMIN','LIBRARIAN')")
    public ResponseEntity<ApiResponse<FineResponse>> pay(
            @PathVariable String id) {
        return ResponseEntity.ok(ApiResponse.ok(200, fineService.pay(id)));
    }

    @PostMapping("/{id}/waive")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<FineResponse>> waive(
            @PathVariable String id) {
        return ResponseEntity.ok(ApiResponse.ok(200, fineService.waive(id)));
    }
}
