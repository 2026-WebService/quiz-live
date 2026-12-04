# Quiz Live API 명세

팀 Notion의 API 명세서를 정리한 문서입니다. 요청·응답 예시까지 포함한 전체 내용은 Notion을 기준으로 하고, 바뀌면 여기도 같이 고칩니다.

## 공통 규칙

- Base URL: `/api/v1`
- 요청·응답 본문은 JSON(`application/json`), 파일 업로드만 `multipart/form-data`
- 필드명은 camelCase, 시간은 UTC ISO-8601 문자열, ID는 Long
- 인증: 로그인 응답으로 받은 access token을 `Authorization: Bearer <token>` 헤더로 보낸다. WebSocket은 STOMP CONNECT 프레임 헤더에 넣는다

### 에러 응답 형식

```json
{
  "timestamp": "2026-11-24T06:00:00Z",
  "httpStatus": "400 BAD_REQUEST",
  "code": "INVALID_REQUEST",
  "message": "요청 정보가 잘못되어 있습니다."
}
```

| HTTP | code | 상황 |
| --- | --- | --- |
| 400 | `INVALID_REQUEST` | 필수 값 누락, 형식 오류, 없는 Enum 값 |
| 400 | `INVALID_TOKEN` | 구글 ID 토큰 또는 refresh token이 잘못됨 · 만료됨 |
| 400 | `INVALID_QUESTION_OPTION` | 문제 유형별 필수 값 오류 (보기 개수, 정답 번호, 언어, 테스트케이스, 배점) |
| 400 | `UNSUPPORTED_LANGUAGE` | 문제에서 허용하지 않은 언어로 제출 |
| 400 | `UNSUPPORTED_VIDEO_FORMAT` | 영상으로 읽을 수 없는 파일 |
| 401 | `UNAUTHORIZED` / `TOKEN_EXPIRED` | 인증 없음 / access token 만료 |
| 403 | `FORBIDDEN` | 권한 없음 (다른 수업, 역할 불일치) |
| 403 | `ROLE_REQUIRED` | 역할을 아직 선택하지 않음 |
| 404 | `NOT_FOUND` | 리소스 없음 |
| 409 | `ALREADY_JOINED_COURSE` | 이미 참여한 수업 |
| 409 | `ROLE_ALREADY_SET` | 이미 역할을 선택함 |
| 409 | `VIDEO_NOT_READY` | 변환이 끝나지 않은 영상으로 라이브 방 생성 |
| 409 | `ACTIVE_SESSION_EXISTS` | 수업에 이미 진행 중인 라이브 방이 있음 |
| 409 | `INVALID_SESSION_STATE` | 현재 방 상태에서 할 수 없는 동작 |
| 409 | `QUIZ_CLOSED` | 마감된 퀴즈에 제출 |
| 409 | `QUESTION_ALREADY_USED` | 출제된 문제 수정·삭제 |
| 500 | `GOOGLE_REQUEST_ERROR` | 구글 토큰 검증 중 통신 오류 |

## Enum

| 이름 | 값 |
| --- | --- |
| `Role` | `NOT_REGISTERED`, `PROFESSOR`, `STUDENT` |
| `VideoStatus` | `PENDING`, `TRANSCODING`, `READY`, `FAILED` |
| `SessionStatus` | `WAITING`, `PLAYING`, `QUIZ_OPEN`, `QUIZ_CLOSED`, `ENDED` |
| `QuestionType` | `MCQ`, `CODE`, `DRAWING` |
| `Language` | `PYTHON`, `C`, `JAVA` |
| `SubmissionStatus` | `PENDING`, `RUNNING`, `DONE` |
| `Verdict` | `ACCEPTED`, `WRONG_ANSWER`, `COMPILE_ERROR`, `RUNTIME_ERROR`, `TIME_LIMIT_EXCEEDED`, `MEMORY_LIMIT_EXCEEDED` |
| `PlaybackAction` | `PLAY`, `PAUSE`, `SEEK` |
| `QuizCloseReason` | `TIMEOUT`, `MANUAL` |

## REST API

구현 열: ✅ 13주차 구현 완료, ⏳ 이후 구현 예정

