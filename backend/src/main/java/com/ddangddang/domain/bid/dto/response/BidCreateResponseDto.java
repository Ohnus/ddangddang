package com.ddangddang.domain.bid.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "성공한 입찰")
public record BidCreateResponseDto(
        @Schema(description = "이 경매에서 몇 번째로 성공한 입찰인지", example = "3")
        int bidSeq,
        @Schema(description = "입찰가 (원). 이 입찰이 처리된 순간의 현재가", example = "12000")
        long price
) {
}
