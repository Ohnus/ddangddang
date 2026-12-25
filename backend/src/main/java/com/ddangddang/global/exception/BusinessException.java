package com.ddangddang.global.exception;

import lombok.Getter;

@Getter
public class BusinessException extends RuntimeException {

    private final ErrorCode errorcode;

    public BusinessException(ErrorCode errorcode) {
        super(errorcode.getMessage());
        this.errorcode = errorcode;
    }

    // 메시지 말고도 화면에 알려줄 값이 있을 때 재정의한다. 응답의 detail에 담긴다.
    public Object getDetail() {
        return null;
    }

}
