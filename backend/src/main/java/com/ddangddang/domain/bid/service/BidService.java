package com.ddangddang.domain.bid.service;

import com.ddangddang.domain.bid.dto.response.BidCreateResponseDto;
import com.ddangddang.domain.bid.processor.BidProcessor;
import com.ddangddang.global.exception.BusinessException;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Locale;

@Service
@RequiredArgsConstructor
public class BidService {

    // Prometheus에서는 bid_requests_total{result="accepted"} 형태로 보인다.
    static final String METRIC_NAME = "bid.requests";

    private final BidQueue bidQueue;
    private final BidProcessor bidProcessor;
    private final MeterRegistry meterRegistry;

    // 트랜잭션을 여기서 열지 않는다. 처리 방식마다 트랜잭션 범위와 재시도 방법이 다르다.
    public BidCreateResponseDto place(Long auctionId, Long bidderId, long price) {
        try {
            BidCreateResponseDto response = bidQueue.run(() -> bidProcessor.place(auctionId, bidderId, price));
            count("accepted");
            return response;
        } catch (BusinessException e) {
            count(e.getErrorcode().name().toLowerCase(Locale.ROOT));
            throw e;
        }
    }

    private void count(String result) {
        meterRegistry.counter(METRIC_NAME, "result", result).increment();
    }
}
