package com.ddangddang.global.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

// 테스트에서는 꺼 두고 스케줄러를 직접 호출한다. 백그라운드 실행이 다른 테스트의 경매를 바꾸지 않게 하기 위해서다.
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "auction.scheduler.enabled", havingValue = "true", matchIfMissing = true)
public class SchedulingConfig {
}
