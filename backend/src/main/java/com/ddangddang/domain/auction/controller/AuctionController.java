package com.ddangddang.domain.auction.controller;

import com.ddangddang.domain.auction.dto.request.AuctionCreateRequestDto;
import com.ddangddang.domain.auction.dto.request.AuctionListRequestDto;
import com.ddangddang.domain.auction.dto.response.AuctionCreateResponseDto;
import com.ddangddang.domain.auction.dto.response.AuctionDetailResponseDto;
import com.ddangddang.domain.auction.dto.response.AuctionListResponseDto;
import com.ddangddang.domain.auction.service.AuctionService;
import com.ddangddang.domain.auction.stream.AuctionStreamService;
import com.ddangddang.global.auth.custom.CustomUserPrincipal;
import com.ddangddang.global.response.ResultCode;
import com.ddangddang.global.response.ResultResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Tag(name = "Auction", description = "경매 도메인 API")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/auctions")
public class AuctionController {

    private final AuctionService auctionService;
    private final AuctionStreamService auctionStreamService;

    @Operation(summary = "경매 등록", description = "판매자만 가능합니다. 사진은 선택이며 JPG·PNG·WebP, 5MB 이하 한 장입니다.")
    @SecurityRequirement(name = "JWT")
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResultResponse<AuctionCreateResponseDto> createApi(
            @AuthenticationPrincipal CustomUserPrincipal principal,
            @Valid @ModelAttribute AuctionCreateRequestDto request,
            @RequestPart(name = "image", required = false) MultipartFile image) {
        return ResultResponse.of(ResultCode.AUCTION_CREATE_SUCCESS,
                auctionService.create(principal.getUserId(), request, image));
    }

    @Operation(summary = "경매 강제 중단", description = "관리자만 가능합니다. 이미 끝난 경매는 중단할 수 없습니다.")
    @SecurityRequirement(name = "JWT")
    @PostMapping("/{auctionId}/cancel")
    public ResultResponse<?> cancelApi(@PathVariable Long auctionId) {
        auctionService.cancel(auctionId);
        return ResultResponse.success(ResultCode.AUCTION_CANCEL_SUCCESS);
    }

    @Operation(summary = "경매 목록", description = "진행 중은 곧 마감되는 순, 시작 전은 곧 시작하는 순, 종료는 최근에 끝난 순입니다.")
    @GetMapping
    public ResultResponse<AuctionListResponseDto> listApi(@Valid @ParameterObject @ModelAttribute AuctionListRequestDto request) {
        return ResultResponse.of(ResultCode.AUCTION_LIST_SUCCESS, auctionService.getList(request));
    }

    @Operation(summary = "경매 상태 실시간 수신 (SSE)",
            description = "연결 직후와 입찰·시작·마감·중단 때마다 auction 이벤트를 보냅니다. 경매가 끝나면 연결을 닫습니다.")
    @GetMapping(value = "/{auctionId}/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<SseEmitter> streamApi(@PathVariable Long auctionId) {
        return ResponseEntity.ok()
                .header("X-Accel-Buffering", "no") // nginx가 모아 뒀다 보내지 않게 한다.
                .body(auctionStreamService.subscribe(auctionId));
    }

    @Operation(summary = "경매 상세")
    @GetMapping("/{auctionId}")
    public ResultResponse<AuctionDetailResponseDto> detailApi(@PathVariable Long auctionId) {
        return ResultResponse.of(ResultCode.AUCTION_DETAIL_SUCCESS, auctionService.getDetail(auctionId));
    }
}
