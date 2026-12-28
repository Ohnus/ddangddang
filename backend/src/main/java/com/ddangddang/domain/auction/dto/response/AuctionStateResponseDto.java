package com.ddangddang.domain.auction.dto.response;

import com.ddangddang.domain.auction.entity.Auction;
import com.ddangddang.domain.auction.entity.AuctionStatus;
import com.ddangddang.domain.member.entity.Member;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

@Schema(description = "실시간으로 바뀌는 경매 상태 (SSE auction 이벤트)")
public record AuctionStateResponseDto(
        AuctionStatus status,
        @Schema(description = "현재가. 입찰이 없으면 null")
        Long currentPrice,
        @Schema(description = "지금 입찰할 수 있는 최소 금액")
        long minBidPrice,
        @Schema(description = "마지막으로 성공한 입찰의 순번. 화면은 이 값이 더 클 때만 가격을 바꾼다")
        int bidSeq,
        @Schema(description = "최고 입찰자. 낙찰이면 낙찰자. 입찰이 없으면 null")
        String highestBidderNickname,
        @Schema(description = "서버의 현재 시각. 화면이 남은 시간을 서버 기준으로 계산할 때 쓴다")
        LocalDateTime serverTime
) {
    public static AuctionStateResponseDto of(Auction auction, LocalDateTime serverTime) {
        Member highestBidder = auction.getHighestBidder();
        return new AuctionStateResponseDto(
                auction.getStatus(),
                auction.getCurrentPrice(),
                auction.getMinBidPrice(),
                auction.getBidCount(),
                highestBidder == null ? null : highestBidder.getNickname(),
                serverTime
        );
    }
}
