package com.ddangddang.domain.bid.processor;

import com.ddangddang.domain.bid.dto.response.BidCreateResponseDto;

/* ===============================
 *  입찰의 동시성 처리 방식. bid.strategy 설정값으로 구현체를 하나 고른다.
 *  어떤 방식이든 DB 커밋까지 끝난 뒤에 돌아와야 하고, 거절할 때는 BidRejectedException을 던진다.
 *  =============================== */
public interface BidProcessor {

    BidCreateResponseDto place(Long auctionId, Long bidderId, long price);
}
