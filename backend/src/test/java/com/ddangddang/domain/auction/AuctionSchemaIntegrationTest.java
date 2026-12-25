package com.ddangddang.domain.auction;

import com.ddangddang.domain.auction.entity.Auction;
import com.ddangddang.domain.auction.entity.AuctionStatus;
import com.ddangddang.domain.auction.repository.AuctionRepository;
import com.ddangddang.domain.bid.entity.Bid;
import com.ddangddang.domain.bid.repository.BidRepository;
import com.ddangddang.domain.member.entity.Member;
import com.ddangddang.domain.member.entity.MemberRoleType;
import com.ddangddang.domain.member.repository.MemberRepository;
import com.ddangddang.support.IntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// 애플리케이션 코드가 잘못돼도 DB가 마지막으로 막아 주는 규칙을 확인한다.
@IntegrationTest
class AuctionSchemaIntegrationTest {

    private static final AtomicInteger SEQ = new AtomicInteger();
    private static final LocalDateTime START_AT = LocalDateTime.of(2030, 1, 1, 12, 0);

    @Autowired
    private AuctionRepository auctionRepository;

    @Autowired
    private BidRepository bidRepository;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("새 경매는 입찰이 없는 시작 전 상태로 저장된다.")
    void savesNewAuction() {
        Long id = saveAuction(START_AT.plusHours(1)).getId();

        Auction auction = auctionRepository.findById(id).orElseThrow();
        assertThat(auction.getStatus()).isEqualTo(AuctionStatus.SCHEDULED);
        assertThat(auction.getCurrentPrice()).isNull();
        assertThat(auction.getHighestBidder()).isNull();
        assertThat(auction.getBidCount()).isZero();
        assertThat(auction.getStartAt()).isEqualTo(START_AT);
    }

    @Test
    @DisplayName("마감 시각이 시작 시각보다 늦지 않으면 저장되지 않는다.")
    void rejectsInvalidPeriod() {
        assertThatThrownBy(() -> saveAuction(START_AT))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("ck_auction_period");
    }

    @Test
    @DisplayName("현재가만 있고 최고 입찰자가 없는 상태는 저장되지 않는다.")
    void rejectsPriceWithoutBidder() {
        Long id = saveAuction(START_AT.plusHours(1)).getId();

        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE auction SET current_price = 10000, bid_count = 1 WHERE auction_id = ?", id))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("ck_auction_highest_bid");
    }

    @Test
    @DisplayName("같은 경매에 같은 순번의 입찰이 두 번 저장되지 않는다.")
    void rejectsDuplicateBidSeq() {
        Auction auction = saveAuction(START_AT.plusHours(1));
        Member bidder = saveMember(MemberRoleType.BUYER);
        bidRepository.save(new Bid(auction, bidder, 10_000, 1));

        assertThatThrownBy(() -> bidRepository.save(new Bid(auction, bidder, 11_000, 1)))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_bid_auction_seq");
    }

    private Auction saveAuction(LocalDateTime endAt) {
        return auctionRepository.save(Auction.builder()
                .seller(saveMember(MemberRoleType.SELLER))
                .title("빈티지 카메라")
                .description("정상 작동합니다.")
                .startPrice(10_000)
                .minBidUnit(1_000)
                .startAt(START_AT)
                .endAt(endAt)
                .now(START_AT.minusDays(1))
                .build());
    }

    private Member saveMember(MemberRoleType role) {
        int seq = SEQ.incrementAndGet();
        return memberRepository.save(Member.builder()
                .email("schema" + seq + "@example.com")
                .password("encoded")
                .nickname("schema" + seq)
                .role(role)
                .build());
    }
}
