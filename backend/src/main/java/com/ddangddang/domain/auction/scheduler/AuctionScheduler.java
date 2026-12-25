package com.ddangddang.domain.auction.scheduler;

import com.ddangddang.domain.auction.repository.AuctionRepository;
import com.ddangddang.domain.bid.processor.BidProcessor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.function.Predicate;

/* ===============================
 *  시각이 된 경매를 열고 닫는다.
 *  여기서는 대상만 찾고, 상태를 바꿀지는 BidProcessor가 락을 얻은 뒤 다시 판단한다.
 *  늦게 실행돼도 마감이 지난 입찰은 입찰 처리에서 거절되므로 결과는 달라지지 않는다.
 *  =============================== */
@Component
@RequiredArgsConstructor
@Slf4j
public class AuctionScheduler {

    private final AuctionRepository auctionRepository;
    private final BidProcessor bidProcessor;
    private final Clock clock;

    // 시작을 먼저 처리한다. 서버가 꺼져 있는 동안 시작과 마감이 모두 지난 경매도 한 번에 끝난다.
    @Scheduled(fixedDelayString = "${auction.scheduler.delay-ms}")
    public void run() {
        LocalDateTime now = LocalDateTime.now(clock);
        process("시작", auctionRepository.findIdsToOpen(now), bidProcessor::open);
        process("마감", auctionRepository.findIdsToClose(now), bidProcessor::close);
    }

    // 경매마다 트랜잭션이 따로라서 하나가 실패해도 나머지는 진행하고, 실패한 경매는 다음 실행 때 다시 시도한다.
    private void process(String name, List<Long> auctionIds, Predicate<Long> action) {
        for (Long auctionId : auctionIds) {
            try {
                if (action.test(auctionId)) {
                    log.info("경매 {} 처리: auctionId={}", name, auctionId);
                }
            } catch (RuntimeException e) {
                log.error("경매 {} 처리 실패: auctionId={}", name, auctionId, e);
            }
        }
    }
}
