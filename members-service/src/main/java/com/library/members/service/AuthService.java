package com.library.members.service;

import com.library.shared.BusinessRuleException;
import com.library.members.dto.LoginRequest;
import com.library.members.dto.MemberResponse;
import com.library.members.dto.RegisterRequest;
import com.library.members.dto.TokenResponse;
import com.library.members.entity.Member;
import com.library.members.entity.MemberStatus;
import com.library.members.entity.Role;
import com.library.members.repository.MemberRepository;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

@Service
public class AuthService {

    private static final long EXPIRES_IN_SECONDS = 3600L;
    private static final String BAD_CREDENTIALS = "Invalid email or password";

    private final MemberRepository memberRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtEncoder jwtEncoder;

    public AuthService(MemberRepository memberRepository, PasswordEncoder passwordEncoder, JwtEncoder jwtEncoder) {
        this.memberRepository = memberRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtEncoder = jwtEncoder;
    }

    /** C1: registration always creates a ROLE_MEMBER with ACTIVE status. Duplicate email -> 409. */
    public MemberResponse register(RegisterRequest request) {
        if (memberRepository.existsByEmail(request.email())) {
            throw new BusinessRuleException("Email already registered: " + request.email());
        }
        Member member = new Member();
        member.setFullName(request.fullName());
        member.setEmail(request.email());
        member.setPasswordHash(passwordEncoder.encode(request.password()));
        member.setPhone(request.phone());
        member.setRole(Role.ROLE_MEMBER);
        member.setStatus(MemberStatus.ACTIVE);
        member.setCreatedAt(Instant.now());
        return MemberResponse.from(memberRepository.save(member));
    }

    /** One identical 401 message for a wrong email, a wrong password, or a suspended member. */
    public TokenResponse login(LoginRequest request) {
        Member member = memberRepository.findByEmail(request.email()).orElse(null);
        if (member == null
                || !passwordEncoder.matches(request.password(), member.getPasswordHash())
                || member.getStatus() != MemberStatus.ACTIVE) {
            throw new BadCredentialsException(BAD_CREDENTIALS);
        }

        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuedAt(now)
                .expiresAt(now.plusSeconds(EXPIRES_IN_SECONDS))
                .subject(member.getId())
                .claim("email", member.getEmail())
                .claim("roles", List.of(member.getRole().name()))
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();

        return new TokenResponse(token, "Bearer", EXPIRES_IN_SECONDS);
    }
}
