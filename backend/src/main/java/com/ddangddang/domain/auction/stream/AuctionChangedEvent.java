package com.ddangddang.domain.auction.stream;

// 경매의 상태나 현재가가 바뀌었다는 신호. 값은 담지 않고, 보내는 쪽이 커밋된 최신 값을 다시 읽는다.
public record AuctionChangedEvent(Long auctionId) {
}
