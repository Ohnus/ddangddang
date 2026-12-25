package com.ddangddang.domain.member;

import com.ddangddang.domain.member.entity.Member;
import com.ddangddang.domain.member.entity.MemberRoleType;
import com.ddangddang.domain.member.repository.MemberRepository;
import com.ddangddang.support.IntegrationTest;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class MemberAuthIntegrationTest {

    private static final String PASSWORD = "password123!";
    private static final AtomicInteger SEQ = new AtomicInteger();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Nested
    @DisplayName("회원가입은")
    class Signup {

        @Test
        @DisplayName("비밀번호를 암호화해 저장하고 가입 시각을 서버 시각으로 남긴다.")
        void savesMember() throws Exception {
            String email = uniqueEmail();

            signup(email, uniqueNickname(), "SELLER").andExpect(status().isCreated());

            Member member = memberRepository.findByEmailAndDeletedAtIsNull(email).orElseThrow();
            assertThat(member.getRole()).isEqualTo(MemberRoleType.SELLER);
            assertThat(passwordEncoder.matches(PASSWORD, member.getPassword())).isTrue();
            assertThat(member.getCreatedAt()).isCloseTo(LocalDateTime.now(), within(1, ChronoUnit.MINUTES));
        }

        @Test
        @DisplayName("관리자 역할이나 없는 역할이면 400을 응답한다.")
        void rejectsInvalidRole() throws Exception {
            signup(uniqueEmail(), uniqueNickname(), "ADMIN").andExpect(status().isBadRequest());
            signup(uniqueEmail(), uniqueNickname(), "HOST").andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("입력값이 잘못되면 어떤 필드가 문제인지 함께 응답한다.")
        void returnsFieldErrors() throws Exception {
            signup("not-email", uniqueNickname(), "BUYER")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].field").value("email"));
        }

        @Test
        @DisplayName("같은 이메일로 동시에 요청해도 한 명만 가입되고 나머지는 409를 받는다.")
        void allowsOnlyOneConcurrentSignup() throws Exception {
            int requests = 10;
            String email = uniqueEmail();
            CountDownLatch start = new CountDownLatch(1);

            try (ExecutorService executor = Executors.newFixedThreadPool(requests)) {
                List<Future<Integer>> futures = IntStream.range(0, requests)
                        .mapToObj(i -> executor.submit((Callable<Integer>) () -> {
                            start.await();
                            return signup(email, uniqueNickname(), "BUYER").andReturn().getResponse().getStatus();
                        }))
                        .toList();
                start.countDown();

                List<Integer> statuses = new ArrayList<>();
                for (Future<Integer> future : futures) {
                    statuses.add(future.get());
                }
                assertThat(statuses).containsOnly(201, 409);
                assertThat(statuses).containsOnlyOnce(201);
            }
        }
    }

    @Nested
    @DisplayName("로그인은")
    class Login {

        @Test
        @DisplayName("발급한 Access Token으로 내 정보를 조회할 수 있다.")
        void issuesUsableToken() throws Exception {
            String email = uniqueEmail();
            signup(email, uniqueNickname(), "BUYER");

            MvcResult result = login(email, PASSWORD)
                    .andExpect(status().isOk())
                    .andExpect(cookie().httpOnly("refreshToken", true))
                    .andReturn();

            mockMvc.perform(get("/api/v1/members/me").header("Authorization", bearer(result)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.email").value(email))
                    .andExpect(jsonPath("$.data.role").value("BUYER"));
        }

        @Test
        @DisplayName("비밀번호가 틀리면 401을 응답한다.")
        void rejectsWrongPassword() throws Exception {
            String email = uniqueEmail();
            signup(email, uniqueNickname(), "BUYER");

            login(email, "wrong-password").andExpect(status().isUnauthorized());
        }
    }

    @Nested
    @DisplayName("토큰 재발급은")
    class Reissue {

        @Test
        @DisplayName("새 토큰을 주고, 이미 사용한 Refresh Token은 거부한다.")
        void rotatesRefreshToken() throws Exception {
            Cookie oldToken = loginAsNewMember("BUYER").getResponse().getCookie("refreshToken");

            MvcResult reissued = mockMvc.perform(post("/api/v1/auth/reissue").cookie(oldToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                    .andReturn();

            mockMvc.perform(post("/api/v1/auth/reissue").cookie(oldToken))
                    .andExpect(status().isUnauthorized());
            mockMvc.perform(post("/api/v1/auth/reissue").cookie(reissued.getResponse().getCookie("refreshToken")))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("로그아웃한 뒤에는 거부된다.")
        void rejectsAfterLogout() throws Exception {
            Cookie refreshToken = loginAsNewMember("BUYER").getResponse().getCookie("refreshToken");

            mockMvc.perform(post("/api/v1/auth/logout").cookie(refreshToken))
                    .andExpect(status().isOk())
                    .andExpect(cookie().maxAge("refreshToken", 0));

            mockMvc.perform(post("/api/v1/auth/reissue").cookie(refreshToken))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("쿠키가 없으면 401을 응답한다.")
        void rejectsWithoutCookie() throws Exception {
            mockMvc.perform(post("/api/v1/auth/reissue")).andExpect(status().isUnauthorized());
        }
    }

    // 경매 API가 아직 없으므로 인가를 통과한 요청은 404가 된다. 경매를 구현하면 그쪽 테스트로 옮긴다.
    @Nested
    @DisplayName("인가 규칙은")
    class Authorization {

        @Test
        @DisplayName("토큰이 없거나 잘못되면 401을 응답한다.")
        void requiresToken() throws Exception {
            mockMvc.perform(get("/api/v1/members/me")).andExpect(status().isUnauthorized());
            mockMvc.perform(get("/api/v1/members/me").header("Authorization", "Bearer broken"))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("경매 등록은 판매자, 입찰은 구매자만 통과시키고 강제 중단은 둘 다 막는다.")
        void separatesRoles() throws Exception {
            String seller = bearer(loginAsNewMember("SELLER"));
            String buyer = bearer(loginAsNewMember("BUYER"));

            assertThat(postStatus("/api/v1/auctions", seller)).isEqualTo(404);
            assertThat(postStatus("/api/v1/auctions", buyer)).isEqualTo(403);
            assertThat(postStatus("/api/v1/auctions/1/bids", buyer)).isEqualTo(404);
            assertThat(postStatus("/api/v1/auctions/1/bids", seller)).isEqualTo(403);
            assertThat(postStatus("/api/v1/auctions/1/cancel", seller)).isEqualTo(403);
            assertThat(postStatus("/api/v1/auctions/1/cancel", buyer)).isEqualTo(403);
        }

        @Test
        @DisplayName("경매 조회는 로그인 없이 통과시킨다.")
        void allowsPublicAuctionRead() throws Exception {
            mockMvc.perform(get("/api/v1/auctions/1")).andExpect(status().isNotFound());
        }
    }

    private ResultActions signup(String email, String nickname, String role) throws Exception {
        return postJson("/api/v1/members/signup",
                Map.of("email", email, "password", PASSWORD, "nickname", nickname, "role", role));
    }

    private ResultActions login(String email, String password) throws Exception {
        return postJson("/api/v1/auth/login", Map.of("email", email, "password", password));
    }

    private MvcResult loginAsNewMember(String role) throws Exception {
        String email = uniqueEmail();
        signup(email, uniqueNickname(), role).andExpect(status().isCreated());
        return login(email, PASSWORD).andExpect(status().isOk()).andReturn();
    }

    private ResultActions postJson(String url, Map<String, String> body) throws Exception {
        return mockMvc.perform(post(url)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)));
    }

    private int postStatus(String url, String authorization) throws Exception {
        return mockMvc.perform(post(url).header("Authorization", authorization))
                .andReturn().getResponse().getStatus();
    }

    private String bearer(MvcResult loginResult) throws Exception {
        String body = loginResult.getResponse().getContentAsString();
        return "Bearer " + JsonPath.<String>read(body, "$.data.accessToken");
    }

    private String uniqueEmail() {
        return "user" + SEQ.incrementAndGet() + "@example.com";
    }

    private String uniqueNickname() {
        return "nick" + SEQ.incrementAndGet();
    }
}
