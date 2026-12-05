package com.seohamin.quiz_live.domain.replay.service;

import com.seohamin.quiz_live.domain.course.service.CourseMembershipService;
import com.seohamin.quiz_live.domain.live.entity.LiveQuiz;
import com.seohamin.quiz_live.domain.live.entity.LiveSession;
import com.seohamin.quiz_live.domain.live.entity.SessionStatus;
import com.seohamin.quiz_live.domain.live.repository.LiveQuizRepository;
import com.seohamin.quiz_live.domain.live.repository.LiveSessionRepository;
import com.seohamin.quiz_live.domain.question.entity.Question;
import com.seohamin.quiz_live.domain.replay.dto.McqPracticeResponse;
import com.seohamin.quiz_live.domain.replay.dto.PracticeRequest;
import com.seohamin.quiz_live.domain.replay.dto.ReplayQuizResponse;
import com.seohamin.quiz_live.domain.replay.dto.ReplayResponse;
import com.seohamin.quiz_live.global.exception.CustomException;
import com.seohamin.quiz_live.global.exception.constants.ExceptionCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 다시보기 (R1 다시보기 정보, R2 다시 풀기)
 * 끝난(ENDED) 라이브 방만 다시볼 수 있다. 다시 풀기는 연습이라 저장하지 않고 라이브 결과에 영향이 없다
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReplayService {

    private final LiveSessionRepository liveSessionRepository;
    private final LiveQuizRepository liveQuizRepository;
    private final CourseMembershipService courseMembershipService;

    /**
     * R1 다시보기 정보 (멤버)
     */
    public ReplayResponse getReplay(final String userIdStr, final Long sessionId) {
        final Long userId = Long.parseLong(userIdStr);

        final LiveSession session = liveSessionRepository.findById(sessionId)
                .orElseThrow(() -> new CustomException(ExceptionCode.NOT_FOUND));
        courseMembershipService.requireMember(session.getCourse().getId(), userId);
        requireEnded(session);

        return new ReplayResponse(
                session.getId(),
                session.getVideo().getId(),
                session.getVideo().getTitle(),
                session.getVideo().getHlsUrl(),
                session.getEndedAt(),
                liveQuizRepository.findAllBySessionIdOrderByPositionSecAscIdAsc(sessionId).stream()
                        .map(ReplayQuizResponse::from)
                        .toList()
        );
    }

    /**
     * R2 객관식 다시 풀기 (학생): 정답 여부만 돌려준다
     * 코드 문제는 코드 실행기가 생기면 지원한다. 그림 문제는 화면에서 그려보기만 하므로 이 API를 쓰지 않는다
     */
    public McqPracticeResponse practice(final String userIdStr, final Long liveQuizId, final PracticeRequest request) {
        final Long userId = Long.parseLong(userIdStr);

        final LiveQuiz liveQuiz = liveQuizRepository.findById(liveQuizId)
                .orElseThrow(() -> new CustomException(ExceptionCode.NOT_FOUND));
        final LiveSession session = liveQuiz.getSession();
        final Long courseId = session.getCourse().getId();
        if (!courseMembershipService.isStudent(courseId, userId)) {
            throw new CustomException(ExceptionCode.FORBIDDEN);
        }
        requireEnded(session);

        final Question question = liveQuiz.getQuestion();
        return switch (question.getType()) {
            case MCQ -> {
                final Integer choiceIndex = request == null ? null : request.choiceIndex();
                if (choiceIndex == null || choiceIndex < 0 || choiceIndex >= question.getChoices().size()) {
                    throw new CustomException(ExceptionCode.INVALID_REQUEST);
                }
                yield new McqPracticeResponse(choiceIndex.equals(question.getAnswerIndex()));
            }
            // TODO: 코드 실행기(S2 채점과 같은 실행 환경) 구현 후 연습용 큐에 넣고 202 + practiceRunId (R3로 결과 조회)
            case CODE -> throw new CustomException(ExceptionCode.SERVICE_UNAVAILABLE);
            case DRAWING -> throw new CustomException(ExceptionCode.INVALID_REQUEST);
        };
    }

    private static void requireEnded(final LiveSession session) {
        if (session.getStatus() != SessionStatus.ENDED) {
            throw new CustomException(ExceptionCode.REPLAY_NOT_AVAILABLE);
        }
    }
}
