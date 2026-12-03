package com.library.loans;

import com.library.loans.controller.LoanController;
import com.library.loans.dto.LoanResponse;
import com.library.loans.entity.LoanStatus;
import com.library.loans.service.LoanService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = LoanController.class)
class LoanControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private LoanService loanService;

    @TestConfiguration
    @EnableMethodSecurity
    static class MethodSecurityConfig {
    }

    @Test
    @WithMockUser(username = "1", roles = "LIBRARIAN")
    void borrow_validBody_returns201Wrapper() throws Exception {
        when(loanService.borrow("1", "2")).thenReturn(sampleResponse());

        mockMvc.perform(post("/api/loans")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"memberId\":\"1\",\"bookId\":\"2\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").doesNotExist())
                .andExpect(jsonPath("$.statusCode").value(201))
                .andExpect(jsonPath("$.message").value("Created"))
                .andExpect(jsonPath("$.data.id").value("1"))
                .andExpect(jsonPath("$.error").isMap())
                .andExpect(jsonPath("$.error").isEmpty());
    }

    @Test
    @WithMockUser(username = "1", roles = "LIBRARIAN")
    void borrow_invalidBody_returns400() throws Exception {
        mockMvc.perform(post("/api/loans")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"memberId\":\"\",\"bookId\":\"2\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(username = "1", roles = "MEMBER")
    void get_anotherMembersLoan_returns403() throws Exception {
        when(loanService.get("2")).thenThrow(new AccessDeniedException("Access denied"));

        mockMvc.perform(get("/api/loans/2"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "1", roles = "MEMBER")
    void get_ownLoan_returns200Wrapper() throws Exception {
        when(loanService.get("1")).thenReturn(sampleResponse());

        mockMvc.perform(get("/api/loans/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").doesNotExist())
                .andExpect(jsonPath("$.statusCode").value(200))
                .andExpect(jsonPath("$.message").value("OK"))
                .andExpect(jsonPath("$.data.memberId").value("1"))
                .andExpect(jsonPath("$.error").isMap())
                .andExpect(jsonPath("$.error").isEmpty());
    }

    private LoanResponse sampleResponse() {
        return new LoanResponse("1", "1", "2", LocalDate.now(), LocalDate.now().plusDays(14),
                null, LoanStatus.ACTIVE, 0, false);
    }
}
