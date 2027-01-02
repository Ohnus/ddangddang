package com.ddangddang.global.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

/* ==================
*  스프링 예외, 커스텀 예외 공통 코드
*  ================== */
@Getter
@RequiredArgsConstructor
public enum ErrorCode {

    /* ==================
    *  Common(공통)
    *  ================== */
    INTERNAL_SERVER_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "서버 내부 오류가 발생했습니다."),
    SERVER_BUSY(HttpStatus.SERVICE_UNAVAILABLE, "요청이 몰려 처리하지 못했습니다. 잠시 후 다시 시도해 주세요."),
    INVALID_INPUT_VALUE(HttpStatus.BAD_REQUEST, "잘못된 입력 값입니다."),
    INVALID_TYPE_VALUE(HttpStatus.BAD_REQUEST, "잘못된 타입 값입니다."),
    RESOURCE_NOT_FOUND(HttpStatus.NOT_FOUND, "요청한 주소를 찾을 수 없습니다."),
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "허용되지 않은 메서드입니다."),
    UNSUPPORTED_MEDIA_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "지원하지 않는 요청 형식입니다."),

    /* ==================
    *  Authentication(인증)
    *  ================== */
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "인증이 필요합니다."),
    LOGIN_FAILED(HttpStatus.UNAUTHORIZED, "아이디 또는 비밀번호가 올바르지 않습니다."),
    INVALID_LOGIN_REQUEST(HttpStatus.BAD_REQUEST, "올바르지 않은 로그인 요청입니다."),
    INVALID_TOKEN(HttpStatus.UNAUTHORIZED, "유효하지 않은 토큰입니다."),
    REFRESH_TOKEN_NOT_FOUND(HttpStatus.UNAUTHORIZED, "리프레시 토큰이 존재하지 않습니다."),
    EXPIRED_ACCESS_TOKEN(HttpStatus.UNAUTHORIZED, "Access Token이 만료되었습니다."),
    EXPIRED_REFRESH_TOKEN(HttpStatus.UNAUTHORIZED, "Refresh Token이 만료되었습니다."),

    /* ==================
    *  Authorization(인가)
    *  ================== */
    FORBIDDEN(HttpStatus.FORBIDDEN, "권한이 부족합니다."),
    ACCESS_DENIED(HttpStatus.FORBIDDEN, "접근 권한이 없습니다."),

    /* ==================
    *  User(회원)
    *  ================== */
    MEMBER_NOT_FOUND(HttpStatus.NOT_FOUND, "사용자를 찾을 수 없습니다."),
    MEMBER_ALREADY_EXISTS(HttpStatus.CONFLICT, "이미 사용 중인 이메일 또는 닉네임입니다."),
    EMAIL_ALREADY_EXISTS(HttpStatus.CONFLICT, "이미 사용 중인 이메일입니다."),
    NICKNAME_ALREADY_EXISTS(HttpStatus.CONFLICT, "이미 사용 중인 닉네임입니다."),
    INVALID_SIGNUP_ROLE(HttpStatus.BAD_REQUEST, "허용되지 않은 회원 유형입니다."),

    /* ==================
    *  Image(사진)
    *  ================== */
    UNSUPPORTED_IMAGE_TYPE(HttpStatus.BAD_REQUEST, "JPG, PNG, WebP 사진만 올릴 수 있습니다."),
    IMAGE_TOO_LARGE(HttpStatus.PAYLOAD_TOO_LARGE, "사진은 5MB 이하만 올릴 수 있습니다."),

    /* ==================
    *  Auction(경매)
    *  ================== */
    AUCTION_NOT_FOUND(HttpStatus.NOT_FOUND, "경매를 찾을 수 없습니다."),
    INVALID_AUCTION_PERIOD(HttpStatus.BAD_REQUEST, "시작 시각은 현재 이후, 마감 시각은 시작 시각 이후여야 합니다."),
    AUCTION_ALREADY_FINISHED(HttpStatus.CONFLICT, "이미 끝난 경매입니다."),

    /* ==================
    *  Bid(입찰 거절)
    *  부하 테스트에서 사유별로 집계하므로 하나로 합치지 않는다.
    *  ================== */
    BID_PRICE_TOO_LOW(HttpStatus.CONFLICT, "입찰할 수 있는 최소 금액보다 낮습니다."),
    AUCTION_ENDED(HttpStatus.CONFLICT, "마감된 경매입니다."),
    AUCTION_NOT_ONGOING(HttpStatus.CONFLICT, "진행 중인 경매가 아닙니다.");

    private final HttpStatus status;
    private final String message;
}
