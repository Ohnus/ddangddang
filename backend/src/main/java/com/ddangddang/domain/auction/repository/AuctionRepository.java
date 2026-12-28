package com.ddangddang.domain.auction.repository;

import com.ddangddang.domain.auction.entity.Auction;
import com.ddangddang.domain.auction.entity.AuctionStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface AuctionRepository extends JpaRepository<Auction, Long> {

    // 전체 개수를 세는 쿼리가 나가지 않도록 Page 대신 Slice를 쓴다.
    Slice<Auction> findByStatusIn(Collection<AuctionStatus> statuses, Pageable pageable);

    // 판매자와 최고 입찰자까지 한 번에 읽는다.
    @EntityGraph(attributePaths = {"seller", "highestBidder"})
    Optional<Auction> findDetailById(Long id);

    @Query("SELECT a.id FROM Auction a WHERE a.status = com.ddangddang.domain.auction.entity.AuctionStatus.SCHEDULED AND a.startAt <= :now ORDER BY a.startAt")
    List<Long> findIdsToOpen(@Param("now") LocalDateTime now);

    @Query("SELECT a.id FROM Auction a WHERE a.status = com.ddangddang.domain.auction.entity.AuctionStatus.ONGOING AND a.endAt <= :now ORDER BY a.endAt")
    List<Long> findIdsToClose(@Param("now") LocalDateTime now);

    // 경매 행을 잠그고 최신 값을 읽는다. 같은 트랜잭션에서 이 경매를 먼저 조회했다면 옛날 값이 나올 수 있다.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Auction a WHERE a.id = :id")
    Optional<Auction> findByIdForUpdate(@Param("id") Long id);
}
