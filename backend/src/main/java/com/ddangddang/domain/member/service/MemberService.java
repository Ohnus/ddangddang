package com.ddangddang.domain.member.service;

import com.ddangddang.domain.member.dto.request.MemberExistsRequestDto;
import com.ddangddang.domain.member.dto.request.MemberSignupRequestDto;
import com.ddangddang.domain.member.dto.response.MemberInfoResponseDto;
import com.ddangddang.domain.member.entity.Member;
import com.ddangddang.domain.member.entity.MemberRoleType;
import com.ddangddang.domain.member.repository.MemberRepository;
import com.ddangddang.global.auth.custom.CustomUserDetails;
import com.ddangddang.global.exception.BusinessException;
import com.ddangddang.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MemberService implements UserDetailsService {

    private final MemberRepository memberRepository;
    private final PasswordEncoder passwordEncoder;

    // 회원가입을 위한 이메일 중복 여부
    public boolean existsByEmail(MemberExistsRequestDto existsRequestDto) {
        String email = existsRequestDto.getEmail();
        if (!StringUtils.hasText(email)) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
        }

        return memberRepository.existsByEmail(email);
    }

    // 회원가입을 위한 닉네임 중복 여부
    public boolean existsByNickname(MemberExistsRequestDto existsRequestDto) {
        String nickname = existsRequestDto.getNickname();
        if (!StringUtils.hasText(nickname)) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
        }

        return memberRepository.existsByNickname(nickname);
    }

    // 회원가입 (구매자/판매자 공개 가입 — 관리자는 공개 가입으로 만들 수 없음)
    @Transactional
    public void signup(MemberSignupRequestDto signupRequestDto) {

        if (memberRepository.existsByEmail(signupRequestDto.getEmail())) {
            throw new BusinessException(ErrorCode.EMAIL_ALREADY_EXISTS);
        }

        if (memberRepository.existsByNickname(signupRequestDto.getNickname())) {
            throw new BusinessException(ErrorCode.NICKNAME_ALREADY_EXISTS);
        }

        MemberRoleType role = signupRequestDto.getRole();
        if (role != MemberRoleType.BUYER && role != MemberRoleType.SELLER) {
            throw new BusinessException(ErrorCode.INVALID_SIGNUP_ROLE);
        }

        Member member = Member.builder()
                .email(signupRequestDto.getEmail())
                .password(passwordEncoder.encode(signupRequestDto.getPassword()))
                .nickname(signupRequestDto.getNickname())
                .role(role)
                .build();

        // 위의 중복 확인과 저장 사이에 같은 이메일·닉네임이 먼저 저장될 수 있다. 최종 판단은 DB의 유니크 제약이 한다.
        try {
            memberRepository.saveAndFlush(member);
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException(ErrorCode.MEMBER_ALREADY_EXISTS);
        }
    }

    // 로그인
    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        Member member = memberRepository.findByEmailAndDeletedAtIsNull(email)
                .orElseThrow(() -> new UsernameNotFoundException("사용자를 찾을 수 없습니다."));

        return new CustomUserDetails(member);
    }

    // 내 정보 조회
    public MemberInfoResponseDto getMyInfo(Long memberId) {
        Member member = memberRepository.findByIdAndDeletedAtIsNull(memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));

        return MemberInfoResponseDto.from(member);
    }
}
