package com.ddangddang.domain.auction.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

public record AuctionCreateResponseDto(
        @Schema(description = "등록된 경매 ID", example = "1")
        Long id
) {
}
