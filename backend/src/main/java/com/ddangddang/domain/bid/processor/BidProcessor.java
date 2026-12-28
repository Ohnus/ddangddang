package com.ddangddang.domain.bid.processor;

import com.ddangddang.domain.bid.dto.response.BidCreateResponseDto;

/* ===============================
 *  경매의 상태와 현재가를 바꾸는 유일한 통로. bid.strategy 설정값으로 구현체를 하나 고른다.
 *  입찰과 마감이 서로 다른 경로를 쓰면 낙찰 확정 뒤에 입찰이 반영될 수 있으므로 모두 여기를 거친다.
 *  어떤 방식이든 DB 커밋까지 끝난 뒤에 돌아와야 한다.
 *  상태나 현재가를 바꿨으면 트랜잭션 안에서 AuctionChangedEvent를 발행한다(실시간 화면 반영).
 *  =============================== */
public interface BidProcessor {

    // 거절할 때는 BidRejectedException을 던진다.
    BidCreateResponseDto place(Long auctionId, Long bidderId, long price);

    // 시작 시각이 된 경매를 연다. 바꿀 것이 없으면 false
    boolean open(Long auctionId);

    // 마감 시각이 지난 경매를 낙찰 또는 유찰로 확정한다. 바꿀 것이 없으면 false
    boolean close(Long auctionId);

    // 관리자 강제 중단. 이미 끝난 경매면 AUCTION_ALREADY_FINISHED
    void cancel(Long auctionId);
}
