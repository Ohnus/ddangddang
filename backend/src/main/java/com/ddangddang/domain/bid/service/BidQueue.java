package com.ddangddang.domain.bid.service;

import com.ddangddang.global.exception.BusinessException;
import com.ddangddang.global.exception.ErrorCode;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/* ===============================
 *  입찰이 DB 커넥션을 받기 전에 서는 줄. 온 순서대로 들여보낸다.
 *  커넥션 풀(HikariCP)은 순서를 지키지 않아서, 막 도착한 입찰이 기다리던 입찰보다 먼저 커넥션을 가져갈 수 있다.
 *  그러면 먼저 온 입찰이 밀리는 사이 가격이 올라 거절된다.
 *  =============================== */
@Component
public class BidQueue {

    // Prometheus에서는 bid_queue_waiting으로 보인다.
    static final String METRIC_NAME = "bid.queue.waiting";

    // 마감 처리, 화면 조회, 실시간 전송이 쓸 커넥션. 입찰이 전부 가져가면 커넥션 풀에서 다시 줄이 생긴다.
    private static final int RESERVED_CONNECTIONS = 2;

    private final Semaphore seats;
    private final long timeoutMs;

    public BidQueue(@Value("${spring.datasource.hikari.maximum-pool-size}") int poolSize,
                    @Value("${spring.datasource.hikari.connection-timeout}") long timeoutMs,
                    MeterRegistry meterRegistry) {
        this.seats = new Semaphore(Math.max(1, poolSize - RESERVED_CONNECTIONS), true); // true: 온 순서를 지킨다
        this.timeoutMs = timeoutMs;
        meterRegistry.gauge(METRIC_NAME, seats, Semaphore::getQueueLength);
    }

    // 트랜잭션 바깥에서 불러야 한다. 트랜잭션이 먼저 시작되면 커넥션을 받은 뒤에 줄을 서게 된다.
    public <T> T run(Supplier<T> work) {
        enter();
        try {
            return work.get();
        } finally {
            seats.release();
        }
    }

    private void enter() {
        try {
            if (!seats.tryAcquire(timeoutMs, TimeUnit.MILLISECONDS)) {
                throw new BusinessException(ErrorCode.SERVER_BUSY);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("입찰 순서를 기다리다가 중단되었습니다.", e);
        }
    }
}
