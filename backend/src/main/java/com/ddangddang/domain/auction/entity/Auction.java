package com.ddangddang.domain.auction.entity;

import com.ddangddang.domain.member.entity.Member;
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
}