| ID | Method | Path | 권한 | 설명 | 구현 |
| --- | --- | --- | --- | --- | --- |
| A1 | POST | `/auth/oauth2/google` | 공개 | 구글 로그인, JWT 발급 | ✅ |
| A2 | POST | `/users/me/role` | 로그인 | 첫 로그인 역할 선택 | ✅ |
| A3 | POST | `/auth/token/refresh` | 공개 | 토큰 재발급 | ✅ |
| A4 | POST | `/auth/logout` | 로그인 | 로그아웃 | ✅ |
| A5 | GET | `/users/me` | 로그인 | 내 정보 | ✅ |
| C1 | POST | `/courses` | 교수 | 수업 생성, 참여 코드 발급 | ✅ |
| C2 | GET | `/courses` | 로그인 | 내 수업 목록 | ✅ |
| C3 | GET | `/courses/{courseId}` | 멤버 | 수업 상세 | ✅ |
| C4 | POST | `/courses/join` | 학생 | 참여 코드로 수업 참여 | ✅ |
| C5 | GET | `/courses/{courseId}/members` | 교수 | 참여 학생 목록 | ✅ |
| V1 | POST | `/courses/{courseId}/videos` | 교수 | 영상 업로드 (202) | ⏳ |
| V2 | GET | `/courses/{courseId}/videos` | 교수 | 영상 목록 | ⏳ |
| V3 | GET | `/videos/{videoId}` | 교수 | 영상 상세 | ⏳ |
| V4 | GET | `/videos/{videoId}/status` | 교수 | 변환 상태 (폴링) | ⏳ |
| V5 | DELETE | `/videos/{videoId}` | 교수 | 영상 삭제 | ⏳ |
| V6 | GET | `/videos/{videoId}/hls/**` | 시청 권한 | HLS 재생 파일 | ⏳ |
| Q1 | POST | `/videos/{videoId}/questions` | 교수 | 문제 등록 | ✅ |
| Q2 | GET | `/videos/{videoId}/questions` | 교수 | 문제 목록 | ✅ |
| Q3 | GET | `/questions/{questionId}` | 교수 | 문제 상세 | ✅ |
| Q4 | PUT | `/questions/{questionId}` | 교수 | 문제 수정 | ✅ |
| Q5 | DELETE | `/questions/{questionId}` | 교수 | 문제 삭제 | ✅ |
| L1 | POST | `/courses/{courseId}/live-sessions` | 교수 | 라이브 방 생성 | ⏳ |
| L2 | GET | `/courses/{courseId}/live-sessions` | 멤버 | 라이브 방 목록 (`?status=`) | ⏳ |
| L3 | GET | `/live-sessions/{sessionId}` | 멤버 | 현재 상태 스냅샷 | ⏳ |
| L4 | POST | `/live-sessions/{sessionId}/start` | 교수 | 수업 시작 | ⏳ |
| L5 | POST | `/live-sessions/{sessionId}/playback` | 교수 | 재생 제어 | ⏳ |
| L6 | POST | `/live-sessions/{sessionId}/quizzes` | 교수 | 퀴즈 출제 | ⏳ |
| L7 | POST | `/live-quizzes/{liveQuizId}/close` | 교수 | 퀴즈 조기 마감 | ⏳ |
| L8 | POST | `/live-sessions/{sessionId}/end` | 교수 | 수업 종료 | ⏳ |
| T1 | GET | `/time` | 공개 | 서버 시각 | ⏳ |
| S1 | POST | `/live-quizzes/{liveQuizId}/submissions` | 학생 | 답안 제출 | ⏳ |
| S2 | GET | `/submissions/{submissionId}/result` | 본인 | 코드 채점 결과 (폴링) | ⏳ |
| S3 | GET | `/submissions/{submissionId}` | 본인·교수 | 제출 상세 | ⏳ |
| S4 | GET | `/live-quizzes/{liveQuizId}/submissions` | 교수 | 학생별 제출 목록 | ⏳ |
| S5 | GET | `/live-quizzes/{liveQuizId}/results` | 교수 | 결과 집계 | ⏳ |
| S6 | GET | `/live-quizzes/{liveQuizId}/submissions/me` | 학생 | 내 제출 결과 | ⏳ |
| S7 | GET | `/submissions/{submissionId}/drawing` | 본인·교수 | 그림 이미지 | ⏳ |
| S8 | PUT | `/submissions/{submissionId}/review` | 교수 | 그림 점수·코멘트 | ⏳ |
| M1 | GET | `/live-sessions/{sessionId}/chat-messages` | 멤버 | 채팅 기록 | ⏳ |
| R1 | GET | `/live-sessions/{sessionId}/replay` | 멤버 | 다시보기 정보 | ⏳ |
| R2 | POST | `/live-quizzes/{liveQuizId}/practice` | 학생 | 다시 풀기 | ⏳ |
| R3 | GET | `/practice-runs/{practiceRunId}` | 본인 | 다시 풀기 실행 결과 (폴링) | ⏳ |

