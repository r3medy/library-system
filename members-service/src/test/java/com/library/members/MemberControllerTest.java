package com.library.members;

import com.library.shared.PageResponse;
import com.library.members.controller.MemberController;
import com.library.members.dto.MemberResponse;
import com.library.members.entity.MemberStatus;
import com.library.members.entity.Role;
import com.library.members.service.MemberService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = MemberController.class)
@Import(MemberControllerTest.MethodSecurityConfig.class)
@AutoConfigureMockMvc(addFilters = false)
class MemberControllerTest {

    // ponytail: no filter chain in a web slice; method security needs only this.
    @TestConfiguration
    @EnableMethodSecurity
    static class MethodSecurityConfig {
        // @WebMvcTest excludes common's SecurityConfig; MembersApplication.jwtEncoder still needs this.
        @Bean
        SecretKey jwtSecretKey() {
            return new SecretKeySpec("test-only-secret-key-at-least-32-bytes".getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private MemberService memberService;

    private static void login(String memberId, String role) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(memberId, "n/a",
                        List.of(new SimpleGrantedAuthority("ROLE_" + role))));
    }

    @AfterEach
    void logout() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void get_returnsWrappedResponseWithoutPasswordHash() throws Exception {
        login("1", "ADMIN");
        when(memberService.get("1")).thenReturn(sample());

        mockMvc.perform(get("/api/members/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").doesNotExist())
                .andExpect(jsonPath("$.statusCode").value(200))
                .andExpect(jsonPath("$.message").value("OK"))
                .andExpect(jsonPath("$.error").isMap())
                .andExpect(jsonPath("$.error").isEmpty())
                .andExpect(jsonPath("$.data.id").value("1"))
                .andExpect(jsonPath("$.data.email").value("alice@example.com"))
                .andExpect(jsonPath("$.data.passwordHash").doesNotExist());
    }

    @Test
    void list_returnsWrappedPageResponse() throws Exception {
        login("1", "ADMIN");
        PageResponse<MemberResponse> page = new PageResponse<>(List.of(sample()), 0, 20, 1);
        when(memberService.list(anyInt(), anyInt())).thenReturn(page);

        mockMvc.perform(get("/api/members"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").doesNotExist())
                .andExpect(jsonPath("$.statusCode").value(200))
                .andExpect(jsonPath("$.message").value("OK"))
                .andExpect(jsonPath("$.data.content[0].id").value("1"))
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.error").isMap())
                .andExpect(jsonPath("$.error").isEmpty());
    }

    @Test
    void get_ownerCanReadOwnRecord() throws Exception {
        login("7", "MEMBER");
        when(memberService.get("7")).thenReturn(sample());

        mockMvc.perform(get("/api/members/7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusCode").value(200))
                .andExpect(jsonPath("$.message").value("OK"));
    }

    @Test
    void list_memberRole_isForbidden() throws Exception {
        login("7", "MEMBER");

        mockMvc.perform(get("/api/members"))
                .andExpect(status().isForbidden());
    }

    @Test
    void changeRole_librarian_isForbidden() throws Exception {
        login("1", "LIBRARIAN");

        mockMvc.perform(patch("/api/members/1/role")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"ROLE_ADMIN\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void update_invalidBody_returnsBadRequest() throws Exception {
        login("1", "ADMIN");

        mockMvc.perform(put("/api/members/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"\",\"phone\":\"\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void update_validBody_returnsWrappedResponse() throws Exception {
        login("1", "ADMIN");
        when(memberService.update(eq("1"), any())).thenReturn(sample());

        mockMvc.perform(put("/api/members/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Alice Updated\",\"phone\":\"1234567890\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").doesNotExist())
                .andExpect(jsonPath("$.statusCode").value(200))
                .andExpect(jsonPath("$.message").value("OK"))
                .andExpect(jsonPath("$.data.id").value("1"))
                .andExpect(jsonPath("$.error").isMap())
                .andExpect(jsonPath("$.error").isEmpty());
    }

    private MemberResponse sample() {
        return new MemberResponse(
                "1", "Alice", "alice@example.com", "1234567890",
                Role.ROLE_MEMBER, MemberStatus.ACTIVE, Instant.parse("2026-01-01T00:00:00Z")
        );
    }
}
