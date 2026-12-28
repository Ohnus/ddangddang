package com.ddangddang.domain.bid;

import com.ddangddang.domain.auction.entity.Auction;
import com.ddangddang.domain.auction.repository.AuctionRepository;
import com.ddangddang.domain.member.entity.Member;
import com.ddangddang.domain.member.entity.MemberRoleType;
import com.ddangddang.domain.member.repository.MemberRepository;
import com.ddangddang.global.auth.jwt.util.JwtTokenType;
import com.ddangddang.global.auth.jwt.util.JwtUtil;
import com.ddangddang.support.IntegrationTest;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
@DisplayName("입찰 API는")
class BidApiIntegrationTest {

    private static final AtomicInteger SEQ = new AtomicInteger();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AuctionRepository auctionRepository;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private MeterRegistry meterRegistry;

    private Member seller;
    private Member buyer;

    @BeforeEach
    void setUp() {
        seller = saveMember(MemberRoleType.SELLER);
        buyer = saveMember(MemberRoleType.BUYER);
    }

    @Test
    @DisplayName("성공하면 순번을 돌려주고 경매의 현재가를 바꾼다.")
    void acceptsBid() throws Exception {
        Long auctionId = saveAuction(LocalDateTime.now().plusHours(1));

        bid(auctionId, buyer, "10000").andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.bidSeq").value(1))
                .andExpect(jsonPath("$.data.price").value(10_000));
        bid(auctionId, buyer, "11000").andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.bidSeq").value(2));

        mockMvc.perform(get("/api/v1/auctions/" + auctionId))
                .andExpect(jsonPath("$.data.currentPrice").value(11_000))
                .andExpect(jsonPath("$.data.bidCount").value(2));
    }

    @Test
    @DisplayName("금액이 낮으면 409와 함께 현재가와 최소 입찰 금액을 알려주고 사유별로 센다.")
    void explainsRejection() throws Exception {
        Long auctionId = saveAuction(LocalDateTime.now().plusHours(1));
        bid(auctionId, buyer, "10000").andExpect(status().isCreated());
        double before = rejectedCount("bid_price_too_low");

        bid(auctionId, buyer, "10500").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BID_PRICE_TOO_LOW"))
                .andExpect(jsonPath("$.detail.currentPrice").value(10_000))
                .andExpect(jsonPath("$.detail.minBidPrice").value(11_000));

        assertThat(rejectedCount("bid_price_too_low")).isEqualTo(before + 1);
    }

    @Test
    @DisplayName("마감 시각이 지났으면 상태가 아직 진행 중이어도 거절한다.")
    void rejectsAfterEndAt() throws Exception {
        Long auctionId = saveAuction(LocalDateTime.now().minusSeconds(1));

        bid(auctionId, buyer, "10000").andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("마감된 경매입니다."));
    }

    @Test
    @DisplayName("구매자만 받고, 없는 경매는 404를 응답한다.")
    void checksRoleAndAuction() throws Exception {
        Long auctionId = saveAuction(LocalDateTime.now().plusHours(1));

        bid(auctionId, seller, "10000").andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/auctions/" + auctionId + "/bids")).andExpect(status().isUnauthorized());
        bid(999_999L, buyer, "10000").andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").doesNotExist());
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"0", "-1", "null", "10000.9", "\"abc\"", "1000000000001", "9223372036854775808"})
    @DisplayName("올바른 금액이 아니면 400을 응답한다.")
    void rejectsInvalidPrice(String price) throws Exception {
        bid(saveAuction(LocalDateTime.now().plusHours(1)), buyer, price).andExpect(status().isBadRequest());
    }

    private ResultActions bid(Long auctionId, Member member, String price) throws Exception {
        String token = jwtUtil.createJwt(
                member.getId(), member.getEmail(), "ROLE_" + member.getRole(), JwtTokenType.ACCESS);
        return mockMvc.perform(post("/api/v1/auctions/" + auctionId + "/bids")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"price\": " + price + "}"));
    }

    private double rejectedCount(String result) {
        return meterRegistry.counter("bid.requests", "result", result).count();
    }

    private Long saveAuction(LocalDateTime endAt) {
        LocalDateTime startAt = LocalDateTime.now().minusHours(1);
        return auctionRepository.save(Auction.builder()
                .seller(seller).title("물건").description("설명").startPrice(10_000).minBidUnit(1_000)
                .startAt(startAt).endAt(endAt).now(startAt)
                .build()).getId();
    }

    private Member saveMember(MemberRoleType role) {
        int seq = SEQ.incrementAndGet();
        return memberRepository.save(Member.builder()
                .email("bidapi" + seq + "@example.com").password("encoded").nickname("bidapi" + seq).role(role)
                .build());
    }
}
