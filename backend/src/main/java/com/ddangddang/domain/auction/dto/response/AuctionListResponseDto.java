package com.ddangddang.domain.auction.dto.response;

import com.ddangddang.domain.auction.entity.Auction;
import io.swagger.v3.oas.annotations.media.Schema;
import org.springframework.data.domain.Slice;

import java.util.List;

public record AuctionListResponseDto(
        List<AuctionSummaryResponseDto> auctions,
        @Schema(description = "다음 페이지가 있는지")
        boolean hasNext
) {
    public static AuctionListResponseDto from(Slice<Auction> slice) {
        return new AuctionListResponseDto(
                slice.map(AuctionSummaryResponseDto::from).getContent(),
                slice.hasNext()
        );
    }
}
