package com.ddangddang.domain.bid.controller;

import com.ddangddang.domain.bid.dto.request.BidCreateRequestDto;
import com.ddangddang.domain.bid.dto.response.BidCreateResponseDto;
import com.ddangddang.domain.bid.service.BidService;
import com.ddangddang.global.auth.custom.CustomUserPrincipal;
import com.ddangddang.global.response.ResultCode;
import com.ddangddang.global.response.ResultResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Bid", description = "입찰 도메인 API")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/auctions/{auctionId}/bids")
public class BidController {

    private final BidService bidService;

    @Operation(summary = "입찰", description = "구매자만 가능합니다. 거절되면 409와 함께 detail에 현재가와 최소 입찰 금액을 돌려줍니다.")
    @SecurityRequirement(name = "JWT")
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping
    public ResultResponse<BidCreateResponseDto> createApi(
            @AuthenticationPrincipal CustomUserPrincipal principal,
            @PathVariable Long auctionId,
            @Valid @RequestBody BidCreateRequestDto request) {
        return ResultResponse.of(ResultCode.BID_CREATE_SUCCESS,
                bidService.place(auctionId, principal.getUserId(), request.price()));
    }
}
