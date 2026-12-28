package com.ddangddang.global.exception;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.List;

@Getter
public class ErrorResponse {

    private final int status;

    // ErrorCode 이름. 화면과 부하 테스트가 사유를 구분할 때 메시지 대신 쓴다.
    private final String code;
    private final String message;
    private final List<FieldError> errors;

    // 예외에 따라 추가로 알려주는 값(예: 입찰 거절 시 현재가). 없으면 응답에서 뺀다.
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private final Object detail;

    private ErrorResponse(ErrorCode errorCode, List<FieldError> errors, Object detail) {
        this.status = errorCode.getStatus().value();
        this.code = errorCode.name();
        this.message = errorCode.getMessage();
        this.errors = errors;
        this.detail = detail;
    }

    public static ErrorResponse of(ErrorCode errorCode) {
        return new ErrorResponse(errorCode, List.of(), null);
    }

    public static ErrorResponse of(ErrorCode errorCode, List<FieldError> errors) {
        return new ErrorResponse(errorCode, errors, null);
    }

    public static ErrorResponse of(BusinessException e) {
        return new ErrorResponse(e.getErrorcode(), List.of(), e.getDetail());
    }

    // 어느 필드가 잘못됐는지 알림
    /* 예시) username = "", password = "12"
    *   @NotBlank(message="아이디를 입력하세요.")
    *   private String username;
    *   @Size(min=8, message="비밀번호는 8자 이상입니다.")
    *   private String password;
    *   {
            "status":400,
            "message":"잘못된 입력 값입니다.",
            "errors":[
                {
                    "field":"username",
                    "rejectedValue":"",
                    "reason":"아이디를 입력하세요."
                },
                {
                    "field":"password",
                    "rejectedValue":"12",
                    "reason":"비밀번호는 8자 이상입니다."
                }
            ]
        }
    * */
    @Getter
    @AllArgsConstructor
    public static class FieldError {

        private String field;
        private Object rejectedValue;
        private String reason;

        public static FieldError of(String field, Object rejectedValue, String reason) {
            return new FieldError(field, rejectedValue, reason);
        }
    }
}
