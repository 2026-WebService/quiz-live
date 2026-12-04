package com.seohamin.quiz_live.domain.course;

import com.seohamin.quiz_live.domain.course.entity.Course;
import com.seohamin.quiz_live.domain.course.entity.CourseMember;
import com.seohamin.quiz_live.domain.course.repository.CourseMemberRepository;
import com.seohamin.quiz_live.domain.user.dto.OauthUserRequestDto;
import com.seohamin.quiz_live.domain.user.entity.Role;
import com.seohamin.quiz_live.domain.user.entity.User;
import com.seohamin.quiz_live.domain.user.repository.UserRepository;
import com.seohamin.quiz_live.support.TestFixtures;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@Import(TestFixtures.class)
class CourseReadApiTest {

    @Autowired MockMvc mvc;
    @Autowired TestFixtures fixtures;
    @Autowired CourseMemberRepository members;
    @Autowired UserRepository users;

    @Test
    void 내_수업_목록은_교수_소유와_학생_참여만_반환한다() throws Exception {
        User professor = fixtures.user(Role.PROFESSOR);
        User otherProfessor = fixtures.user(Role.PROFESSOR);
        User student = fixtures.user(Role.STUDENT);
        Course owned = fixtures.course(professor, "ABC234");
        Course other = fixtures.course(otherProfessor, "DEF234");
        members.save(new CourseMember(other, student));

        mvc.perform(get("/api/v1/courses").header("Authorization", fixtures.bearer(professor)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].courseId").value(owned.getId()));
        mvc.perform(get("/api/v1/courses").header("Authorization", fixtures.bearer(student)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].courseId").value(other.getId()));
    }

    @Test
    void 수업_상세는_멤버만_볼_수_있다() throws Exception {
        User professor = fixtures.user(Role.PROFESSOR);
        User student = fixtures.user(Role.STUDENT);
        User outsider = fixtures.user(Role.STUDENT);
        Course course = fixtures.course(professor, "ABC234");
        members.save(new CourseMember(course, student));

        mvc.perform(get("/api/v1/courses/{courseId}", course.getId()).header("Authorization", fixtures.bearer(student)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("웹서비스개발"));
        mvc.perform(get("/api/v1/courses/{courseId}", course.getId()).header("Authorization", fixtures.bearer(outsider)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/courses/{courseId}", 999999).header("Authorization", fixtures.bearer(student)))
                .andExpect(status().isNotFound());
    }

    @Test
    void 참여_학생_목록은_담당_교수만_볼_수_있다() throws Exception {
        User professor = fixtures.user(Role.PROFESSOR);
        User otherProfessor = fixtures.user(Role.PROFESSOR);
        User student = fixtures.user(Role.STUDENT);
        Course course = fixtures.course(professor, "ABC234");
        members.save(new CourseMember(course, student));

        mvc.perform(get("/api/v1/courses/{courseId}/members", course.getId()).header("Authorization", fixtures.bearer(professor)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].studentId").value(student.getId()))
                .andExpect(jsonPath("$[0].name").value(student.getName()))
                .andExpect(jsonPath("$[0].joinedAt").exists());
        mvc.perform(get("/api/v1/courses/{courseId}/members", course.getId()).header("Authorization", fixtures.bearer(student)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/courses/{courseId}/members", course.getId()).header("Authorization", fixtures.bearer(otherProfessor)))
                .andExpect(status().isForbidden());
    }

    @Test
    void 수업이나_참여자가_없으면_빈_목록이다() throws Exception {
        User professor = fixtures.user(Role.PROFESSOR);
        Course course = fixtures.course(professor, "ABC234");

        mvc.perform(get("/api/v1/courses/{courseId}/members", course.getId()).header("Authorization", fixtures.bearer(professor)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/v1/courses").header("Authorization", fixtures.bearer(fixtures.user(Role.STUDENT))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void 학생_실명이_없으면_닉네임을_표시한다() throws Exception {
        User professor = fixtures.user(Role.PROFESSOR);
        User student = new User(new OauthUserRequestDto(UUID.randomUUID().toString(), null, "별명학생", null, null, null));
        student.updateRole(Role.STUDENT);
        users.save(student);
        Course course = fixtures.course(professor, "ABC234");
        members.save(new CourseMember(course, student));

        mvc.perform(get("/api/v1/courses/{courseId}/members", course.getId()).header("Authorization", fixtures.bearer(professor)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("별명학생"));
    }
}
