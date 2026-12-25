package com.ddangddang.domain.auction;

import com.ddangddang.domain.auction.entity.Auction;
import com.ddangddang.domain.bid.exception.BidRejectedException;
import com.ddangddang.domain.member.entity.Member;
import com.ddangddang.domain.member.entity.MemberRoleType;
import com.ddangddang.global.exception.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

@DisplayName("입찰 규칙은")
class AuctionBidRuleTest {

    private static final LocalDateTime START_AT = LocalDateTime.of(2030, 1, 1, 12, 0);
    private static final LocalDateTime END_AT = START_AT.plusHours(1);

    private final Member bidder = Member.builder().nickname("구매자").role(MemberRoleType.BUYER).build();

    @Test
    @DisplayName("첫 입찰을 시작가부터 받는다.")
    void firstBidStartsAtStartPrice() {
        Auction auction = ongoing();

        assertRejected(auction, 9_999, START_AT, ErrorCode.BID_PRICE_TOO_LOW, null, 10_000);
        assertThat(auction.placeBid(bidder, 10_000, START_AT)).isEqualTo(1);
        assertThat(auction.getCurrentPrice()).isEqualTo(10_000);
        assertThat(auction.getHighestBidder()).isSameAs(bidder);
    }

    @Test
    @DisplayName("다음 입찰을 현재가 + 최소 입찰 단위부터 받고, 최고 입찰자도 다시 입찰할 수 있다.")
    void nextBidRequiresMinUnit() {
        Auction auction = ongoing();
        auction.placeBid(bidder, 10_000, START_AT);

        assertRejected(auction, 10_999, START_AT, ErrorCode.BID_PRICE_TOO_LOW, 10_000L, 11_000);
        assertThat(auction.placeBid(bidder, 11_000, START_AT)).isEqualTo(2);
    }

    @Test
    @DisplayName("마감 시각이 되는 순간부터 거절한다.")
    void rejectsFromEndAt() {
        Auction auction = ongoing();

        assertRejected(auction, 10_000, END_AT, ErrorCode.AUCTION_ENDED, null, 10_000);
        assertThat(auction.placeBid(bidder, 10_000, END_AT.minusNanos(1_000))).isEqualTo(1);
    }

    @Test
    @DisplayName("시작 전인 경매는 거절한다.")
    void rejectsScheduled() {
        Auction auction = auction(START_AT.minusDays(1));

        assertRejected(auction, 10_000, START_AT.minusDays(1), ErrorCode.AUCTION_NOT_ONGOING, null, 10_000);
    }

    private void assertRejected(Auction auction, long price, LocalDateTime now,
                                ErrorCode expected, Long currentPrice, long minBidPrice) {
        int before = auction.getBidCount();

        BidRejectedException e = catchThrowableOfType(BidRejectedException.class,
                () -> auction.placeBid(bidder, price, now));

        assertThat(e.getErrorcode()).isEqualTo(expected);
        assertThat(e.getDetail()).isEqualTo(new BidRejectedException.Detail(currentPrice, minBidPrice));
        assertThat(auction.getBidCount()).isEqualTo(before);
    }

    private Auction ongoing() {
        return auction(START_AT);
    }

    private Auction auction(LocalDateTime now) {
        return Auction.builder()
                .title("물건").description("설명").startPrice(10_000).minBidUnit(1_000)
                .startAt(START_AT).endAt(END_AT).now(now)
                .build();
    }
}
