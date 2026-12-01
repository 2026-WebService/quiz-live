package com.seohamin.quiz_live.domain.user.service;

import com.seohamin.quiz_live.domain.user.dto.UserResponseDto;
import com.seohamin.quiz_live.domain.user.entity.Role;
import com.seohamin.quiz_live.domain.user.entity.User;
import com.seohamin.quiz_live.domain.user.repository.UserRepository;
import com.seohamin.quiz_live.global.exception.CustomException;
import com.seohamin.quiz_live.global.exception.constants.ExceptionCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;

    public UserResponseDto getUser(final String userIdStr) {
        final Long userId = Long.parseLong(userIdStr);

        return UserResponseDto.of(getUserEntity(userId));
    }

    // 다른 도메인 서비스에서 현재 사용자 엔티티가 필요할 때 사용
    public User getUserEntity(final Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new CustomException(ExceptionCode.USER_NOT_EXIST));
    }

    /**
     * 첫 로그인 후 학생/교수 역할을 선택하는 메서드
     * 역할은 한 번만 고를 수 있다.
     * @param userIdStr 문자열 유저 ID (JWT의 sub)
     * @param role STUDENT 또는 PROFESSOR
     * @return 역할이 반영된 유저
     */
    @Transactional
    public User selectRole(final String userIdStr, final Role role) {
        final Long userId = Long.parseLong(userIdStr);

        if (role != Role.STUDENT && role != Role.PROFESSOR) {
            throw new CustomException(ExceptionCode.INVALID_REQUEST);
        }

        final User user = getUserEntity(userId);
        if (user.getRole() != Role.NOT_REGISTERED) {
            throw new CustomException(ExceptionCode.ROLE_ALREADY_SET);
        }

        user.updateRole(role);
        return user;
    }
}
