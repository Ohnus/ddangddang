package com.ddangddang.domain.auction.stream;

import com.ddangddang.domain.auction.dto.response.AuctionStateResponseDto;
import com.ddangddang.domain.auction.repository.AuctionRepository;
import com.ddangddang.global.exception.BusinessException;
import com.ddangddang.global.exception.ErrorCode;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/* ===============================
 *  경매를 보고 있는 화면들에 바뀐 상태를 보낸다(SSE).
 *
 *  입찰 스레드는 "이 경매가 바뀌었다"는 표시만 남기고 바로 돌아간다. 실제 전송은 전용 스레드 하나가 맡는다.
 *  전송을 기다리는 동안 같은 경매가 여러 번 바뀌면 한 번으로 합치고, 보낼 때 DB에서 최신 값을 읽는다.
 *  그래서 입찰이 몰려도 전송 횟수가 입찰 수만큼 늘지 않고, 마지막 상태는 반드시 전달된다.
 *  =============================== */
@Service
@Slf4j
public class AuctionStreamService {

    private static final String EVENT_NAME = "auction";
    private static final long HEARTBEAT_SECONDS = 15;
    private static final long RETRY_SECONDS = 1;

    private final AuctionRepository auctionRepository;
    private final Clock clock;

    private final Map<Long, Set<SseEmitter>> subscribers = new ConcurrentHashMap<>();
    // 전송을 기다리는 경매. 이미 들어 있으면 다시 넣지 않는다.
    private final Set<Long> pending = ConcurrentHashMap.newKeySet();
    private final ScheduledExecutorService sender =
            Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().name("auction-stream").daemon().factory());

    public AuctionStreamService(AuctionRepository auctionRepository, Clock clock, MeterRegistry meterRegistry) {
        this.auctionRepository = auctionRepository;
        this.clock = clock;
        Gauge.builder("sse.subscribers", this, AuctionStreamService::countSubscribers)
                .description("경매를 실시간으로 보고 있는 연결 수")
                .register(meterRegistry);
        sender.scheduleWithFixedDelay(this::sendHeartbeat, HEARTBEAT_SECONDS, HEARTBEAT_SECONDS, TimeUnit.SECONDS);
    }

    // 연결하자마자 현재 상태를 한 번 보낸다. 다시 연결한 화면도 이것으로 놓친 변경을 따라잡는다.
    public SseEmitter subscribe(Long auctionId) {
        SseEmitter emitter = new SseEmitter(0L); // 시간제한 없음. 끊긴 연결은 전송할 때 알아낸다.
        emitter.onCompletion(() -> remove(auctionId, emitter));
        emitter.onError(e -> remove(auctionId, emitter));

        // 먼저 등록하고 읽는다. 순서가 반대면 그 사이에 바뀐 내용을 놓친다.
        subscribers.compute(auctionId, (id, emitters) -> {
            Set<SseEmitter> target = emitters == null ? ConcurrentHashMap.newKeySet() : emitters;
            target.add(emitter);
            return target;
        });
        try {
            send(auctionId, emitter, readState(auctionId));
        } catch (RuntimeException e) {
            remove(auctionId, emitter);
            throw e;
        }
        return emitter;
    }

    // 커밋된 뒤에만 불린다. 롤백된 입찰은 알리지 않는다.
    @TransactionalEventListener
    public void onChanged(AuctionChangedEvent event) {
        Long auctionId = event.auctionId();
        if (subscribers.containsKey(auctionId) && pending.add(auctionId)) {
            sender.execute(() -> broadcast(auctionId));
        }
    }

    public int countSubscribers() {
        return subscribers.values().stream().mapToInt(Collection::size).sum();
    }

    private void broadcast(Long auctionId) {
        // 읽기 전에 표시를 지운다. 읽는 사이에 또 바뀌면 새 전송이 잡힌다.
        pending.remove(auctionId);
        Set<SseEmitter> emitters = subscribers.get(auctionId);
        if (emitters == null) {
            return;
        }
        try {
            AuctionStateResponseDto state = readState(auctionId);
            emitters.forEach(emitter -> send(auctionId, emitter, state));
        } catch (RuntimeException e) {
            // DB 커넥션이 모자라 실패할 수 있다. 여기서 포기하면 화면이 옛날 값에 머무르므로 잠시 뒤 다시 보낸다.
            log.warn("경매 상태를 보내지 못해 다시 시도합니다: auctionId={}", auctionId, e);
            if (pending.add(auctionId)) {
                sender.schedule(() -> broadcast(auctionId), RETRY_SECONDS, TimeUnit.SECONDS);
            }
        }
    }

    private AuctionStateResponseDto readState(Long auctionId) {
        return auctionRepository.findDetailById(auctionId)
                .map(auction -> AuctionStateResponseDto.of(auction, LocalDateTime.now(clock)))
                .orElseThrow(() -> new BusinessException(ErrorCode.AUCTION_NOT_FOUND));
    }

    private void send(Long auctionId, SseEmitter emitter, AuctionStateResponseDto state) {
        send(auctionId, emitter, SseEmitter.event().name(EVENT_NAME).data(state));
        if (state.status().isFinished()) {
            emitter.complete();
            remove(auctionId, emitter);
        }
    }

    // 브라우저를 닫은 화면에 보내면 실패한다. 정상적인 일이므로 그 연결만 정리한다.
    private void send(Long auctionId, SseEmitter emitter, SseEmitter.SseEventBuilder event) {
        try {
            emitter.send(event);
        } catch (IOException | IllegalStateException e) {
            log.debug("SSE 연결 종료: auctionId={}, {}", auctionId, e.getMessage());
            remove(auctionId, emitter);
        }
    }

    // 입찰이 없는 동안에도 끊긴 연결을 찾아 정리하고, 중간 프록시가 조용한 연결을 끊지 않게 한다.
    private void sendHeartbeat() {
        try {
            subscribers.forEach((auctionId, emitters) ->
                    emitters.forEach(emitter -> send(auctionId, emitter, SseEmitter.event().comment("ping"))));
        } catch (RuntimeException e) {
            log.error("SSE 연결 확인 실패", e); // 예외가 나가면 다음 실행이 취소된다.
        }
    }

    private void remove(Long auctionId, SseEmitter emitter) {
        subscribers.computeIfPresent(auctionId, (id, emitters) -> {
            emitters.remove(emitter);
            return emitters.isEmpty() ? null : emitters;
        });
    }

    // 종료가 시작되면 연결부터 닫는다. 스프링은 진행 중인 요청이 끝나길 기다린 뒤에 @PreDestroy를 부르는데,
    // 이 연결은 스스로 끝나지 않으므로 거기서 닫으면 기다리는 시간을 다 쓴다.
    @EventListener(ContextClosedEvent.class)
    void closeStreams() {
        subscribers.values().forEach(emitters -> emitters.forEach(SseEmitter::complete));
    }

    // 종료를 기다리는 동안 성공한 입찰도 전송을 맡기므로, 전송 스레드는 요청이 모두 끝난 뒤에 멈춘다.
    @PreDestroy
    void shutdown() {
        sender.shutdownNow();
    }
}
