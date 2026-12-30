package com.ddangddang.domain.auction;

import com.ddangddang.domain.auction.controller.AuctionController;
import com.ddangddang.domain.auction.entity.Auction;
import com.ddangddang.domain.auction.repository.AuctionRepository;
import com.ddangddang.domain.auction.service.AuctionService;
import com.ddangddang.domain.auction.stream.AuctionStreamService;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.context.LifecycleAutoConfiguration;
import org.springframework.boot.autoconfigure.http.HttpMessageConvertersAutoConfiguration;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.autoconfigure.web.servlet.DispatcherServletAutoConfiguration;
import org.springframework.boot.autoconfigure.web.servlet.ServletWebServerFactoryAutoConfiguration;
import org.springframework.boot.autoconfigure.web.servlet.WebMvcAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

/**
 * 종료 순서는 MockMvc로 재현되지 않아 진짜 톰캣을 띄운다. DB는 필요 없으므로 웹에 필요한 설정만 읽는다.
 */
class AuctionStreamShutdownTest {

    // 스프링이 진행 중인 요청을 기다려 주는 시간. 연결을 먼저 닫지 않으면 종료에 이만큼 걸린다.
    private static final Duration GRACE_PERIOD = Duration.ofSeconds(5);

    @Test
    @DisplayName("경매를 보는 화면이 있어도 서버는 기다리지 않고 바로 종료된다.")
    void closesStreamsBeforeWaitingForRequests() throws Exception {
        ConfigurableApplicationContext app = new SpringApplicationBuilder(WebOnlyApp.class)
                .run("--server.port=0", "--spring.lifecycle.timeout-per-shutdown-phase=" + GRACE_PERIOD);
        try (BufferedReader stream = openStream(app.getEnvironment().getProperty("local.server.port"))) {
            assertThat(stream.readLine()).isEqualTo("event:auction");

            Instant start = Instant.now();
            app.close();

            assertThat(Duration.between(start, Instant.now())).isLessThan(GRACE_PERIOD);
            assertThat(stream.lines()).isNotEmpty(); // 끝까지 읽힌다 = 연결이 정상적으로 닫혔다.
        } finally {
            app.close();
        }
    }

    private BufferedReader openStream(String port) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(
                URI.create("http://localhost:" + port + "/api/v1/auctions/1/stream")).build();
        return new BufferedReader(new InputStreamReader(
                HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofInputStream()).body()));
    }

    @ImportAutoConfiguration({
            LifecycleAutoConfiguration.class,
            ServletWebServerFactoryAutoConfiguration.class,
            DispatcherServletAutoConfiguration.class,
            WebMvcAutoConfiguration.class,
            HttpMessageConvertersAutoConfiguration.class,
            JacksonAutoConfiguration.class
    })
    @Import({AuctionController.class, AuctionStreamService.class})
    static class WebOnlyApp {

        @Bean
        AuctionRepository auctionRepository() {
            LocalDateTime now = LocalDateTime.now();
            Auction auction = Auction.builder()
                    .title("물건").startPrice(10_000).minBidUnit(1_000)
                    .startAt(now).endAt(now.plusHours(1)).now(now)
                    .build();
            AuctionRepository auctionRepository = mock(AuctionRepository.class);
            given(auctionRepository.findDetailById(any())).willReturn(Optional.of(auction));
            return auctionRepository;
        }

        @Bean
        AuctionService auctionService() {
            return mock(AuctionService.class);
        }

        @Bean
        Clock clock() {
            return Clock.systemDefaultZone();
        }

        @Bean
        MeterRegistry meterRegistry() {
            return new SimpleMeterRegistry();
        }
    }
}
