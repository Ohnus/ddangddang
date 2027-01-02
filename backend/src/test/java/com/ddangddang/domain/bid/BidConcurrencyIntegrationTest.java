package com.ddangddang.domain.bid;

import com.ddangddang.domain.auction.entity.Auction;
import com.ddangddang.domain.auction.entity.AuctionStatus;
import com.ddangddang.domain.auction.repository.AuctionRepository;
import com.ddangddang.domain.bid.processor.BidProcessor;
import com.ddangddang.domain.bid.service.BidService;
import com.ddangddang.domain.member.entity.Member;
import com.ddangddang.domain.member.entity.MemberRoleType;
import com.ddangddang.domain.member.repository.MemberRepository;
import com.ddangddang.global.exception.BusinessException;
import com.ddangddang.global.exception.ErrorCode;
import com.ddangddang.support.IntegrationTest;
import com.zaxxer.hikari.HikariDataSource;
import com.zaxxer.hikari.HikariPoolMXBean;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import java.util.stream.IntStream;
import java.util.stream.LongStream;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
class BidConcurrencyIntegrationTest {

    private static final AtomicInteger SEQ = new AtomicInteger();
    private static final long START_PRICE = 10_000;
    private static final long MIN_BID_UNIT = 1_000;

    @Autowired
    private BidProcessor bidProcessor;

    @Autowired
    private BidService bidService;

    @Autowired
    private HikariDataSource dataSource;

    @Autowired
    private MeterRegistry meterRegistry;

    @Autowired
    private AuctionRepository auctionRepository;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Nested
    @DisplayName("동시성 처리가 없으면")
    class WithoutConcurrencyControl {

        // 모두가 현재가를 읽은 뒤에야 갱신이 시작되게 한다. 커넥션 풀(20개)보다 적어야 서로 기다리다 멈추지 않는다.
        private static final int BIDDERS = 10;

        @Test
        @DisplayName("낮은 입찰이 높은 입찰을 덮어쓴다.")
        void lowerBidOverwritesHigherBid() throws Exception {
            Long auctionId = saveAuction(Duration.ofHours(1));
            List<Long> bidders = saveBidders(2);
            CountDownLatch lowBidRead = new CountDownLatch(1);
            CountDownLatch highBidDone = new CountDownLatch(1);
            BidProcessor slow = unsafe(() -> {
                lowBidRead.countDown();
                await(highBidDone);
            });

            try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
                Future<?> lowBid = executor.submit(() -> slow.place(auctionId, bidders.get(0), 11_000));
                await(lowBidRead);
                unsafe(() -> { }).place(auctionId, bidders.get(1), 50_000);
                highBidDone.countDown();
                lowBid.get(10, TimeUnit.SECONDS);
            }

            Auction auction = auctionRepository.findById(auctionId).orElseThrow();
            assertThat(auction.getCurrentPrice()).isEqualTo(11_000);
            assertThat(findViolations(auctionId, 2)).isNotEmpty();
        }

        @Test
        @DisplayName("같은 금액의 입찰이 모두 성공한다.")
        void samePriceBidsAllSucceed() {
            Long auctionId = saveAuction(Duration.ofHours(1));

            Result result = placeAll(unsafeTogether(), auctionId, Collections.nCopies(BIDDERS, START_PRICE));

            assertThat(result.accepted()).isEqualTo(BIDDERS);
            assertThat(findViolations(auctionId, result.accepted())).hasSize(BIDDERS - 1);
        }

        @Test
        @DisplayName("낙찰이 확정된 뒤에 입찰이 반영돼 낙찰자가 바뀐다.")
        void bidChangesWinnerAfterClose() throws Exception {
            Long auctionId = saveAuction(Duration.ofSeconds(1));
            List<Long> bidders = saveBidders(2);
            LocalDateTime endAt = auctionRepository.findById(auctionId).orElseThrow().getEndAt();
            BidProcessor fast = unsafe(() -> { });
            fast.place(auctionId, bidders.get(0), 10_000);
            CountDownLatch lateBidRead = new CountDownLatch(1);
            CountDownLatch closed = new CountDownLatch(1);

            try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
                Future<?> lateBid = executor.submit(() -> unsafe(() -> {
                    lateBidRead.countDown();
                    await(closed);
                }).place(auctionId, bidders.get(1), 11_000));
                await(lateBidRead);
                sleepUntil(endAt.plusNanos(100_000_000));
                assertThat(fast.close(auctionId)).isTrue();
                assertThat(highestBidderId(auctionId)).isEqualTo(bidders.get(0));
                closed.countDown();
                lateBid.get(10, TimeUnit.SECONDS);
            }

