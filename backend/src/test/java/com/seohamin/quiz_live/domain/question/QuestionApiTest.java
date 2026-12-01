package com.seohamin.quiz_live.domain.question;

import com.seohamin.quiz_live.domain.course.entity.Course;
import com.seohamin.quiz_live.domain.user.entity.Role;
import com.seohamin.quiz_live.domain.user.entity.User;
import com.seohamin.quiz_live.domain.video.entity.Video;
import com.seohamin.quiz_live.support.TestFixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 보고서 5.4절 Swagger 테스트 시나리오를 HTTP 수준에서 확인한다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@Import(TestFixtures.class)
class QuestionApiTest {

    private static final String MCQ_BODY = """
            {
              "type": "MCQ",
              "title": "스택의 특징",
              "content": "스택에 대한 설명으로 옳은 것은?",
              "timeLimitSec": 60,
              "choices": ["FIFO", "LIFO", "랜덤"],
              "answerIndex": 1
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TestFixtures fixtures;

    private User professor;
    private Video video;

    @BeforeEach
    void setUp() {
        professor = fixtures.user(Role.PROFESSOR);
        Course course = fixtures.course(professor, "ABC234");
        video = fixtures.readyVideo(course);
    }

    @Test
    void 제목이_없으면_400_INVALID_REQUEST() throws Exception {
        mockMvc.perform(post("/api/v1/videos/{videoId}/questions", video.getId())
                        .header("Authorization", fixtures.bearer(professor))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(MCQ_BODY.replace("\"스택의 특징\"", "\"\"")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    void 없는_문제_유형이면_400() throws Exception {
        mockMvc.perform(post("/api/v1/videos/{videoId}/questions", video.getId())
                        .header("Authorization", fixtures.bearer(professor))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(MCQ_BODY.replace("\"MCQ\"", "\"ESSAY\"")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    void 스웨거_문서가_생성된다() throws Exception {
        mockMvc.perform(get("/api/swagger-ui/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/videos/{videoId}/questions']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/courses/join']").exists());
    }
}
