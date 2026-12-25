package com.ddangddang.global.auth.jwt.repository;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.util.Optional;

/* ===============================
*  JWT Refresh Token 관리 구현체
*  Key = refresh:user:userId
*  Duration = app.jwt.refresh-expiration-time
*  =============================== */
@Repository
public class RedisRefreshTokenRepository implements RefreshTokenRepository {

    private final StringRedisTemplate redisTemplate;
    private final Duration ttl;

    public RedisRefreshTokenRepository(StringRedisTemplate redisTemplate,
                                       @Value("${app.jwt.refresh-expiration-time}") long refreshTokenExpiresIn) {
        this.redisTemplate = redisTemplate;
        this.ttl = Duration.ofMillis(refreshTokenExpiresIn);
    }

    @Override
    public void save(Long userId, String refreshToken) {
        redisTemplate.opsForValue().set(
                key(userId),
                refreshToken,
                ttl
        );
    }

    @Override
    public Optional<String> findByUserId(Long userId) {
        return Optional.ofNullable(
                redisTemplate.opsForValue().get(
                        key(userId)
                )
        );
    }

    @Override
    public void deleteByUserId(Long userId) {
        redisTemplate.delete(key(userId));
    }

    private String key(Long userId) {
        return "refresh:user:" + userId;
    }
}
