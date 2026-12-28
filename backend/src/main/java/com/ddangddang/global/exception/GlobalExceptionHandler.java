package com.ddangddang.global.exception;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.web.util.DisconnectedClientHelper;

import java.io.IOException;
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

        return ResponseEntity
                .status(e.getErrorcode().getStatus())
                .contentType(MediaType.APPLICATION_JSON)
                .body(ErrorResponse.of(e));
    }

    // 검증 예외(@RequestBody, @ModelAttribute + @Valid)
    @ExceptionHandler(MethodArgumentNotValidException.class)
    protected ResponseEntity<ErrorResponse> handleValidationException(MethodArgumentNotValidException e) {

        // 숫자 자리에 글자가 온 경우처럼 변환에 실패하면 기본 메시지가 내부 정보를 담고 있어 바꿔서 응답한다.
        List<ErrorResponse.FieldError> errors = e.getBindingResult().getFieldErrors().stream().map(
                error -> ErrorResponse.FieldError.of(
                        error.getField(), error.getRejectedValue(),
                        error.isBindingFailure() ? ErrorCode.INVALID_TYPE_VALUE.getMessage() : error.getDefaultMessage()
                )
        ).toList();

        // 입력값에 비밀번호가 있을 수 있으므로 값은 남기지 않고 필드 이름만 남긴다.
        log.warn("Validation Exception: {}", errors.stream().map(ErrorResponse.FieldError::getField).toList());

        ErrorResponse response = ErrorResponse.of(ErrorCode.INVALID_INPUT_VALUE, errors);

        return ResponseEntity
                .status(ErrorCode.INVALID_INPUT_VALUE.getStatus())
                .contentType(MediaType.APPLICATION_JSON)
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
                .contentType(MediaType.APPLICATION_JSON)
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

    // 지원하지 않는 Content-Type
    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    protected ResponseEntity<ErrorResponse> handleMediaTypeNotSupportedException(HttpMediaTypeNotSupportedException e) {
        return toResponse(ErrorCode.UNSUPPORTED_MEDIA_TYPE);
    }

    // 업로드 크기 초과
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    protected ResponseEntity<ErrorResponse> handleMaxUploadSizeExceededException(MaxUploadSizeExceededException e) {
        return toResponse(ErrorCode.IMAGE_TOO_LARGE);
    }

    // 업로드 형식이 깨진 경우
    @ExceptionHandler(MultipartException.class)
    protected ResponseEntity<ErrorResponse> handleMultipartException(MultipartException e) {

        log.warn("Multipart Exception: {}", e.getMessage());

        return toResponse(ErrorCode.INVALID_INPUT_VALUE);
    }

    // 그 외
    @ExceptionHandler(Exception.class)
    protected ResponseEntity<ErrorResponse> handleException(Exception e, HttpServletRequest request) {

        // SSE를 보던 브라우저를 닫은 경우처럼 상대가 먼저 끊은 것은 서버 오류가 아니고, 응답을 받을 곳도 없다.
        // 한글 Windows에서는 메시지가 한글이라 스프링이 알아보지 못하므로, 비동기 응답(SSE) 중의 IOException도 같게 본다.
        boolean brokenStream = e instanceof IOException && request.getDispatcherType() == DispatcherType.ASYNC;
        if (brokenStream || DisconnectedClientHelper.isClientDisconnectedException(e)) {
            return null;
        }

        log.error("Exception : ", e);

        ErrorResponse response = ErrorResponse.of(ErrorCode.INTERNAL_SERVER_ERROR);

        return ResponseEntity
                .status(ErrorCode.INTERNAL_SERVER_ERROR.getStatus())
                .contentType(MediaType.APPLICATION_JSON)
                .body(response);
    }

    private ResponseEntity<ErrorResponse> toResponse(ErrorCode errorCode) {
        return ResponseEntity
                .status(errorCode.getStatus())
                .contentType(MediaType.APPLICATION_JSON)
                .body(ErrorResponse.of(errorCode));
    }
}
