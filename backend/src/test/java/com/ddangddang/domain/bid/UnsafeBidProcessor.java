package com.ddangddang.domain.bid;

import com.ddangddang.domain.auction.entity.Auction;
import com.ddangddang.domain.auction.repository.AuctionRepository;
import com.ddangddang.domain.bid.dto.response.BidCreateResponseDto;
import com.ddangddang.domain.bid.processor.BidProcessor;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;

/* ===============================
 *  동시성 처리가 없는 버전. 문제를 재현하는 테스트에서만 쓴다.
 *  "읽기 → 비교 → 갱신" 사이에 다른 입찰이 끼어드는 것을 막지 않는다.
 *  엔티티로 저장하면 @Version이 충돌을 막아 주므로 SQL로 직접 갱신한다.
 *  =============================== */
@RequiredArgsConstructor
class UnsafeBidProcessor implements BidProcessor {

    private final AuctionRepository auctionRepository;
    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;
    // 비교를 끝내고 갱신하기 직전에 실행된다. 끼어드는 시점을 테스트가 정할 수 있게 한다.
    private final Runnable beforeUpdate;

    @Override
    public BidCreateResponseDto place(Long auctionId, Long bidderId, long price) {
        return transactionTemplate.execute(status -> {
            Auction auction = auctionRepository.findById(auctionId).orElseThrow();
            auction.validateBid(price, LocalDateTime.now());

            beforeUpdate.run();

            jdbcTemplate.update("""
                    UPDATE auction
                    SET current_price = ?, highest_bidder_id = ?, bid_count = bid_count + 1
                    WHERE auction_id = ?""", price, bidderId, auctionId);
            int bidSeq = jdbcTemplate.queryForObject(
                    "SELECT bid_count FROM auction WHERE auction_id = ?", Integer.class, auctionId);
            jdbcTemplate.update("""
                    INSERT INTO bid (auction_id, bidder_id, price, bid_seq, created_at)
                    VALUES (?, ?, ?, ?, SYSDATE(6))""", auctionId, bidderId, price, bidSeq);
            return new BidCreateResponseDto(bidSeq, price);
        });
    }

    @Override
    public boolean close(Long auctionId) {
        return jdbcTemplate.update("""
                UPDATE auction SET status = IF(bid_count > 0, 'SOLD', 'UNSOLD')
                WHERE auction_id = ? AND status = 'ONGOING' AND end_at <= SYSDATE(6)""", auctionId) == 1;
    }

    @Override
    public boolean open(Long auctionId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void cancel(Long auctionId) {
        throw new UnsupportedOperationException();
    }
}
