package com.library.loans.client;

import com.library.shared.ApiResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "members-service")
public interface MembersClient {

    @GetMapping("/api/members/{id}")
    ApiResponse<MemberSummary> getMember(@PathVariable("id") String id);
}
