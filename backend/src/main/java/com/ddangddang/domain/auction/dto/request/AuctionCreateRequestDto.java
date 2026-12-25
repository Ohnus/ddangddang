package com.ddangddang.domain.auction.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

@Schema(description = "경매 등록 요청 (multipart/form-data)")
public record AuctionCreateRequestDto(

        @Schema(description = "물건 이름", example = "빈티지 카메라")
        @NotBlank(message = "물건 이름을 입력하세요.")
        @Size(max = 100, message = "물건 이름은 100자를 초과할 수 없습니다.")
        String title,

        @Schema(description = "물건 설명", example = "정상 작동합니다.")
        @NotBlank(message = "물건 설명을 입력하세요.")
        @Size(max = 2000, message = "물건 설명은 2000자를 초과할 수 없습니다.")
        String description,

        @Schema(description = "시작가 (원)", example = "10000")
        @NotNull(message = "시작가를 입력하세요.")
        @Positive(message = "시작가는 1원 이상이어야 합니다.")
        @Max(value = MAX_PRICE, message = "시작가는 10억 원을 초과할 수 없습니다.")
        Long startPrice,

        @Schema(description = "최소 입찰 단위 (원)", example = "1000")
        @NotNull(message = "최소 입찰 단위를 입력하세요.")
        @Positive(message = "최소 입찰 단위는 1원 이상이어야 합니다.")
        @Max(value = MAX_PRICE, message = "최소 입찰 단위는 10억 원을 초과할 수 없습니다.")
        Long minBidUnit,

        @Schema(description = "시작 시각 (한국 시간). 비우면 바로 시작", example = "2027-01-01T12:00")
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
        LocalDateTime startAt,

        @Schema(description = "마감 시각 (한국 시간)", example = "2027-01-02T12:00")
        @NotNull(message = "마감 시각을 입력하세요.")
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
        LocalDateTime endAt
) {
    private static final long MAX_PRICE = 1_000_000_000L;
}
