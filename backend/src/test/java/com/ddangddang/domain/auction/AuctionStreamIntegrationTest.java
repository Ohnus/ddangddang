package com.ddangddang.domain.auction;

import com.ddangddang.domain.auction.entity.Auction;
import com.ddangddang.domain.auction.repository.AuctionRepository;
import com.ddangddang.domain.auction.stream.AuctionStreamService;
import com.ddangddang.domain.bid.exception.BidRejectedException;
import com.ddangddang.domain.bid.processor.BidProcessor;
import com.ddangddang.domain.member.entity.Member;
import com.ddangddang.domain.member.entity.MemberRoleType;
import com.ddangddang.domain.member.repository.MemberRepository;
import com.ddangddang.support.IntegrationTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
@DisplayName("실시간 경매 상태는")
class AuctionStreamIntegrationTest {

    private static final AtomicInteger SEQ = new AtomicInteger();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private BidProcessor bidProcessor;

    @Autowired
    private AuctionStreamService auctionStreamService;

    @Autowired
    private AuctionRepository auctionRepository;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("연결하자마자 현재 값을 보내고, 입찰이 성공하면 바뀐 값을 보낸다.")
    void sendsInitialStateAndBids() throws Exception {
        Long auctionId = saveAuction();
        Member buyer = saveMember(MemberRoleType.BUYER);

        MvcResult stream = subscribe(auctionId);
        assertThat(states(stream)).hasSize(1);
        assertThat(JsonPath.<Integer>read(states(stream).getFirst(), "$.bidSeq")).isZero();
        assertThat(JsonPath.<Integer>read(states(stream).getFirst(), "$.minBidPrice")).isEqualTo(10_000);

        bidProcessor.place(auctionId, buyer.getId(), 12_000);

        String state = awaitStates(stream, 2).getLast();
        assertThat(JsonPath.<Integer>read(state, "$.bidSeq")).isEqualTo(1);
        assertThat(JsonPath.<Integer>read(state, "$.currentPrice")).isEqualTo(12_000);
        assertThat(JsonPath.<Integer>read(state, "$.minBidPrice")).isEqualTo(13_000);
        assertThat(JsonPath.<String>read(state, "$.highestBidderNickname")).isEqualTo(buyer.getNickname());
        assertThat(JsonPath.<String>read(state, "$.serverTime")).isNotBlank();
    }

    @Test
    @DisplayName("거절된 입찰은 알리지 않는다.")
    void ignoresRejectedBid() throws Exception {
        Long auctionId = saveAuction();
        Member buyer = saveMember(MemberRoleType.BUYER);
        MvcResult stream = subscribe(auctionId);

        assertThatThrownBy(() -> bidProcessor.place(auctionId, buyer.getId(), 9_000))
                .isInstanceOf(BidRejectedException.class);
        bidProcessor.place(auctionId, buyer.getId(), 10_000);

        assertThat(awaitStates(stream, 2)).hasSize(2);
    }

    @Test
    @DisplayName("마감되면 낙찰 결과를 보내고 연결을 닫는다.")
    void sendsResultAndCloses() throws Exception {
        Long auctionId = saveAuction();
        Member buyer = saveMember(MemberRoleType.BUYER);
        bidProcessor.place(auctionId, buyer.getId(), 10_000);
        int before = auctionStreamService.countSubscribers();
        MvcResult stream = subscribe(auctionId);
        assertThat(auctionStreamService.countSubscribers()).isEqualTo(before + 1);

        jdbcTemplate.update("UPDATE auction SET end_at = ? WHERE auction_id = ?", LocalDateTime.now(), auctionId);
        bidProcessor.close(auctionId);

        String state = awaitStates(stream, 2).getLast();
        assertThat(JsonPath.<String>read(state, "$.status")).isEqualTo("SOLD");
        assertThat(JsonPath.<String>read(state, "$.highestBidderNickname")).isEqualTo(buyer.getNickname());
        stream.getAsyncResult(5_000);
        await().atMost(Duration.ofSeconds(5))
                .untilAsserted(() -> assertThat(auctionStreamService.countSubscribers()).isEqualTo(before));
    }

    @Test
    @DisplayName("이미 끝난 경매는 결과만 보내고 바로 닫는다.")
    void closesImmediatelyWhenFinished() throws Exception {
        Long auctionId = saveAuction();
        bidProcessor.cancel(auctionId);
        int before = auctionStreamService.countSubscribers();

        MvcResult stream = subscribe(auctionId);

        stream.getAsyncResult(5_000);
        assertThat(JsonPath.<String>read(states(stream).getFirst(), "$.status")).isEqualTo("CANCELED");
        assertThat(auctionStreamService.countSubscribers()).isEqualTo(before);
    }

    @Test
    @DisplayName("없는 경매는 구독으로 남기지 않고 404를 JSON으로 응답한다.")
    void rejectsUnknownAuction() throws Exception {
        int before = auctionStreamService.countSubscribers();

        mockMvc.perform(get("/api/v1/auctions/999999/stream").accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("AUCTION_NOT_FOUND"));

        assertThat(auctionStreamService.countSubscribers()).isEqualTo(before);
    }

    private MvcResult subscribe(Long auctionId) throws Exception {
        return mockMvc.perform(get("/api/v1/auctions/" + auctionId + "/stream").accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isOk())
                .andExpect(request().asyncStarted())
                .andReturn();
    }

    private List<String> awaitStates(MvcResult stream, int count) {
        return await().atMost(Duration.ofSeconds(5)).until(() -> states(stream), states -> states.size() >= count);
    }

    private List<String> states(MvcResult stream) {
        return new String(stream.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8).lines()
                .filter(line -> line.startsWith("data:"))
                .map(line -> line.substring("data:".length()))
                .toList();
    }

    private Long saveAuction() {
        LocalDateTime now = LocalDateTime.now();
        return auctionRepository.save(Auction.builder()
                .seller(saveMember(MemberRoleType.SELLER))
                .title("물건").description("설명").startPrice(10_000).minBidUnit(1_000)
                .startAt(now).endAt(now.plusHours(1)).now(now)
                .build()).getId();
    }

    private Member saveMember(MemberRoleType role) {
        int seq = SEQ.incrementAndGet();
        return memberRepository.save(Member.builder()
                .email("stream" + seq + "@example.com").password("encoded").nickname("실시간" + seq).role(role)
                .build());
    }
}
