package com.ddangddang.domain.auction.dto.response;

import com.ddangddang.domain.auction.entity.Auction;
import com.ddangddang.domain.auction.entity.AuctionStatus;
import com.ddangddang.global.image.ImageStorage;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

@Schema(description = "경매 상세")
public record AuctionDetailResponseDto(
        Long id,
        String sellerNickname,
        String title,
        String description,
        @Schema(description = "사진 주소. 사진이 없으면 null", example = "/images/0b0e.jpg")
        String imageUrl,
        long startPrice,
        long minBidUnit,
        @Schema(description = "현재가. 입찰이 없으면 null")
        Long currentPrice,
        int bidCount,
        AuctionStatus status,
        LocalDateTime startAt,
        LocalDateTime endAt
) {
    public static AuctionDetailResponseDto from(Auction auction) {
        return new AuctionDetailResponseDto(
                auction.getId(),
                auction.getSeller().getNickname(),
                auction.getTitle(),
                auction.getDescription(),
                ImageStorage.toUrl(auction.getImagePath()),
                auction.getStartPrice(),
                auction.getMinBidUnit(),
                auction.getCurrentPrice(),
                auction.getBidCount(),
                auction.getStatus(),
                auction.getStartAt(),
                auction.getEndAt()
        );
    }
}
