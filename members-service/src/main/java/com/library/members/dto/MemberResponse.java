package com.library.members.dto;

import com.library.members.entity.Member;
import com.library.members.entity.MemberStatus;
import com.library.members.entity.Role;
import java.time.Instant;

/** Never contains the password hash. This is the only mapping code for Member -> DTO. */
public record MemberResponse(
        String id,
        String fullName,
        String email,
        String phone,
        Role role,
        MemberStatus status,
        Instant createdAt
) {
    public static MemberResponse from(Member m) {
        return new MemberResponse(
                m.getId(),
                m.getFullName(),
                m.getEmail(),
                m.getPhone(),
                m.getRole(),
                m.getStatus(),
                m.getCreatedAt()
        );
    }
}