            assertThat(auctionRepository.findById(auctionId).orElseThrow().getStatus()).isEqualTo(AuctionStatus.SOLD);
            assertThat(highestBidderId(auctionId)).isEqualTo(bidders.get(1));
        }

        private BidProcessor unsafeTogether() {
            CyclicBarrier allRead = new CyclicBarrier(BIDDERS);
            return unsafe(() -> {
                try {
                    allRead.await(10, TimeUnit.SECONDS);
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            });
        }

        private BidProcessor unsafe(Runnable beforeUpdate) {
            return new UnsafeBidProcessor(auctionRepository, jdbcTemplate,
                    new TransactionTemplate(transactionManager), beforeUpdate);
        }
    }

    @Nested
    @DisplayName("비관적 락은")
    class PessimisticLock {

        private static final int BIDDERS = 100;

        @Test
        @DisplayName("서로 다른 금액이 동시에 들어와도 규칙대로 오르고 가장 높은 입찰이 남는다.")
        void keepsHighestBid() {
            Long auctionId = saveAuction(Duration.ofHours(1));
            List<Long> prices = new ArrayList<>(LongStream.range(0, BIDDERS)
                    .map(i -> START_PRICE + i * MIN_BID_UNIT).boxed().toList());
            Collections.shuffle(prices);

            Result result = placeAll(bidProcessor, auctionId, prices);

            assertThat(result.accepted() + result.rejected(ErrorCode.BID_PRICE_TOO_LOW)).isEqualTo(BIDDERS);
            assertThat(auctionRepository.findById(auctionId).orElseThrow().getCurrentPrice())
                    .isEqualTo(Collections.max(prices));
            assertThat(findViolations(auctionId, result.accepted())).isEmpty();
        }

        @Test
        @DisplayName("같은 금액이 동시에 들어오면 하나만 성공시킨다.")
        void acceptsOnlyOneOfSamePrice() {
            Long auctionId = saveAuction(Duration.ofHours(1));

            Result result = placeAll(bidProcessor, auctionId, Collections.nCopies(BIDDERS, START_PRICE));

            assertThat(result.accepted()).isEqualTo(1);
            assertThat(result.rejected(ErrorCode.BID_PRICE_TOO_LOW)).isEqualTo(BIDDERS - 1);
            assertThat(findViolations(auctionId, 1)).isEmpty();
        }

        @Test
        @DisplayName("마감 전에 도착했어도 락을 기다리는 사이 마감이 지나면 거절한다.")
        void rejectsWhenEndedWhileWaiting() throws Exception {
            Long auctionId = saveAuction(Duration.ofSeconds(2));
            Long bidder = saveBidders(1).getFirst();
            LocalDateTime endAt = auctionRepository.findById(auctionId).orElseThrow().getEndAt();

            try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
                Future<Object> waiting = new TransactionTemplate(transactionManager).execute(status -> {
                    auctionRepository.findByIdForUpdate(auctionId);
                    assertThat(LocalDateTime.now()).isBefore(endAt.minusSeconds(1));
                    Future<Object> bid = executor.submit(() -> attempt(bidProcessor, auctionId, bidder, START_PRICE));
                    sleepUntil(endAt.plusNanos(100_000_000));
                    assertThat(bid.isDone()).isFalse();
                    return bid;
                });

                assertThat(waiting.get(10, TimeUnit.SECONDS)).isEqualTo(ErrorCode.AUCTION_ENDED);
            }
            assertThat(findViolations(auctionId, 0)).isEmpty();
        }

        @Test
        @DisplayName("입찰이 몰리는 중에 마감돼도, 확정한 뒤에는 입찰이 하나도 반영되지 않는다.")
        void acceptsNothingAfterClose() throws Exception {
            Long auctionId = saveAuction(Duration.ofMillis(700));

            finishDuringBids(auctionId, () -> bidProcessor.close(auctionId), AuctionStatus.SOLD);
        }

        @Test
        @DisplayName("입찰이 몰리는 중에 강제 중단해도, 중단한 뒤에는 입찰이 하나도 반영되지 않는다.")
        void acceptsNothingAfterCancel() throws Exception {
            Long auctionId = saveAuction(Duration.ofHours(1));
            LocalDateTime cancelAt = LocalDateTime.now().plusNanos(500_000_000);

            finishDuringBids(auctionId, () -> {
                if (LocalDateTime.now().isBefore(cancelAt)) {
                    return false;
                }
                bidProcessor.cancel(auctionId);
                return true;
            }, AuctionStatus.CANCELED);
        }

        // 경매가 끝날 때까지 여러 명이 계속 입찰하고, 끝난 순간의 결과가 그 뒤로 바뀌지 않는지 본다.
        private void finishDuringBids(Long auctionId, BooleanSupplier finish, AuctionStatus expected) throws Exception {
            List<Long> bidders = saveBidders(15);
            AtomicInteger step = new AtomicInteger();
            Map<String, Object> atFinish;
            int accepted = 0;

            try (ExecutorService executor = Executors.newFixedThreadPool(bidders.size())) {
                List<Future<Integer>> futures = bidders.stream().map(bidder -> executor.submit(() -> {
                    int success = 0;
                    while (true) {
                        Object outcome = attempt(bidProcessor, auctionId, bidder,
                                START_PRICE + step.getAndIncrement() * MIN_BID_UNIT);
                        if (outcome == ErrorCode.AUCTION_ENDED || outcome == ErrorCode.AUCTION_NOT_ONGOING) {
                            return success;
                        }
                        if (outcome instanceof RuntimeException e) {
                            throw e;
                        }
                        success += outcome.equals(true) ? 1 : 0;
                    }
                })).toList();

                while (!finish.getAsBoolean()) {
                    Thread.sleep(5);
                }
                atFinish = snapshot(auctionId);
                for (Future<Integer> future : futures) {
                    accepted += future.get(30, TimeUnit.SECONDS);
                }
            }

            assertThat(accepted).isPositive();
            assertThat(atFinish.get("status")).isEqualTo(expected.name());
            assertThat(snapshot(auctionId)).isEqualTo(atFinish);
            assertThat(findViolations(auctionId, accepted)).isEmpty();
        }

        private Map<String, Object> snapshot(Long auctionId) {
            return jdbcTemplate.queryForMap("""
                    SELECT a.status, a.current_price, a.highest_bidder_id, a.bid_count,
                           (SELECT COUNT(*) FROM bid b WHERE b.auction_id = a.auction_id) AS saved_bids
                    FROM auction a WHERE a.auction_id = ?""", auctionId);
        }
    }

    @Nested
    @DisplayName("한 경매에 입찰이 몰려 줄이 길어져도")
    class WhenCrowded {

        private static final int BIDDERS = 50;

        @Test
        @DisplayName("커넥션을 남겨 두어 다른 요청은 기다리지 않고, 줄을 선 입찰은 모두 처리한다.")
        void leavesConnectionsForOthers() throws Exception {
            Long auctionId = saveAuction(Duration.ofHours(1));
            List<Long> bidders = saveBidders(BIDDERS);
            HikariPoolMXBean pool = dataSource.getHikariPoolMXBean();
            int seats = dataSource.getMaximumPoolSize() - 2;

            try (ExecutorService executor = Executors.newFixedThreadPool(BIDDERS)) {
                List<Future<Object>> bids = new TransactionTemplate(transactionManager).execute(status -> {
                    auctionRepository.findByIdForUpdate(auctionId); // 아무 입찰도 끝나지 못하게 경매를 잠가 둔다.
                    List<Future<Object>> waiting = bidders.stream()
                            .map(bidder -> executor.submit(() -> attempt(bidService::place, auctionId, bidder, START_PRICE)))
                            .toList();
                    waitUntil(() -> waitingBids() == BIDDERS - seats && pool.getActiveConnections() == seats + 1);

                    assertThat(pool.getThreadsAwaitingConnection()).isZero();
                    return waiting;
                });

                List<Object> outcomes = new ArrayList<>();
                for (Future<Object> bid : bids) {
                    outcomes.add(bid.get(10, TimeUnit.SECONDS));
                }
                assertThat(Collections.frequency(outcomes, true)).isEqualTo(1);
                assertThat(Collections.frequency(outcomes, ErrorCode.BID_PRICE_TOO_LOW)).isEqualTo(BIDDERS - 1);
            }
            assertThat(findViolations(auctionId, 1)).isEmpty();
        }

        private double waitingBids() {
            return meterRegistry.get("bid.queue.waiting").gauge().value();
        }
    }

    private Long highestBidderId(Long auctionId) {
        return jdbcTemplate.queryForObject(
                "SELECT highest_bidder_id FROM auction WHERE auction_id = ?", Long.class, auctionId);
    }

    // 성공하면 true, 정상 거절이면 ErrorCode, 그 밖의 오류는 예외 그대로
    private record Result(List<Object> outcomes) {

        int accepted() {
            return Collections.frequency(outcomes, true);
        }

        int rejected(ErrorCode errorCode) {
            return Collections.frequency(outcomes, errorCode);
        }
    }

    // 금액마다 다른 구매자가 동시에 입찰한다.
    private Result placeAll(BidProcessor processor, Long auctionId, List<Long> prices) {
        List<Long> bidders = saveBidders(prices.size());
        CountDownLatch start = new CountDownLatch(1);

        try (ExecutorService executor = Executors.newFixedThreadPool(prices.size())) {
            List<Future<Object>> futures = IntStream.range(0, prices.size())
                    .mapToObj(i -> executor.submit(() -> {
                        await(start);
                        return attempt(processor, auctionId, bidders.get(i), prices.get(i));
                    }))
                    .toList();
            start.countDown();

            List<Object> outcomes = new ArrayList<>();
            for (Future<Object> future : futures) {
                outcomes.add(future.get(30, TimeUnit.SECONDS));
            }
            assertThat(outcomes).as("시스템 오류").noneMatch(Throwable.class::isInstance);
            return new Result(outcomes);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private interface Place {
        Object place(Long auctionId, Long bidderId, long price);
    }

    private Object attempt(BidProcessor processor, Long auctionId, Long bidderId, long price) {
        return attempt(processor::place, auctionId, bidderId, price);
    }

    private Object attempt(Place bid, Long auctionId, Long bidderId, long price) {
        try {
            bid.place(auctionId, bidderId, price);
            return true;
        } catch (BusinessException e) {
            return e.getErrorcode();
        } catch (RuntimeException e) {
            return e;
        }
    }

    // 루트 CLAUDE.md 6장의 정합성 검증 1~3번. 4번(마감 이후)은 finishDuringBids에서 확인한다. 어긋난 내용을 모아서 돌려준다.
    private List<String> findViolations(Long auctionId, int accepted) {
        List<String> violations = new ArrayList<>();
        Map<String, Object> auction = jdbcTemplate.queryForMap(
                "SELECT current_price, highest_bidder_id, bid_count FROM auction WHERE auction_id = ?", auctionId);
        List<Map<String, Object>> bids = jdbcTemplate.queryForList(
                "SELECT bid_seq, price, bidder_id FROM bid WHERE auction_id = ? ORDER BY bid_seq", auctionId);

        Long previous = null;
        for (int i = 0; i < bids.size(); i++) {
            Map<String, Object> bid = bids.get(i);
            long price = (long) bid.get("price");
            long minimum = previous == null ? START_PRICE : previous + MIN_BID_UNIT;
            if ((int) bid.get("bid_seq") != i + 1) {
                violations.add("순번이 이어지지 않음: %s".formatted(bid));
            }
            if (price < minimum) {
                violations.add("%d번 입찰 %d원 < 최소 %d원".formatted(i + 1, price, minimum));
            }
            previous = price;
        }

        Object lastBidder = bids.isEmpty() ? null : bids.getLast().get("bidder_id");
        if (!Objects.equals(auction.get("current_price"), previous)
                || !Objects.equals(auction.get("highest_bidder_id"), lastBidder)) {
            violations.add("경매의 현재가·최고 입찰자가 마지막 입찰과 다름: " + auction);
        }
        if (bids.size() != accepted || (int) auction.get("bid_count") != accepted) {
            violations.add("성공 응답 %d건, 저장된 입찰 %d건".formatted(accepted, bids.size()));
        }
        return violations;
    }

    private Long saveAuction(Duration untilEnd) {
        LocalDateTime now = LocalDateTime.now();
        return auctionRepository.save(Auction.builder()
                .seller(saveMembers(1, MemberRoleType.SELLER).getFirst())
                .title("물건").description("설명").startPrice(START_PRICE).minBidUnit(MIN_BID_UNIT)
                .startAt(now).endAt(now.plus(untilEnd)).now(now)
                .build()).getId();
    }

    private List<Long> saveBidders(int count) {
        return saveMembers(count, MemberRoleType.BUYER).stream().map(Member::getId).toList();
    }

    private List<Member> saveMembers(int count, MemberRoleType role) {
        return memberRepository.saveAll(IntStream.range(0, count).map(i -> SEQ.incrementAndGet())
                .mapToObj(seq -> Member.builder()
                        .email("bid" + seq + "@example.com").password("encoded").nickname("bid" + seq).role(role)
                        .build())
                .toList());
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("기다리던 신호가 오지 않았습니다.");
            }
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void waitUntil(BooleanSupplier condition) {
        LocalDateTime limit = LocalDateTime.now().plusSeconds(2);
        while (!condition.getAsBoolean()) {
            assertThat(LocalDateTime.now()).as("기다리던 상태가 되지 않음").isBefore(limit);
            sleepUntil(LocalDateTime.now().plusNanos(10_000_000));
        }
    }

    private static void sleepUntil(LocalDateTime time) {
        try {
            Thread.sleep(Math.max(0, Duration.between(LocalDateTime.now(), time).toMillis()));
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }
}
