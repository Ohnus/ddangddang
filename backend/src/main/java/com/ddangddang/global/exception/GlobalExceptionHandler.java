package com.ddangddang.global.exception;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.List;

/* ==================
 *  DispatcherServlet 통과 이후 발생하는 예외 처리
 *  비즈니스 로직에 사용되는 커스텀 예외 + 스프링 자체 예외
 *  ================== */
@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    // 커스텀 예외(보통 필드가 아닌 비즈니스 규칙 위반)
    @ExceptionHandler(BusinessException.class)
    protected ResponseEntity<ErrorResponse> handleBusinessException(BusinessException e) {

        // 입찰 거절처럼 정상적으로 자주 발생하는 응답이라 스택트레이스는 남기지 않는다.
        log.warn("Business Exception: {}", e.getErrorcode());

        ErrorCode errorCode = e.getErrorcode();
        ErrorResponse response = ErrorResponse.of(errorCode);

        return ResponseEntity
                .status(errorCode.getStatus())
                .body(response);
    }

    // 검증 예외(@RequestBody + @Valid + @NotBlank)
    @ExceptionHandler(MethodArgumentNotValidException.class)
    protected ResponseEntity<ErrorResponse> handleValidationException(MethodArgumentNotValidException e) {

        log.warn("Validation Exception: {}", e.getMessage());

        List<ErrorResponse.FieldError> errors = e.getBindingResult().getFieldErrors().stream().map(
                error -> ErrorResponse.FieldError.of(
                        error.getField(), error.getRejectedValue(), error.getDefaultMessage()
                )
        ).toList();

        ErrorResponse response = ErrorResponse.of(ErrorCode.INVALID_INPUT_VALUE, errors);

        return ResponseEntity
                .status(ErrorCode.INVALID_INPUT_VALUE.getStatus())
                .body(response);
    }

    // 검증 예외(타입)
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    protected ResponseEntity<ErrorResponse> handleTypeMismatchException(MethodArgumentTypeMismatchException e) {

        log.warn("Type Mismatch Exception: {}", e.getMessage());

        List<ErrorResponse.FieldError> errors = List.of(
                ErrorResponse.FieldError.of(
                        e.getName(), e.getValue(), ErrorCode.INVALID_TYPE_VALUE.getMessage()
                )
        );

        ErrorResponse response = ErrorResponse.of(ErrorCode.INVALID_TYPE_VALUE, errors);

        return ResponseEntity
                .status(ErrorCode.INVALID_TYPE_VALUE.getStatus())
                .body(response);
    }

    // JSON 형식 오류, enum에 없는 값 등 본문을 읽지 못한 경우
    @ExceptionHandler(HttpMessageNotReadableException.class)
    protected ResponseEntity<ErrorResponse> handleNotReadableException(HttpMessageNotReadableException e) {

        log.warn("Not Readable Exception: {}", e.getMessage());

        return toResponse(ErrorCode.INVALID_INPUT_VALUE);
    }

    // 없는 주소
    @ExceptionHandler(NoResourceFoundException.class)
    protected ResponseEntity<ErrorResponse> handleNoResourceFoundException(NoResourceFoundException e) {
        return toResponse(ErrorCode.RESOURCE_NOT_FOUND);
    }

    // 지원하지 않는 HTTP 메서드
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    protected ResponseEntity<ErrorResponse> handleMethodNotSupportedException(HttpRequestMethodNotSupportedException e) {
        return toResponse(ErrorCode.METHOD_NOT_ALLOWED);
    }

    // 그 외
    @ExceptionHandler(Exception.class)
    protected ResponseEntity<ErrorResponse> handleException(Exception e) {

        log.error("Exception : ", e);

        ErrorResponse response = ErrorResponse.of(ErrorCode.INTERNAL_SERVER_ERROR);

        return ResponseEntity
                .status(ErrorCode.INTERNAL_SERVER_ERROR.getStatus())
                .body(response);
    }

    private ResponseEntity<ErrorResponse> toResponse(ErrorCode errorCode) {
        return ResponseEntity
                .status(errorCode.getStatus())
                .body(ErrorResponse.of(errorCode));
    }
}
