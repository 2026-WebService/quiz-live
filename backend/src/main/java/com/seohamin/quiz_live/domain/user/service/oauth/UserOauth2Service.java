package com.seohamin.quiz_live.domain.user.service.oauth;

import com.seohamin.quiz_live.domain.user.dto.OauthUserRequestDto;
import com.seohamin.quiz_live.domain.user.entity.Role;
import com.seohamin.quiz_live.domain.user.entity.User;
import com.seohamin.quiz_live.domain.user.repository.UserRepository;
import com.seohamin.quiz_live.global.exception.CustomException;
import com.seohamin.quiz_live.global.exception.constants.ExceptionCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class UserOauth2Service {

    private final UserRepository userRepository;

    /**
     * 구글 OAuth로 로그인 할 때 가입 안된 유저면 NOT_REGISTERED로 가입시키는 메서드
     * @param oauthUserRequestDto 구글에서 받아온 유저 정보
     * @return 가입되었거나 조회된 유저
     */
    @Transactional
    public User upsertGoogleUser(final OauthUserRequestDto oauthUserRequestDto) {

        // 1) provider user id 입력값 null 검사
        final String providerUserId = oauthUserRequestDto.providerUserId();
        if (providerUserId == null || providerUserId.isBlank()) {
            throw new CustomException(ExceptionCode.INVALID_REQUEST);
        }

        // 2) 이미 가입했는지 확인
        final Optional<User> existingUser = userRepository.findByProviderUserId(providerUserId);

        // 3) 이미 가입했다면 구글 리프레시 토큰만 갱신
        if (existingUser.isPresent()) {
            final String refreshToken = oauthUserRequestDto.refreshToken();
            if (refreshToken != null && !refreshToken.isBlank()) {
                existingUser.get().updateRefreshToken(refreshToken);
            }
            return existingUser.get();
        }

        // 4) 가입 안되어있으므로 가입 (role은 NOT_REGISTERED)
        final User user = new User(oauthUserRequestDto);
        user.updateRole(Role.NOT_REGISTERED);
        final User savedUser = userRepository.save(user);

        //구글 리프레시 토큰 없으면 로그 찍기 (unlink시 필요)
        if (oauthUserRequestDto.refreshToken() == null || oauthUserRequestDto.refreshToken().isBlank()) {
            log.warn("Google refresh token missing. sub={}, userId={}", providerUserId, savedUser.getId());
        }

        return savedUser;
    }
}
