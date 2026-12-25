package com.ddangddang.domain.auction;

import com.ddangddang.domain.auction.entity.Auction;
import com.ddangddang.domain.auction.repository.AuctionRepository;
import com.ddangddang.domain.member.entity.Member;
import com.ddangddang.domain.member.entity.MemberRoleType;
import com.ddangddang.domain.member.repository.MemberRepository;
import com.ddangddang.global.auth.jwt.util.JwtTokenType;
import com.ddangddang.global.auth.jwt.util.JwtUtil;
import com.ddangddang.support.IntegrationTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class AuctionApiIntegrationTest {

    private static final AtomicInteger SEQ = new AtomicInteger();
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 0, 0, 0, 13, 1, 2, 3};

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AuctionRepository auctionRepository;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private JwtUtil jwtUtil;

    @Value("${app.image.directory}")
    private Path imageDirectory;

    @Nested
    @DisplayName("경매 등록은")
    class Create {

        @Test
        @DisplayName("시작 시각을 비우면 바로 진행 중이 되고, 사진과 함께 조회된다.")
        void startsImmediately() throws Exception {
            Member seller = saveMember(MemberRoleType.SELLER);

            long id = createdId(create(seller, form(), png()).andExpect(status().isCreated()));

            String body = mockMvc.perform(get("/api/v1/auctions/" + id))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.status").value("ONGOING"))
                    .andExpect(jsonPath("$.data.sellerNickname").value(seller.getNickname()))
                    .andExpect(jsonPath("$.data.currentPrice").isEmpty())
                    .andExpect(jsonPath("$.data.bidCount").value(0))
                    .andReturn().getResponse().getContentAsString();

            mockMvc.perform(get(JsonPath.<String>read(body, "$.data.imageUrl")))
                    .andExpect(status().isOk())
                    .andExpect(content().contentType(MediaType.IMAGE_PNG))
                    .andExpect(content().bytes(PNG))
                    .andExpect(header().string("Cache-Control", containsString("immutable")));
        }

        @Test
        @DisplayName("시작 시각이 미래면 시작 전 상태로 저장되고, 사진은 없어도 된다.")
        void schedulesFutureAuction() throws Exception {
            Map<String, String> form = form();
            form.put("startAt", LocalDateTime.now().plusHours(1).toString());

            long id = createdId(create(saveMember(MemberRoleType.SELLER), form, null).andExpect(status().isCreated()));

            mockMvc.perform(get("/api/v1/auctions/" + id))
                    .andExpect(jsonPath("$.data.status").value("SCHEDULED"))
                    .andExpect(jsonPath("$.data.imageUrl").isEmpty());
        }

        @Test
        @DisplayName("판매자가 아니면 거부한다.")
        void requiresSeller() throws Exception {
            create(saveMember(MemberRoleType.BUYER), form(), null).andExpect(status().isForbidden());
            mockMvc.perform(multipart("/api/v1/auctions")).andExpect(status().isUnauthorized());
        }

        @ParameterizedTest(name = "{0} = {1}")
        @CsvSource({"startPrice, 0", "startPrice, 1000000001", "startPrice, abc", "minBidUnit, -1", "title, ''", "endAt, ''"})
        @DisplayName("입력값이 잘못되면 해당 필드를 알려준다.")
        void rejectsInvalidField(String field, String value) throws Exception {
            Map<String, String> form = form();
            form.put(field, value);

            create(saveMember(MemberRoleType.SELLER), form, null)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].field").value(field))
                    .andExpect(jsonPath("$.errors[0].reason").isNotEmpty());
        }

        @ParameterizedTest(name = "시작 {0}분 뒤, 마감 {1}분 뒤")
        @CsvSource({"-10, 60", "60, 60", "60, 30"})
        @DisplayName("이미 지난 시작 시각이나 시작보다 늦지 않은 마감 시각은 거부한다.")
        void rejectsInvalidPeriod(int startOffset, int endOffset) throws Exception {
            LocalDateTime now = LocalDateTime.now();
            Map<String, String> form = form();
            form.put("startAt", now.plusMinutes(startOffset).toString());
            form.put("endAt", now.plusMinutes(endOffset).toString());

            create(saveMember(MemberRoleType.SELLER), form, null).andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("확장자만 사진인 파일은 거부하고 디스크에 남기지 않는다.")
        void rejectsFakeImage() throws Exception {
            long before = countImages();
            MockMultipartFile fake = new MockMultipartFile(
                    "image", "photo.png", "image/png", "<script>alert(1)</script>".getBytes());

            create(saveMember(MemberRoleType.SELLER), form(), fake).andExpect(status().isBadRequest());

            assertThat(countImages()).isEqualTo(before);
        }

        @Test
        @DisplayName("DB 저장에 실패하면 이미 저장한 사진을 지운다.")
        void deletesImageWhenSaveFails() throws Exception {
            long before = countImages();
            String unknownSeller = jwtUtil.createJwt(999_999L, "ghost@example.com", "ROLE_SELLER", JwtTokenType.ACCESS);

            create("Bearer " + unknownSeller, form(), png()).andExpect(status().isInternalServerError());

            assertThat(countImages()).isEqualTo(before);
        }

        @Test
        @DisplayName("JSON으로 보내면 415를 응답한다.")
        void rejectsJson() throws Exception {
            mockMvc.perform(post("/api/v1/auctions")
                            .header("Authorization", bearer(saveMember(MemberRoleType.SELLER)))
                            .contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isUnsupportedMediaType());
        }
    }

    @Nested
    @DisplayName("경매 조회는")
    class Read {

        @Test
        @DisplayName("진행 중인 경매를 곧 마감되는 순으로 나눠서 돌려준다.")
        void listsOngoingByEndAt() throws Exception {
            // 다른 테스트가 남긴 경매보다 항상 앞에 오도록 아주 이른 시각을 쓴다.
            Member seller = saveMember(MemberRoleType.SELLER);
            LocalDateTime now = LocalDateTime.of(2000, 1, 1, 0, 0);
            Long second = saveAuction(seller, now, now.plusMinutes(2));
            Long first = saveAuction(seller, now, now.plusMinutes(1));
            Long scheduled = saveAuction(seller, now.plusSeconds(30), now.plusMinutes(1));

            String body = mockMvc.perform(get("/api/v1/auctions").param("size", "2"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.auctions[0].id").value(first))
                    .andExpect(jsonPath("$.data.auctions[1].id").value(second))
                    .andReturn().getResponse().getContentAsString();
            assertThat(JsonPath.<List<Integer>>read(body, "$.data.auctions[*].id")).hasSize(2);

            mockMvc.perform(get("/api/v1/auctions").param("filter", "SCHEDULED").param("size", "1"))
                    .andExpect(jsonPath("$.data.auctions[0].id").value(scheduled))
                    .andExpect(jsonPath("$.data.hasNext").isBoolean());
        }

        @Test
        @DisplayName("없는 경매는 404, 잘못된 조건은 400을 응답한다.")
        void rejectsInvalidRequest() throws Exception {
            mockMvc.perform(get("/api/v1/auctions/999999")).andExpect(status().isNotFound());
            mockMvc.perform(get("/api/v1/auctions/abc")).andExpect(status().isBadRequest());
            mockMvc.perform(get("/api/v1/auctions").param("size", "51")).andExpect(status().isBadRequest());
            mockMvc.perform(get("/api/v1/auctions").param("filter", "NOPE")).andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("사진 폴더 밖의 파일은 읽을 수 없다.")
        void blocksPathTraversal() throws Exception {
            assertThat(mockMvc.perform(get("/images/../../build.gradle")).andReturn().getResponse().getStatus())
                    .isIn(400, 401, 404);
            mockMvc.perform(get("/images/none.png")).andExpect(status().isNotFound());
        }
    }

    private Map<String, String> form() {
        return new HashMap<>(Map.of(
                "title", "빈티지 카메라",
                "description", "정상 작동합니다.",
                "startPrice", "10000",
                "minBidUnit", "1000",
                "endAt", LocalDateTime.now().plusDays(1).toString()));
    }

    private MockMultipartFile png() {
        return new MockMultipartFile("image", "photo.png", "image/png", PNG);
    }

    private ResultActions create(Member member, Map<String, String> form, MockMultipartFile image) throws Exception {
        return create(bearer(member), form, image);
    }

    private ResultActions create(String authorization, Map<String, String> form, MockMultipartFile image) throws Exception {
        MockMultipartHttpServletRequestBuilder request = multipart("/api/v1/auctions");
        if (image != null) {
            request.file(image);
        }
        form.forEach(request::param);
        return mockMvc.perform(request.header("Authorization", authorization));
    }

    private long createdId(ResultActions result) throws Exception {
        return JsonPath.<Integer>read(result.andReturn().getResponse().getContentAsString(), "$.data.id");
    }

    private Long saveAuction(Member seller, LocalDateTime startAt, LocalDateTime endAt) {
        return auctionRepository.save(Auction.builder()
                .seller(seller).title("물건").description("설명").startPrice(1_000).minBidUnit(100)
                .startAt(startAt).endAt(endAt).now(LocalDateTime.of(2000, 1, 1, 0, 0))
                .build()).getId();
    }

    private Member saveMember(MemberRoleType role) {
        int seq = SEQ.incrementAndGet();
        return memberRepository.save(Member.builder()
                .email("auction" + seq + "@example.com")
                .password("encoded")
                .nickname("auc" + seq)
                .role(role)
                .build());
    }

    private String bearer(Member member) {
        return "Bearer " + jwtUtil.createJwt(
                member.getId(), member.getEmail(), "ROLE_" + member.getRole(), JwtTokenType.ACCESS);
    }

    private long countImages() throws IOException {
        try (Stream<Path> files = Files.list(imageDirectory)) {
            return files.count();
        }
    }
}
