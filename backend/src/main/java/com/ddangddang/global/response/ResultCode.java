package com.ddangddang.global.response;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ResultCode {

    /* ==================
    *  AUTH
    *  ================== */
    TOKEN_REISSUE_SUCCESS(HttpStatus.OK, "토큰 재발급이 완료되었습니다."),

    /* ==================
    *  MEMBER(회원)
    *  ================== */
    MEMBER_EMAIL_CHECK_SUCCESS(HttpStatus.OK, "이메일 중복 확인이 완료되었습니다."),
    MEMBER_NICKNAME_CHECK_SUCCESS(HttpStatus.OK, "닉네임 중복 확인이 완료되었습니다."),
    MEMBER_CREATE_SUCCESS(HttpStatus.CREATED, "회원가입이 완료되었습니다."),
    MEMBER_LOGIN_SUCCESS(HttpStatus.OK, "로그인 되었습니다."),
    MEMBER_LOGOUT_SUCCESS(HttpStatus.OK, "로그아웃 되었습니다."),
    MEMBER_INFO_SUCCESS(HttpStatus.OK, "유저 정보 조회 성공"),

    /* ==================
    *  AUCTION(경매)
    *  ================== */
    AUCTION_CREATE_SUCCESS(HttpStatus.CREATED, "경매가 등록되었습니다."),
    AUCTION_CANCEL_SUCCESS(HttpStatus.OK, "경매를 중단했습니다."),
    AUCTION_LIST_SUCCESS(HttpStatus.OK, "경매 목록 조회 성공"),
    AUCTION_DETAIL_SUCCESS(HttpStatus.OK, "경매 상세 조회 성공"),

    /* ==================
    *  BID(입찰)
    *  ================== */
    BID_CREATE_SUCCESS(HttpStatus.CREATED, "입찰했습니다.");

    private final HttpStatus status;
    private final String message;
}
