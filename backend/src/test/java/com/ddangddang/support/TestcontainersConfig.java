package com.ddangddang.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;

import java.util.Map;

// 이미지 태그와 MySQL 옵션은 infra/docker-compose.yml과 같게 유지한다.
// 데이터 폴더만 메모리(tmpfs)에 두어 기동 시간을 줄인다. 락과 격리 수준 동작은 같다.
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfig {

    @Bean
    @ServiceConnection
    MySQLContainer<?> mysqlContainer() {
        return new MySQLContainer<>("mysql:8.4")
                .withCommand("--default-time-zone=+09:00")
                .withTmpFs(Map.of("/var/lib/mysql", "rw"));
    }

    @Bean
    @ServiceConnection(name = "redis")
    GenericContainer<?> redisContainer() {
        return new GenericContainer<>("redis:7.2").withExposedPorts(6379);
    }
}
