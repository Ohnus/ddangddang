package com.ddangddang.domain.bid.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

// 상한은 입력 실수를 막고, 다음 최소 입찰가(현재가 + 최소 입찰 단위)를 계산할 때 long 범위를 넘지 않게 한다.
public record BidCreateRequestDto(

        @Schema(description = "입찰가 (원)", example = "12000")
        @NotNull(message = "입찰가를 입력하세요.")
        @Positive(message = "입찰가는 1원 이상이어야 합니다.")
        @Max(value = 1_000_000_000_000L, message = "입찰가는 1조 원을 초과할 수 없습니다.")
        Long price
) {
}
