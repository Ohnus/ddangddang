package com.ddangddang.domain.bid.exception;

import com.ddangddang.global.exception.BusinessException;
import com.ddangddang.global.exception.ErrorCode;
import io.swagger.v3.oas.annotations.media.Schema;

// 규칙에 맞지 않아 거절한 입찰. 화면이 바로 고칠 수 있도록 판단에 쓴 최신 가격을 함께 돌려준다.
public class BidRejectedException extends BusinessException {

    private final Detail detail;

    public BidRejectedException(ErrorCode errorCode, Long currentPrice, long minBidPrice) {
        super(errorCode);
        this.detail = new Detail(currentPrice, minBidPrice);
    }

    @Override
    public Detail getDetail() {
        return detail;
    }

    public record Detail(
            @Schema(description = "현재가. 입찰이 없으면 null")
            Long currentPrice,
            @Schema(description = "지금 입찰할 수 있는 최소 금액")
            long minBidPrice
    ) {
    }
}
