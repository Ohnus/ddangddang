package com.ddangddang.domain.auction.entity;

public enum AuctionStatus {
    SCHEDULED, // 시작 전
    ONGOING,   // 진행 중
    SOLD,      // 낙찰
    UNSOLD,    // 유찰
    CANCELED;  // 관리자 중단

    // 더 이상 바뀌지 않는 상태인지
    public boolean isFinished() {
        return this == SOLD || this == UNSOLD || this == CANCELED;
    }
}
