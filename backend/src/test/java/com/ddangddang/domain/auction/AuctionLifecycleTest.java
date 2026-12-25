package com.ddangddang.domain.auction;

import com.ddangddang.domain.auction.entity.Auction;
import com.ddangddang.domain.auction.entity.AuctionStatus;
import com.ddangddang.domain.member.entity.Member;
import com.ddangddang.domain.member.entity.MemberRoleType;
import com.ddangddang.global.exception.BusinessException;
import com.ddangddang.global.exception.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

@DisplayName("경매 상태는")
class AuctionLifecycleTest {

    private static final LocalDateTime START_AT = LocalDateTime.of(2030, 1, 1, 12, 0);
    private static final LocalDateTime END_AT = START_AT.plusHours(1);

    private final Member bidder = Member.builder().nickname("구매자").role(MemberRoleType.BUYER).build();

    @Test
    @DisplayName("시작 시각이 되는 순간 진행 중으로 한 번만 바뀐다.")
    void opensAtStartAt() {
        Auction auction = scheduled();

        assertThat(auction.open(START_AT.minusNanos(1_000))).isFalse();
        assertThat(auction.open(START_AT)).isTrue();
        assertThat(auction.getStatus()).isEqualTo(AuctionStatus.ONGOING);
        assertThat(auction.open(START_AT)).isFalse();
    }

    @Test
    @DisplayName("마감 시각이 되는 순간 입찰이 있으면 낙찰로 한 번만 확정된다.")
    void closesAsSold() {
        Auction auction = ongoing();
        auction.placeBid(bidder, 10_000, START_AT);

        assertThat(auction.close(END_AT.minusNanos(1_000))).isFalse();
        assertThat(auction.close(END_AT)).isTrue();
        assertThat(auction.getStatus()).isEqualTo(AuctionStatus.SOLD);
        assertThat(auction.getHighestBidder()).isSameAs(bidder);
        assertThat(auction.close(END_AT)).isFalse();
    }

    @Test
    @DisplayName("입찰 없이 마감되면 유찰된다.")
    void closesAsUnsold() {
        Auction auction = ongoing();

        assertThat(auction.close(END_AT)).isTrue();
        assertThat(auction.getStatus()).isEqualTo(AuctionStatus.UNSOLD);
    }

    @Test
    @DisplayName("시작 전과 진행 중에는 중단할 수 있고, 중단하면 다시 열리거나 닫히지 않는다.")
    void cancels() {
        Auction scheduled = scheduled();
        Auction ongoing = ongoing();
        scheduled.cancel(START_AT.minusDays(1));
        ongoing.cancel(START_AT);

        assertThat(scheduled.getStatus()).isEqualTo(AuctionStatus.CANCELED);
        assertThat(ongoing.getStatus()).isEqualTo(AuctionStatus.CANCELED);
        assertThat(scheduled.open(START_AT)).isFalse();
        assertThat(ongoing.close(END_AT)).isFalse();
    }

    @Test
    @DisplayName("이미 끝났거나 마감 시각이 지난 경매는 중단할 수 없다.")
    void rejectsCancelAfterFinish() {
        Auction notClosedYet = ongoing();
        Auction canceled = ongoing();
        canceled.cancel(START_AT);

        assertCancelRejected(notClosedYet, END_AT);
        assertCancelRejected(canceled, START_AT);
        assertThat(notClosedYet.getStatus()).isEqualTo(AuctionStatus.ONGOING);
    }

    private void assertCancelRejected(Auction auction, LocalDateTime now) {
        assertThat(catchThrowableOfType(BusinessException.class, () -> auction.cancel(now)).getErrorcode())
                .isEqualTo(ErrorCode.AUCTION_ALREADY_FINISHED);
    }

    private Auction scheduled() {
        return auction(START_AT.minusDays(1));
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
