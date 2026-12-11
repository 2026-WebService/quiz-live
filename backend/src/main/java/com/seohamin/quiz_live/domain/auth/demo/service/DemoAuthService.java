package com.seohamin.quiz_live.domain.auth.demo.service;

import com.seohamin.quiz_live.domain.auth.oauth2.dto.Oauth2ResponseDto;
import com.seohamin.quiz_live.domain.auth.token.service.TokenService;
import com.seohamin.quiz_live.domain.user.dto.OauthUserRequestDto;
import com.seohamin.quiz_live.domain.user.entity.Role;
import com.seohamin.quiz_live.domain.user.entity.User;
import com.seohamin.quiz_live.domain.user.repository.UserRepository;
import com.seohamin.quiz_live.global.exception.CustomException;
import com.seohamin.quiz_live.global.exception.constants.ExceptionCode;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 시연용 로그인 (구글 없이 교수 · 학생 계정으로 바로 로그인)
 * 기본은 꺼져 있고, 환경변수 DEMO_LOGIN_ENABLED=true (설정 demo.login-enabled)일 때만 동작한다.
 * 꺼져 있으면 없는 API처럼 404를 돌려준다. 어드민 · 미가입 역할로는 로그인할 수 없다.
 *
 * 계정은 시연용 전용 계정을 처음 쓸 때 만든다.
 * 이미 있는 계정으로 시연하려면 DEMO_PROFESSOR_USER_ID · DEMO_STUDENT_USER_ID(demo.professor-user-id · demo.student-user-id)에
 * 그 유저의 ID를 넣는다 (역할이 맞아야 한다).
 */
@Service
@RequiredArgsConstructor
public class DemoAuthService {

    private static final String DEMO_EMAIL_DOMAIN = "@quiz-live.demo";

    private final UserRepository userRepository;
    private final TokenService tokenService;

    @Value("${demo.login-enabled:false}")
    private boolean enabled;

    @Value("${demo.professor-user-id:}")
    private Long professorUserId;

    @Value("${demo.student-user-id:}")
    private Long studentUserId;

    public boolean isEnabled() {
        return enabled;
    }

    @Transactional
    public Oauth2ResponseDto login(final Role role) {
        if (!enabled) {
            throw new CustomException(ExceptionCode.NOT_FOUND);
        }
        if (role != Role.PROFESSOR && role != Role.STUDENT) {
            throw new CustomException(ExceptionCode.INVALID_REQUEST);
        }
        final User user = getDemoUser(role);
        return Oauth2ResponseDto.of(user.getRole(), tokenService.createTokens(user.getId(), user.getRole()));
    }

    private User getDemoUser(final Role role) {
        final Long configuredId = role == Role.PROFESSOR ? professorUserId : studentUserId;
        if (configuredId != null) {
            final User user = userRepository.findById(configuredId)
                    .orElseThrow(() -> new CustomException(ExceptionCode.NOT_FOUND));
            if (user.getRole() != role) {
                throw new CustomException(ExceptionCode.INVALID_REQUEST);
            }
            return user;
        }
        final String key = role == Role.PROFESSOR ? "demo-professor" : "demo-student";
        return userRepository.findByProviderUserId(key).orElseGet(() -> createDemoUser(key, role));
    }

    private User createDemoUser(final String key, final Role role) {
        final String name = role == Role.PROFESSOR ? "데모 교수" : "데모 학생";
        final User user = new User(new OauthUserRequestDto(key, key + DEMO_EMAIL_DOMAIN, name, name, null, null));
        user.updateRole(role);
        return userRepository.save(user);
    }
}
