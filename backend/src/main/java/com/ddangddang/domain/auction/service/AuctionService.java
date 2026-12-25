package com.ddangddang.domain.auction.service;

import com.ddangddang.domain.auction.dto.request.AuctionCreateRequestDto;
import com.ddangddang.domain.auction.dto.request.AuctionListRequestDto;
import com.ddangddang.domain.auction.dto.response.AuctionCreateResponseDto;
import com.ddangddang.domain.auction.dto.response.AuctionDetailResponseDto;
import com.ddangddang.domain.auction.dto.response.AuctionListResponseDto;
import com.ddangddang.domain.auction.entity.Auction;
import com.ddangddang.domain.auction.repository.AuctionRepository;
import com.ddangddang.domain.bid.processor.BidProcessor;
import com.ddangddang.domain.member.repository.MemberRepository;
import com.ddangddang.global.exception.BusinessException;
import com.ddangddang.global.exception.ErrorCode;
import com.ddangddang.global.image.ImageStorage;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.Clock;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class AuctionService {

    private final AuctionRepository auctionRepository;
    private final MemberRepository memberRepository;
    private final BidProcessor bidProcessor;
    private final ImageStorage imageStorage;
    private final Clock clock;

    // 파일을 저장하는 동안 DB 커넥션을 붙잡지 않도록 트랜잭션은 save()에만 둔다.
    public AuctionCreateResponseDto create(Long sellerId, AuctionCreateRequestDto request, MultipartFile image) {
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDateTime startAt = request.startAt() == null ? now : request.startAt();
        if (startAt.isBefore(now) || !startAt.isBefore(request.endAt())) {
            throw new BusinessException(ErrorCode.INVALID_AUCTION_PERIOD);
        }

        String imagePath = image == null || image.isEmpty() ? null : imageStorage.store(image);
        try {
            Auction auction = auctionRepository.save(Auction.builder()
                    .seller(memberRepository.getReferenceById(sellerId))
                    .title(request.title())
                    .description(request.description())
                    .imagePath(imagePath)
                    .startPrice(request.startPrice())
                    .minBidUnit(request.minBidUnit())
                    .startAt(startAt)
                    .endAt(request.endAt())
                    .now(now)
                    .build());
            return new AuctionCreateResponseDto(auction.getId());
        } catch (RuntimeException e) {
            if (imagePath != null) {
                imageStorage.delete(imagePath);
            }
            throw e;
        }
    }

    // 입찰과 겹쳐도 결과가 어긋나지 않도록 입찰과 같은 경로로 처리한다.
    public void cancel(Long auctionId) {
        bidProcessor.cancel(auctionId);
    }

    @Transactional(readOnly = true)
    public AuctionListResponseDto getList(AuctionListRequestDto request) {
        return AuctionListResponseDto.from(
                auctionRepository.findByStatusIn(request.filter().getStatuses(), request.toPageable()));
    }

    @Transactional(readOnly = true)
    public AuctionDetailResponseDto getDetail(Long auctionId) {
        return auctionRepository.findWithSellerById(auctionId)
                .map(AuctionDetailResponseDto::from)
                .orElseThrow(() -> new BusinessException(ErrorCode.AUCTION_NOT_FOUND));
    }
}
