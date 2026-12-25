package com.ddangddang.domain.auction.dto.response;

import com.ddangddang.domain.auction.entity.Auction;
import com.ddangddang.domain.auction.entity.AuctionStatus;
import com.ddangddang.global.image.ImageStorage;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

@Schema(description = "경매 목록의 한 건")
public record AuctionSummaryResponseDto(
        Long id,
        String title,
        @Schema(description = "사진 주소. 사진이 없으면 null", example = "/images/0b0e.jpg")
        String imageUrl,
        long startPrice,
        @Schema(description = "현재가. 입찰이 없으면 null")
        Long currentPrice,
        int bidCount,
        AuctionStatus status,
        LocalDateTime startAt,
        LocalDateTime endAt
) {
    public static AuctionSummaryResponseDto from(Auction auction) {
        return new AuctionSummaryResponseDto(
                auction.getId(),
                auction.getTitle(),
                ImageStorage.toUrl(auction.getImagePath()),
                auction.getStartPrice(),
                auction.getCurrentPrice(),
                auction.getBidCount(),
                auction.getStatus(),
                auction.getStartAt(),
                auction.getEndAt()
        );
    }
}
