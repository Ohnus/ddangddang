package com.ddangddang.domain.auction;

import com.ddangddang.domain.auction.entity.Auction;
import com.ddangddang.domain.auction.entity.AuctionStatus;
import com.ddangddang.domain.auction.repository.AuctionRepository;
import com.ddangddang.domain.auction.scheduler.AuctionScheduler;
import com.ddangddang.domain.bid.processor.BidProcessor;
import com.ddangddang.domain.member.entity.Member;
import com.ddangddang.domain.member.entity.MemberRoleType;
import com.ddangddang.domain.member.repository.MemberRepository;
import com.ddangddang.global.auth.jwt.util.JwtTokenType;
import com.ddangddang.global.auth.jwt.util.JwtUtil;
import com.ddangddang.support.IntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class AuctionLifecycleIntegrationTest {

    private static final AtomicInteger SEQ = new AtomicInteger();

    @Autowired
    private AuctionScheduler auctionScheduler;

    @Autowired
    private BidProcessor bidProcessor;

    @Autowired
    private AuctionRepository auctionRepository;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("스케줄러는 시각이 된 경매만 열고 닫으며, 두 번 실행해도 결과가 같다.")
    void opensAndClosesDueAuctions() {
        LocalDateTime now = LocalDateTime.now();
        Member buyer = saveMember(MemberRoleType.BUYER);
        Long toOpen = saveScheduled(now.minusSeconds(1), now.plusHours(1));
        Long notYet = saveScheduled(now.plusHours(1), now.plusHours(2));
        Long missedAll = saveScheduled(now.minusHours(2), now.minusHours(1));
        Long unsold = saveOngoing(now.plusHours(1));
        Long sold = saveOngoing(now.plusHours(1));
        Long stillOngoing = saveOngoing(now.plusHours(1));
        bidProcessor.place(sold, buyer.getId(), 10_000);
        jdbcTemplate.update("UPDATE auction SET end_at = ? WHERE auction_id IN (?, ?)", now, unsold, sold);

        for (int i = 0; i < 2; i++) {
            auctionScheduler.run();

            assertThat(statusOf(toOpen)).isEqualTo(AuctionStatus.ONGOING);
            assertThat(statusOf(notYet)).isEqualTo(AuctionStatus.SCHEDULED);
            assertThat(statusOf(missedAll)).isEqualTo(AuctionStatus.UNSOLD);
            assertThat(statusOf(unsold)).isEqualTo(AuctionStatus.UNSOLD);
            assertThat(statusOf(stillOngoing)).isEqualTo(AuctionStatus.ONGOING);
            Auction soldAuction = auctionRepository.findById(sold).orElseThrow();
            assertThat(soldAuction.getStatus()).isEqualTo(AuctionStatus.SOLD);
            assertThat(soldAuction.getHighestBidder().getId()).isEqualTo(buyer.getId());
        }
    }

    @Test
    @DisplayName("관리자가 중단하면 더 입찰할 수 없고, 다시 중단하면 409를 응답한다.")
    void adminCancels() throws Exception {
        Member admin = saveMember(MemberRoleType.ADMIN);
        Long auctionId = saveOngoing(LocalDateTime.now().plusHours(1));

        cancel(auctionId, admin).andExpect(status().isOk());

        assertThat(statusOf(auctionId)).isEqualTo(AuctionStatus.CANCELED);
        mockMvc.perform(post("/api/v1/auctions/" + auctionId + "/bids")
                        .header("Authorization", bearer(saveMember(MemberRoleType.BUYER)))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"price\": 10000}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("진행 중인 경매가 아닙니다."));
        cancel(auctionId, admin).andExpect(status().isConflict());
        cancel(999_999L, admin).andExpect(status().isNotFound());
    }

    private ResultActions cancel(Long auctionId, Member member) throws Exception {
        return mockMvc.perform(post("/api/v1/auctions/" + auctionId + "/cancel")
                .header("Authorization", bearer(member)));
    }

    private String bearer(Member member) {
        return "Bearer " + jwtUtil.createJwt(
                member.getId(), member.getEmail(), "ROLE_" + member.getRole(), JwtTokenType.ACCESS);
    }

    private AuctionStatus statusOf(Long auctionId) {
        return auctionRepository.findById(auctionId).orElseThrow().getStatus();
    }

    private Long saveScheduled(LocalDateTime startAt, LocalDateTime endAt) {
        return save(startAt, endAt, startAt.minusHours(1));
    }

    private Long saveOngoing(LocalDateTime endAt) {
        LocalDateTime startAt = LocalDateTime.now().minusHours(1);
        return save(startAt, endAt, startAt);
    }

    private Long save(LocalDateTime startAt, LocalDateTime endAt, LocalDateTime now) {
        return auctionRepository.save(Auction.builder()
                .seller(saveMember(MemberRoleType.SELLER))
                .title("물건").description("설명").startPrice(10_000).minBidUnit(1_000)
                .startAt(startAt).endAt(endAt).now(now)
                .build()).getId();
    }

    private Member saveMember(MemberRoleType role) {
        int seq = SEQ.incrementAndGet();
        return memberRepository.save(Member.builder()
                .email("life" + seq + "@example.com").password("encoded").nickname("life" + seq).role(role)
                .build());
    }
}
