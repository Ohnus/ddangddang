package com.ddangddang.global.auth.jwt.service;

import com.ddangddang.global.auth.jwt.dto.AccessTokenResponseDto;
import com.ddangddang.global.auth.jwt.repository.RefreshTokenRepository;
import com.ddangddang.global.auth.jwt.util.JwtTokenType;
import com.ddangddang.global.auth.jwt.util.JwtUtil;
import com.ddangddang.global.exception.BusinessException;
import com.ddangddang.global.exception.ErrorCode;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class JwtService {

    private final JwtUtil jwtUtil;
    private final RefreshTokenRepository refreshTokenRepository;
    @Value("${app.cookie.secure}")
    private boolean secureCookie;

    public AccessTokenResponseDto reissueTokens(HttpServletResponse response, String refreshToken) {

        try {
            // JWT 파싱 및 토큰 만료, 형식, 위조, null 등 검증
            Claims claims = jwtUtil.getClaimsFromToken(refreshToken);

            // 토큰 타입 검증
            JwtTokenType tokenType = jwtUtil.getTokenType(claims);
            if (tokenType != JwtTokenType.REFRESH) {
                throw new BusinessException(ErrorCode.INVALID_TOKEN);
            }

            // 정보 추출
            Long id = jwtUtil.getUserId(claims);
            String email = jwtUtil.getEmail(claims);
            String role = jwtUtil.getRole(claims);

            // Redis 화이트리스트 검증(id로 조회 검증 + 토큰 자체 검증)
            String savedRefreshToken = refreshTokenRepository.findByUserId(id)
                    .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_TOKEN));
            if (!savedRefreshToken.equals(refreshToken)) {
                throw new BusinessException(ErrorCode.INVALID_TOKEN);
            }

            // 새 토큰 생성
            String newAccessToken = jwtUtil.createJwt(id, email, role, JwtTokenType.ACCESS);
            String newRefreshToken = jwtUtil.createJwt(id, email, role, JwtTokenType.REFRESH);

            // 기존 Refresh Token 덮어쓰기
            refreshTokenRepository.save(id, newRefreshToken);

            // 기존 쿠키 덮어쓰기
            response.addCookie(createRefreshTokenCookie(newRefreshToken));

            // Access Token Body 응답
            return new AccessTokenResponseDto(newAccessToken);

        } catch (ExpiredJwtException e) {
            throw new BusinessException(ErrorCode.EXPIRED_REFRESH_TOKEN);
        } catch (JwtException | IllegalArgumentException e) {
            throw new BusinessException(ErrorCode.INVALID_TOKEN);
        }
    }

    // Refresh Token 쿠키 생성 (쿠키, Redis, JWT의 만료 시간은 모두 app.jwt.refresh-expiration-time을 따른다)
    public Cookie createRefreshTokenCookie(String refreshToken) {
        return createCookie("refreshToken", refreshToken, (int) (jwtUtil.getRefreshTokenExpiresIn() / 1000));
    }

    // 쿠키 생성
    public Cookie createCookie(String key, String value, int maxAge) {
        Cookie cookie = new Cookie(key, value);
        cookie.setMaxAge(maxAge); // 쿠키 TTL
        cookie.setPath("/"); // 쿠키 적용될 범위
        cookie.setHttpOnly(true); // JS로 해당 쿠키 접근 못하도록 설정
        cookie.setSecure(secureCookie); // Https일 경우 설정

        return cookie;
    }

    // 쿠키 추출
    public String getCookie(HttpServletRequest request, String name) {
        Cookie[] cookies = request.getCookies();

        if(cookies == null) {
            return null;
        }

        for(Cookie cookie : cookies) {
            if(name.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }

        return null;
    }
}
