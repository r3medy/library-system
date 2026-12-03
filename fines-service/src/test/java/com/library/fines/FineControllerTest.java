package com.library.fines;

import com.library.fines.controller.FineController;
import com.library.fines.dto.FineResponse;
import com.library.fines.dto.UnpaidTotalResponse;
import com.library.fines.entity.FineStatus;
import com.library.fines.service.FineService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = FineController.class)
@Import(FineControllerTest.MethodSecurityConfig.class)
@AutoConfigureMockMvc(addFilters = false)
class FineControllerTest {

    // ponytail: no filter chain in a web slice; method security needs only this.
    @TestConfiguration
    @EnableMethodSecurity
    static class MethodSecurityConfig {
    }

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private FineService fineService;

    private static void login(String memberId, String role) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(memberId, "n/a",
                        List.of(new SimpleGrantedAuthority("ROLE_" + role))));
    }

    @AfterEach
    void logout() {
        SecurityContextHolder.clearContext();
    }

    private static FineResponse response() {
        return new FineResponse("1", "10", "5", new BigDecimal("1.50"),
                FineStatus.UNPAID, Instant.now(), null);
    }

    @Test
    void create_valid_returns201Wrapper() throws Exception {
        login("1", "LIBRARIAN");
        when(fineService.create(any())).thenReturn(response());

        mockMvc.perform(post("/api/fines")
                        .contentType("application/json")
                        .content("{\"loanId\":\"10\",\"memberId\":\"5\",\"daysOverdue\":3}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").doesNotExist())
                .andExpect(jsonPath("$.statusCode").value(201))
                .andExpect(jsonPath("$.message").value("Created"))
                .andExpect(jsonPath("$.data.loanId").value("10"))
                .andExpect(jsonPath("$.data.status").value("UNPAID"))
                .andExpect(jsonPath("$.error").isMap())
                .andExpect(jsonPath("$.error").isEmpty());
    }

    @Test
    void create_invalidBody_returns400Wrapper() throws Exception {
        login("1", "LIBRARIAN");

        mockMvc.perform(post("/api/fines")
                        .contentType("application/json")
                        .content("{\"loanId\":\"\",\"memberId\":\"\",\"daysOverdue\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").doesNotExist())
                .andExpect(jsonPath("$.statusCode").value(400))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.data").isMap())
                .andExpect(jsonPath("$.data").isEmpty())
                .andExpect(jsonPath("$.error.loanId").exists());

        verifyNoInteractions(fineService);
    }

    @Test
    void create_member_forbidden() throws Exception {
        login("5", "MEMBER");

        mockMvc.perform(post("/api/fines")
                        .contentType("application/json")
                        .content("{\"loanId\":\"10\",\"memberId\":\"5\",\"daysOverdue\":3}"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(fineService);
    }

    @Test
    void unpaidTotal_otherMember_forbidden() throws Exception {
        login("99", "MEMBER");

        mockMvc.perform(get("/api/fines/members/42/unpaid-total"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(fineService);
    }

    @Test
    void unpaidTotal_owner_returns200Wrapper() throws Exception {
        login("42", "MEMBER");
        when(fineService.unpaidTotal(eq("42"), any()))
                .thenReturn(new UnpaidTotalResponse("42", new BigDecimal("3.00")));

        mockMvc.perform(get("/api/fines/members/42/unpaid-total"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").doesNotExist())
                .andExpect(jsonPath("$.statusCode").value(200))
                .andExpect(jsonPath("$.message").value("OK"))
                .andExpect(jsonPath("$.data.memberId").value("42"))
                .andExpect(jsonPath("$.error").isMap())
                .andExpect(jsonPath("$.error").isEmpty());
    }

    @Test
    void waive_librarian_forbidden() throws Exception {
        login("1", "LIBRARIAN");

        mockMvc.perform(post("/api/fines/1/waive"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(fineService);
    }
}
