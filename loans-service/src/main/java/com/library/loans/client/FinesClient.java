package com.library.loans.client;

import com.library.shared.ApiResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

@FeignClient(name = "fines-service")
public interface FinesClient {

    @GetMapping("/api/fines/members/{memberId}/unpaid-total")
    ApiResponse<UnpaidTotal> getUnpaidTotal(@PathVariable("memberId") String memberId);

    @PostMapping("/api/fines")
    void createFine(@RequestBody FineCommand command);
}
