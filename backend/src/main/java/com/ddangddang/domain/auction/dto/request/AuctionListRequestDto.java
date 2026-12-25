package com.ddangddang.domain.auction.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

public record AuctionListRequestDto(

        @Schema(description = "ONGOING: 진행 중, SCHEDULED: 시작 전, ENDED: 종료", defaultValue = "ONGOING")
        AuctionListFilter filter,

        @Schema(description = "페이지 번호 (0부터)", defaultValue = "0")
        @PositiveOrZero(message = "페이지 번호는 0 이상이어야 합니다.")
        Integer page,

        @Schema(description = "한 페이지의 개수 (최대 50)", defaultValue = "20")
        @Positive(message = "페이지 크기는 1 이상이어야 합니다.")
        @Max(value = 50, message = "페이지 크기는 50을 초과할 수 없습니다.")
        Integer size
) {
    public AuctionListRequestDto {
        filter = filter == null ? AuctionListFilter.ONGOING : filter;
        page = page == null ? 0 : page;
        size = size == null ? 20 : size;
    }

    public Pageable toPageable() {
        return PageRequest.of(page, size, filter.getSort());
    }
}
