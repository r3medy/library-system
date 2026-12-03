package com.library.members.service;

import com.library.shared.PageResponse;
import com.library.shared.BusinessRuleException;
import com.library.shared.NotFoundException;
import com.library.members.dto.MemberResponse;
import com.library.members.dto.UpdateMemberRequest;
import com.library.members.dto.UpdateRoleRequest;
import com.library.members.dto.UpdateStatusRequest;
import com.library.members.entity.Member;
import com.library.members.repository.MemberRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

@Service
public class MemberService {

    private final MemberRepository memberRepository;

    public MemberService(MemberRepository memberRepository) {
        this.memberRepository = memberRepository;
    }

    public PageResponse<MemberResponse> list(int page, int size) {
        Page<Member> result = memberRepository.findAll(PageRequest.of(page, size));
        return new PageResponse<>(
                result.getContent().stream().map(MemberResponse::from).toList(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements()
        );
    }

    public MemberResponse get(String id) {
        return MemberResponse.from(find(id));
    }

    public MemberResponse update(String id, UpdateMemberRequest request) {
        Member member = find(id);
        member.setFullName(request.fullName());
        member.setPhone(request.phone());
        return MemberResponse.from(memberRepository.save(member));
    }

    public MemberResponse changeStatus(String id, UpdateStatusRequest request) {
        Member member = find(id);
        if (member.getStatus() == request.status()) {
            throw new BusinessRuleException("Member already has status " + request.status());
        }
        member.setStatus(request.status());
        return MemberResponse.from(memberRepository.save(member));
    }

    public MemberResponse changeRole(String id, UpdateRoleRequest request) {
        Member member = find(id);
        if (member.getRole() == request.role()) {
            throw new BusinessRuleException("Member already has role " + request.role());
        }
        member.setRole(request.role());
        return MemberResponse.from(memberRepository.save(member));
    }

    private Member find(String id) {
        return memberRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Member not found: " + id));
    }
}