### 수업 조회 응답

- C2는 교수에게 본인이 개설한 수업, 학생에게 본인이 참여한 수업을 배열로 반환한다. C3는 같은 수업 객체를 반환하며, 교수나 참여 학생만 조회할 수 있다.
- 수업 객체는 `courseId`, `title`, `description`, `professorId`, `professorName`, `joinCode`, `createdAt`으로 구성된다.
- C5는 담당 교수에게 `studentId`, `name`, `joinedAt` 배열을 반환한다. 실명이 없으면 닉네임을 `name`으로 반환한다. 다른 사용자는 403, 없는 수업은 404다.

### 문제 API (핵심 CRUD) 요청 예시

```json
// Q1 객관식
{
  "type": "MCQ",
  "title": "스택의 특징",
  "content": "스택에 대한 설명으로 옳은 것은?",
  "timeLimitSec": 60,
  "choices": ["FIFO 구조", "임의 접근 가능", "LIFO 구조", "정렬 상태 유지"],
  "answerIndex": 2
}
```

```json
// Q1 코드 실행
{
  "type": "CODE",
  "title": "두 수의 합",
  "content": "두 정수를 입력받아 합을 출력하세요.",
  "timeLimitSec": 300,
  "languages": ["PYTHON", "C", "JAVA"],
  "testCases": [
    { "input": "1 2\n", "expectedOutput": "3\n", "sample": true },
    { "input": "-5 10\n", "expectedOutput": "5\n", "sample": false }
  ]
}
```

```json
// Q1 그림
{
  "type": "DRAWING",
  "title": "이진 트리 그리기",
  "content": "1부터 7까지 넣은 이진 탐색 트리를 그리세요.",
  "timeLimitSec": 120,
  "maxScore": 10
}
```

- 응답: 요청 내용 + `questionId`, `videoId`, `createdAt` (201)
- Q4 수정은 `type`을 받지 않는다 (유형 변경 불가)
- 학생에게는 정답(`answerIndex`)과 비공개 테스트케이스를 뺀 형식으로 보낸다

## WebSocket (STOMP)

- 연결: `/ws` (SockJS + STOMP), CONNECT 프레임에서 JWT 인증
- 교수의 제어 명령(시작, 재생, 출제, 마감, 종료)은 REST로 보내고, 서버가 상태를 바꾼 뒤 이벤트로 알린다

| Destination | 방향 | 설명 |
| --- | --- | --- |
| `/topic/live-sessions/{sessionId}` | 구독 | 방 상태, 재생, 퀴즈 이벤트 |
| `/topic/live-sessions/{sessionId}/chat` | 구독 | 채팅 메시지 |
| `/app/live-sessions/{sessionId}/chat` | 전송 | 채팅 보내기 (500자 이하) |
| `/user/queue/errors` | 구독 | 내가 보낸 요청의 에러 |

| 이벤트 | 발생 시점 |
| --- | --- |
| `SESSION_STARTED` | L4 수업 시작 |
| `PLAYBACK` | L5 재생 제어 |
| `QUIZ_OPENED` | L6 퀴즈 출제 |
| `QUIZ_CLOSED` | 제한 시간 종료, L7, L8 |
| `SESSION_ENDED` | L8 수업 종료 |

## 폴링

| API | 용도 | 주기 | 멈추는 조건 |
| --- | --- | --- | --- |
| V4 | 영상 변환 진행 상황 | 3초 | `READY` 또는 `FAILED` |
| S2 | 라이브 코드 채점 결과 | 1초 | `DONE` |
| R3 | 다시 풀기 코드 실행 결과 | 1초 | `DONE` |
