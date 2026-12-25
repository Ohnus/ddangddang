package com.ddangddang.domain.auction.repository;

import com.ddangddang.domain.auction.entity.Auction;
import com.ddangddang.domain.auction.entity.AuctionStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.Optional;

public interface AuctionRepository extends JpaRepository<Auction, Long> {

    // 전체 개수를 세는 쿼리가 나가지 않도록 Page 대신 Slice를 쓴다.
    Slice<Auction> findByStatusIn(Collection<AuctionStatus> statuses, Pageable pageable);

    @EntityGraph(attributePaths = "seller")
    Optional<Auction> findWithSellerById(Long id);
}
