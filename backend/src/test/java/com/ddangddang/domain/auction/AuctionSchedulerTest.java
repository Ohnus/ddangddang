package com.ddangddang.domain.auction;

import com.ddangddang.domain.auction.repository.AuctionRepository;
import com.ddangddang.domain.auction.scheduler.AuctionScheduler;
import com.ddangddang.domain.bid.processor.BidProcessor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class AuctionSchedulerTest {

    private final AuctionRepository auctionRepository = mock(AuctionRepository.class);
    private final BidProcessor bidProcessor = mock(BidProcessor.class);

    @Test
    @DisplayName("경매 하나가 실패해도 나머지를 계속 처리한다.")
    void continuesAfterFailure() {
        given(auctionRepository.findIdsToOpen(any())).willReturn(List.of(1L, 2L));
        given(auctionRepository.findIdsToClose(any())).willReturn(List.of(3L, 4L));
        given(bidProcessor.open(1L)).willThrow(new IllegalStateException("일부러 낸 오류"));
        given(bidProcessor.close(3L)).willThrow(new IllegalStateException("일부러 낸 오류"));

        new AuctionScheduler(auctionRepository, bidProcessor, Clock.systemDefaultZone()).run();

        verify(bidProcessor).open(2L);
        verify(bidProcessor).close(4L);
    }
}
