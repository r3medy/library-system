package com.library.members;

import com.library.shared.BusinessRuleException;
import com.library.members.dto.LoginRequest;
import com.library.members.dto.RegisterRequest;
import com.library.members.dto.TokenResponse;
import com.library.members.entity.Member;
import com.library.members.entity.MemberStatus;
import com.library.members.entity.Role;
import com.library.members.repository.MemberRepository;
import com.library.members.service.AuthService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private MemberRepository memberRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtEncoder jwtEncoder;

    @InjectMocks
    private AuthService authService;

    @Test
    void register_duplicateEmail_throwsBusinessRuleException() {
        RegisterRequest request = new RegisterRequest("Alice", "alice@example.com", "password123", "1234567890");
        when(memberRepository.existsByEmail("alice@example.com")).thenReturn(true);

        BusinessRuleException ex = assertThrows(BusinessRuleException.class, () -> authService.register(request));

        assertEquals("Email already registered: alice@example.com", ex.getMessage());
    }

    @Test
    void login_wrongPassword_throws401() {
        Member member = activeMember();
        when(memberRepository.findByEmail("alice@example.com")).thenReturn(Optional.of(member));
        when(passwordEncoder.matches("wrong-password", member.getPasswordHash())).thenReturn(false);

        BadCredentialsException ex = assertThrows(BadCredentialsException.class,
                () -> authService.login(new LoginRequest("alice@example.com", "wrong-password")));

        assertEquals("Invalid email or password", ex.getMessage());
    }

    @Test
    void login_wrongEmail_throwsSame401Message() {
        when(memberRepository.findByEmail("nobody@example.com")).thenReturn(Optional.empty());

        BadCredentialsException ex = assertThrows(BadCredentialsException.class,
                () -> authService.login(new LoginRequest("nobody@example.com", "password123")));

        assertEquals("Invalid email or password", ex.getMessage());
    }

    @Test
    void login_suspendedMember_throws401() {
        Member member = activeMember();
        member.setStatus(MemberStatus.SUSPENDED);
        when(memberRepository.findByEmail("alice@example.com")).thenReturn(Optional.of(member));
        when(passwordEncoder.matches("password123", member.getPasswordHash())).thenReturn(true);

        BadCredentialsException ex = assertThrows(BadCredentialsException.class,
                () -> authService.login(new LoginRequest("alice@example.com", "password123")));

        assertEquals("Invalid email or password", ex.getMessage());
    }

    @Test
    void login_success_signsJwtWithRequiredClaims() {
        Member member = activeMember();
        when(memberRepository.findByEmail("alice@example.com")).thenReturn(Optional.of(member));
        when(passwordEncoder.matches("password123", member.getPasswordHash())).thenReturn(true);
        when(jwtEncoder.encode(any(JwtEncoderParameters.class))).thenReturn(
                Jwt.withTokenValue("signed.jwt.value")
                        .header("alg", "HS256")
                        .claim("sub", "7")
                        .build());

        TokenResponse response = authService.login(new LoginRequest("alice@example.com", "password123"));

        assertEquals("signed.jwt.value", response.accessToken());
        assertEquals("Bearer", response.tokenType());
        assertEquals(3600L, response.expiresIn());

        ArgumentCaptor<JwtEncoderParameters> captor = ArgumentCaptor.forClass(JwtEncoderParameters.class);
        verify(jwtEncoder).encode(captor.capture());
        JwtEncoderParameters params = captor.getValue();

        // ponytail: Spring Security 7's JwtEncoderParameters does not expose headers;
        // AuthService builds the header with JwsHeader.with(MacAlgorithm.HS256).
        JwtClaimsSet claims = params.getClaims();
        assertEquals("7", claims.getSubject());
        assertEquals("alice@example.com", claims.getClaim("email"));
        assertEquals(List.of("ROLE_MEMBER"), claims.getClaim("roles"));
        assertNotNull(claims.getIssuedAt());
        assertNotNull(claims.getExpiresAt());
        assertEquals(3600L, Duration.between(claims.getIssuedAt(), claims.getExpiresAt()).getSeconds());
    }

    private Member activeMember() {
        Member member = new Member();
        member.setId("7");
        member.setFullName("Alice");
        member.setEmail("alice@example.com");
        member.setPasswordHash("$2a$10$hashed");
        member.setRole(Role.ROLE_MEMBER);
        member.setStatus(MemberStatus.ACTIVE);
        return member;
    }
}
