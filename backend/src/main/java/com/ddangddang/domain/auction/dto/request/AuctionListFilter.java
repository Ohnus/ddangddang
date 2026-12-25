package com.ddangddang.domain.auction.dto.request;

import com.ddangddang.domain.auction.entity.AuctionStatus;
import lombok.Getter;
import org.springframework.data.domain.Sort;

import java.util.Set;

@Getter
public enum AuctionListFilter {

    // 곧 마감되는 순
    ONGOING(Set.of(AuctionStatus.ONGOING), Sort.by("endAt", "id")),
    // 곧 시작하는 순
    SCHEDULED(Set.of(AuctionStatus.SCHEDULED), Sort.by("startAt", "id")),
    // 최근에 끝난 순
    ENDED(Set.of(AuctionStatus.SOLD, AuctionStatus.UNSOLD, AuctionStatus.CANCELED),
            Sort.by("endAt", "id").descending());

    private final Set<AuctionStatus> statuses;
    private final Sort sort;

    AuctionListFilter(Set<AuctionStatus> statuses, Sort sort) {
        this.statuses = statuses;
        this.sort = sort;
    }
}
