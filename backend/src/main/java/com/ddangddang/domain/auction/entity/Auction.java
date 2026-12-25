package com.ddangddang.domain.auction.entity;

import com.ddangddang.domain.bid.exception.BidRejectedException;
import com.ddangddang.domain.member.entity.Member;
import com.ddangddang.global.exception.BusinessException;
import com.ddangddang.global.exception.ErrorCode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.LocalDateTime;

@Entity
@Table(name = "auction")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@EntityListeners(AuditingEntityListener.class)
public class Auction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "auction_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "seller_id", nullable = false, updatable = false)
    private Member seller;

    @Column(name = "title", length = 100, nullable = false)
    private String title;

    @Column(name = "description", length = 2000, nullable = false)
    private String description;

    // 사진 파일의 저장 위치. 사진이 없으면 null
    @Column(name = "image_path")
    private String imagePath;

    @Column(name = "start_price", nullable = false)
    private long startPrice;

    @Column(name = "min_bid_unit", nullable = false)
    private long minBidUnit;

    // 첫 입찰 전에는 null
    @Column(name = "current_price")
    private Long currentPrice;

    // 첫 입찰 전에는 null. 낙찰되면 이 회원이 낙찰자다.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "highest_bidder_id")
    private Member highestBidder;

    // 마지막으로 성공한 입찰의 순번과 같다.
    @Column(name = "bid_count", nullable = false)
    private int bidCount;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 20, nullable = false)
    private AuctionStatus status;

    @Column(name = "start_at", nullable = false)
    private LocalDateTime startAt;

    @Column(name = "end_at", nullable = false)
    private LocalDateTime endAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @Builder
    public Auction(Member seller, String title, String description, String imagePath,
                   long startPrice, long minBidUnit, LocalDateTime startAt, LocalDateTime endAt,
                   LocalDateTime now) {
        this.seller = seller;
        this.title = title;
        this.description = description;
        this.imagePath = imagePath;
        this.startPrice = startPrice;
        this.minBidUnit = minBidUnit;
        this.startAt = startAt;
        this.endAt = endAt;
        this.status = startAt.isAfter(now) ? AuctionStatus.SCHEDULED : AuctionStatus.ONGOING;
    }

    // 입찰을 반영하고 이 입찰의 순번을 돌려준다.
    public int placeBid(Member bidder, long price, LocalDateTime now) {
        validateBid(price, now);
        this.currentPrice = price;
        this.highestBidder = bidder;
        this.bidCount++;
        return bidCount;
    }

    // 입찰 성공 조건. 조건부 UPDATE와 Redis Lua는 같은 규칙을 따로 쓰므로 바꿀 때 함께 고친다.
    public void validateBid(long price, LocalDateTime now) {
        if (status == AuctionStatus.SCHEDULED || status == AuctionStatus.CANCELED) {
            throw rejectBid(ErrorCode.AUCTION_NOT_ONGOING);
        }
        if (status != AuctionStatus.ONGOING || !now.isBefore(endAt)) {
            throw rejectBid(ErrorCode.AUCTION_ENDED);
        }
        if (price < getMinBidPrice()) {
            throw rejectBid(ErrorCode.BID_PRICE_TOO_LOW);
        }
    }

    // 시작 시각이 됐으면 연다. 바꿀 것이 없으면 false
    public boolean open(LocalDateTime now) {
        if (status != AuctionStatus.SCHEDULED || now.isBefore(startAt)) {
            return false;
        }
        this.status = AuctionStatus.ONGOING;
        return true;
    }

    // 마감 시각이 지났으면 결과를 확정한다. 낙찰자는 이 순간의 최고 입찰자다. 바꿀 것이 없으면 false
    public boolean close(LocalDateTime now) {
        if (status != AuctionStatus.ONGOING || now.isBefore(endAt)) {
            return false;
        }
        this.status = bidCount > 0 ? AuctionStatus.SOLD : AuctionStatus.UNSOLD;
        return true;
    }

    // 관리자 중단. 아직 확정 전이어도 마감 시각이 지났으면 이미 결과가 정해진 경매이므로 중단할 수 없다.
    public void cancel(LocalDateTime now) {
        boolean cancelable = status == AuctionStatus.SCHEDULED || status == AuctionStatus.ONGOING;
        if (!cancelable || !now.isBefore(endAt)) {
            throw new BusinessException(ErrorCode.AUCTION_ALREADY_FINISHED);
        }
        this.status = AuctionStatus.CANCELED;
    }

    // 지금 입찰할 수 있는 최소 금액
    public long getMinBidPrice() {
        return currentPrice == null ? startPrice : currentPrice + minBidUnit;
    }

    private BidRejectedException rejectBid(ErrorCode errorCode) {
        return new BidRejectedException(errorCode, currentPrice, getMinBidPrice());
    }
}
