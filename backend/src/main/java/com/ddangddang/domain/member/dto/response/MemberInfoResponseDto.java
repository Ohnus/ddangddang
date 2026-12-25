package com.ddangddang.domain.member.dto.response;

import com.ddangddang.domain.member.entity.Member;
import com.ddangddang.domain.member.entity.MemberRoleType;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

@Schema(description = "내 정보 조회 응답")
public record MemberInfoResponseDto(

        @Schema(description = "회원 ID", example = "1")
        Long id,

        @Schema(description = "이메일", example = "user@example.com")
        String email,

        @Schema(description = "닉네임", example = "땅땅이")
        String nickname,

        @Schema(description = "회원 유형 (BUYER: 구매자, SELLER: 판매자, ADMIN: 관리자)", example = "BUYER")
        MemberRoleType role,

        @Schema(description = "가입일시")
        LocalDateTime createdAt
) {
    public static MemberInfoResponseDto from(Member member) {
        return new MemberInfoResponseDto(
                member.getId(),
                member.getEmail(),
                member.getNickname(),
                member.getRole(),
                member.getCreatedAt()
        );
    }
}
