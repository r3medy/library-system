package com.library.members;

import com.library.members.entity.Member;
import com.library.members.entity.MemberStatus;
import com.library.members.entity.Role;
import com.library.members.repository.MemberRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.time.Instant;

/** Creates one admin account at startup when no account with the admin email exists. */
@Component
public class AdminSeeder implements ApplicationRunner {

    private final MemberRepository memberRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${ADMIN_EMAIL:admin@library.local}")
    private String adminEmail;

    @Value("${ADMIN_PASSWORD:admin12345}")
    private String adminPassword;

    @Value("${ADMIN_FULL_NAME:Library Admin}")
    private String adminFullName;

    public AdminSeeder(MemberRepository memberRepository, PasswordEncoder passwordEncoder) {
        this.memberRepository = memberRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (memberRepository.existsByEmail(adminEmail)) {
            return;
        }
        Member admin = new Member();
        admin.setFullName(adminFullName);
        admin.setEmail(adminEmail);
        admin.setPasswordHash(passwordEncoder.encode(adminPassword));

        admin.setRole(Role.ROLE_ADMIN);
        admin.setStatus(MemberStatus.ACTIVE);
        admin.setCreatedAt(Instant.now());
        memberRepository.save(admin);
    }
}
