package com.ddangddang.domain.bid.service;

import com.ddangddang.global.exception.BusinessException;
import com.ddangddang.global.exception.ErrorCode;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("입찰 줄은")
class BidQueueTest {

    private static final int ONE_SEAT = 3; // 커넥션 3개 중 2개는 남겨 두므로 한 번에 하나만 들어간다.

    private final SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
    private final ExecutorService executor = Executors.newCachedThreadPool();
    private final List<String> processed = Collections.synchronizedList(new ArrayList<>());

    @AfterEach
    void tearDown() {
        executor.shutdownNow();
    }

    @Test
    @DisplayName("온 순서대로 들여보낸다.")
    void keepsArrivalOrder() throws Exception {
        BidQueue queue = new BidQueue(ONE_SEAT, 10_000, meterRegistry);
        CountDownLatch release = new CountDownLatch(1);
        List<Future<?>> bids = new ArrayList<>();
        bids.add(executor.submit(() -> process(queue, "처리 중", release)));
        waitUntilProcessed(1);

        for (int i = 1; i <= 5; i++) {
            String name = i + "번째";
            bids.add(executor.submit(() -> process(queue, name, null)));
            waitUntilWaiting(i); // 앞사람이 줄을 선 뒤에 다음 사람이 온다.
        }
        release.countDown();
        for (Future<?> bid : bids) {
            bid.get(5, TimeUnit.SECONDS);
        }

        assertThat(processed).containsExactly("처리 중", "1번째", "2번째", "3번째", "4번째", "5번째");
    }

    // 새치기는 아주 짧은 순간에 일어나서 한 번으로는 잡히지 않는다. 여러 번 반복해 한 번도 없는지 본다.
    @Test
    @DisplayName("자리가 나는 순간 도착한 입찰도 기다리던 입찰 뒤에 세운다.")
    void newcomerDoesNotOvertake() throws Exception {
        BidQueue queue = new BidQueue(ONE_SEAT, 10_000, meterRegistry);
        int overtaken = 0;

        for (int round = 0; round < 200; round++) {
            processed.clear();
            CountDownLatch release = new CountDownLatch(1);
            // 자리를 비우자마자 같은 스레드가 다시 온다.
            Future<?> returning = executor.submit(() -> {
                process(queue, "처리 중", release);
                process(queue, "막 도착", null);
            });
            waitUntilProcessed(1);
            Future<?> waiting = executor.submit(() -> process(queue, "기다리던", null));
            waitUntilWaiting(1);
            release.countDown();
            returning.get(5, TimeUnit.SECONDS);
            waiting.get(5, TimeUnit.SECONDS);
            overtaken += processed.indexOf("막 도착") < processed.indexOf("기다리던") ? 1 : 0;
        }

        assertThat(overtaken).isZero();
    }

    @Test
    @DisplayName("기다려도 차례가 오지 않으면 서버 혼잡으로 알리고, 자리가 나면 다시 받는다.")
    void givesUpAfterTimeout() throws Exception {
        BidQueue queue = new BidQueue(ONE_SEAT, 50, meterRegistry);
        CountDownLatch release = new CountDownLatch(1);
        Future<?> first = executor.submit(() -> process(queue, "처리 중", release));
        waitUntilProcessed(1);

        assertThatThrownBy(() -> process(queue, "늦음", null))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorcode()).isEqualTo(ErrorCode.SERVER_BUSY));

        release.countDown();
        first.get(5, TimeUnit.SECONDS);
        process(queue, "다시", null);
        assertThat(processed).containsExactly("처리 중", "다시");
    }

    @Test
    @DisplayName("입찰이 거절돼도 자리를 돌려준다.")
    void releasesSeatOnFailure() {
        BidQueue queue = new BidQueue(ONE_SEAT, 50, meterRegistry);

        for (int i = 0; i < 3; i++) {
            assertThatThrownBy(() -> queue.run(() -> {
                throw new BusinessException(ErrorCode.BID_PRICE_TOO_LOW);
            })).isInstanceOfSatisfying(BusinessException.class,
                    e -> assertThat(e.getErrorcode()).isEqualTo(ErrorCode.BID_PRICE_TOO_LOW));
        }
    }

    private void process(BidQueue queue, String name, CountDownLatch release) {
        queue.run(() -> {
            processed.add(name);
            if (release != null) {
                await(release);
            }
            return null;
        });
    }

    private void waitUntilProcessed(int count) throws InterruptedException {
        for (int i = 0; processed.size() < count; i++) {
            assertThat(i).as("처리되기를 기다림").isLessThan(5_000);
            Thread.sleep(1);
        }
    }

    private void waitUntilWaiting(int count) throws InterruptedException {
        for (int i = 0; meterRegistry.get(BidQueue.METRIC_NAME).gauge().value() < count; i++) {
            assertThat(i).as("줄 서기를 기다림").isLessThan(5_000);
            Thread.sleep(1);
        }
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
}
