package com.ddangddang.domain.bid.processor;

import com.ddangddang.domain.auction.entity.Auction;
import com.ddangddang.domain.auction.repository.AuctionRepository;
import com.ddangddang.domain.auction.stream.AuctionChangedEvent;
import com.ddangddang.domain.bid.dto.response.BidCreateResponseDto;
import com.ddangddang.domain.bid.entity.Bid;
import com.ddangddang.domain.bid.repository.BidRepository;
import com.ddangddang.domain.member.entity.Member;
import com.ddangddang.domain.member.repository.MemberRepository;
import com.ddangddang.global.exception.BusinessException;
import com.ddangddang.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;

// 비관적 락: 경매 행을 잠그고(SELECT ... FOR UPDATE) 한 번에 하나씩 처리한다.
@Component
@ConditionalOnProperty(name = "bid.strategy", havingValue = "pessimistic")
@RequiredArgsConstructor
public class PessimisticBidProcessor implements BidProcessor {

    private final AuctionRepository auctionRepository;
    private final BidRepository bidRepository;
    private final MemberRepository memberRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    @Override
    @Transactional
    public BidCreateResponseDto place(Long auctionId, Long bidderId, long price) {
        // 락 조회가 이 트랜잭션의 첫 DB 작업이어야 한다. 먼저 일반 조회를 하면 옛날 값을 볼 수 있다.
        Auction auction = lock(auctionId);
        Member bidder = memberRepository.getReferenceById(bidderId);

        // 락을 기다리는 사이 마감이 지났을 수 있으므로 시각은 락을 얻은 뒤에 읽는다.
        int bidSeq = auction.placeBid(bidder, price, LocalDateTime.now(clock));

        // 경매 UPDATE를 먼저 보낸 뒤 입찰을 INSERT한다.
        // 이 방식은 이미 행을 잠갔지만, 락 없이 시작하는 방식은 순서가 반대면 FK 공유 락 때문에 교착될 수 있어 모두 같은 순서로 맞춘다.
        auctionRepository.flush();
        bidRepository.save(new Bid(auction, bidder, price, bidSeq));
        publishChanged(auctionId);

        return new BidCreateResponseDto(bidSeq, price);
    }

    @Override
    @Transactional
    public boolean open(Long auctionId) {
        boolean opened = lock(auctionId).open(LocalDateTime.now(clock));
        if (opened) {
            publishChanged(auctionId);
        }
        return opened;
    }

    // 진행 중이던 입찰이 끝나야 락을 얻으므로 그 결과까지 반영해 확정하고, 뒤에 온 입찰은 바뀐 상태를 보고 거절된다.
    @Override
    @Transactional
    public boolean close(Long auctionId) {
        boolean closed = lock(auctionId).close(LocalDateTime.now(clock));
        if (closed) {
            publishChanged(auctionId);
        }
        return closed;
    }

    @Override
    @Transactional
    public void cancel(Long auctionId) {
        lock(auctionId).cancel(LocalDateTime.now(clock));
        publishChanged(auctionId);
    }

    // 트랜잭션 안에서 발행하지만 실제 전송은 커밋된 뒤 다른 스레드에서 일어난다.
    private void publishChanged(Long auctionId) {
        eventPublisher.publishEvent(new AuctionChangedEvent(auctionId));
    }

    private Auction lock(Long auctionId) {
        return auctionRepository.findByIdForUpdate(auctionId)
                .orElseThrow(() -> new BusinessException(ErrorCode.AUCTION_NOT_FOUND));
    }
}
