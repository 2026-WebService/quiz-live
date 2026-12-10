# 프런트엔드 연동용 API 명세

기준: `feature/frontend-backend-integration`의 `origin/main` 커밋 `15e2cb9` (2026-12-08). 백엔드 컨트롤러와 DTO의 현재 구현을 기준으로 정리했다. 기존 기획 문서는 [api-spec.md](api-spec.md), 실행 중인 서버의 OpenAPI는 `/api/swagger`에서 확인할 수 있다.

## 공통 규칙

- REST 기본 주소: `http://localhost:50202/api/v1` (포트는 서버 설정에 따라 변경). 프런트 개발 서버는 `/api` 요청을 이 주소로 프록시한다. 배포 환경에서는 `VITE_API_BASE_URL` 또는 동일 origin의 리버스 프록시를 설정한다. JSON 필드는 `camelCase`, ID는 숫자, 시각은 UTC ISO-8601 문자열이다.
- A1 로그인, A3 토큰 재발급, T1 서버 시각을 제외한 REST 요청은 `Authorization: Bearer <accessToken>`을 보낸다. A2 역할 선택과 A5 내 정보는 `NOT_REGISTERED` 토큰으로도 가능하다. A4 로그아웃은 인증이 필요하다.
- `exprTime`은 액세스 토큰 **유효 시간(초)** 이다. 재발급 시 리프레시 토큰도 새 값으로 교체되며, 기존 리프레시 토큰은 재사용할 수 없다.
- 오류 JSON: `{ "timestamp": "...", "httpStatus": "BAD_REQUEST", "code": "...", "message": "..." }`. HTTP 상태 코드는 응답 상태줄을 기준으로 처리한다. `401`이면 토큰 재발급을 시도하고, `403`은 권한/역할 문제로 처리한다.
- `null`과 필드 생략을 모두 처리한다. 특히 문제, 제출, 집계 DTO 일부는 `null` 필드를 JSON에서 생략한다.
- 브라우저 개발 서버 기본 origin은 `http://localhost:5173`이다. 직접 백엔드 주소로 호출하는 배포 구성에서는 백엔드 `cors.allowed-origins`에 프런트 origin을 등록해야 한다.

## A. 인증·사용자

| ID | 메서드·경로 | 요청 | 성공 응답 |
| --- | --- | --- | --- |
| A1 | `POST /auth/oauth2/google` | `{idToken}`: Google Identity Services ID 토큰 | 200 `AuthTokens` |
| A2 | `POST /users/me/role` | `{role: "STUDENT" \| "PROFESSOR"}` | 200 `AuthTokens` (새 토큰) |
| A3 | `POST /auth/token/refresh` | `{refreshToken}` | 200 `Tokens` |
| A4 | `POST /auth/logout` | `{refreshToken}` + 액세스 토큰 | 204 본문 없음 |
| A5 | `GET /users/me` | 없음 | 200 `User` |

`Tokens = {accessToken: string, tokenType: "Bearer", exprTime: number, refreshToken: string}`. `AuthTokens = Tokens & {role: "NOT_REGISTERED" | "STUDENT" | "PROFESSOR" | "ADMIN"}`. `User = {userId: number, email: string, name: string | null, profileImageUrl: string | null, role: string}`. 첫 로그인에서 `role`이 `NOT_REGISTERED`이면 A2를 호출한 뒤 **새로 받은** 토큰을 사용한다.

팀에서 전달한 `client_secret_*.json`은 Google OAuth 웹 클라이언트 설정 파일이다. 현재 연동 방식에서 프런트 Google Identity Services와 백엔드 `google.client-id`에는 동일한 `client_id`가 필요하다. 백엔드는 Google ID 토큰을 검증한 뒤 자체 JWT를 발급하며, JSON의 `client_secret`을 읽지 않는다. `client_secret`은 프런트 번들·Git에 넣지 않는다. 로컬 JSON 파일은 `.gitignore`에서 제외한다.

## C. 강의

| ID | 메서드·경로 | 요청 | 성공 응답·권한 |
| --- | --- | --- | --- |
| C1 | `POST /courses` | `{title, description?}` | 201 `Course`, 교수 |
| C2 | `GET /courses` | 없음 | 200 `Course[]`, 본인 강의 |
| C3 | `GET /courses/{courseId}` | 없음 | 200 `Course`, 멤버 |
| C4 | `POST /courses/join` | `{joinCode}` | 200 `Course`, 학생 |
| C5 | `GET /courses/{courseId}/members` | 없음 | 200 `CourseMember[]`, 담당 교수 |

`Course = {courseId: number, title: string, description: string | null, professorId: number, professorName: string | null, joinCode: string, activeSessionId: number | null, createdAt: string}`. `activeSessionId`는 종료되지 않은 라이브 방의 ID다. `CourseMember = {studentId: number, name: string, joinedAt: string}`. `title`은 필수·최대 255자, `description`은 최대 1000자, `joinCode`는 6자다.

## V. 영상

| ID | 메서드·경로 | 요청 | 성공 응답·권한 |
| --- | --- | --- | --- |
| V1 | `POST /videos` | `multipart/form-data`: `courseId`, `file`, `title`, `description?` | 202 `{videoId, status}`, 교수 |
| V2 | `GET /videos?courseId={courseId}` | 강의 ID 필수 | 200 `VideoSummary[]`, 담당 교수 |
| V3 | `GET /videos/{videoId}` | 없음 | 200 `Video`, 담당 교수 |
| V4 | `GET /videos/{videoId}/status` | 없음 | 200 `{videoId, status, progress, failureReason}`, 담당 교수 |
| V5 | `DELETE /videos/{videoId}` | 없음 | 204, 교수 |
| V6 | `GET /videos/{videoId}/hls/{path}` | 액세스 토큰 | 200 `.m3u8` 또는 `.ts` 파일, 담당 교수 또는 해당 영상의 라이브가 시작된 강의의 학생 |

`VideoSummary = {videoId, title, status, durationSec, createdAt}`. `Video = {videoId, courseId, title, description, status, durationSec, renditions, hlsUrl, failureReason, createdAt}`. `status`는 `PENDING | TRANSCODING | READY | FAILED`; `durationSec`와 `hlsUrl`은 `READY`일 때만 값이 있고, `failureReason`은 `FAILED`일 때만 값이 있다. V4의 `progress`는 0~100이다. V1 뒤에 V4를 폴링한다. HLS URL도 인증이 필요하므로 플레이어가 하위 playlist·segment 요청에 토큰을 보내도록 구성해야 한다.

## Q. 문제

| ID | 메서드·경로 | 요청 | 성공 응답·권한 |
| --- | --- | --- | --- |
| Q1 | `POST /videos/{videoId}/questions` | `QuestionCreate` | 201 `Question`, 교수 |
| Q2 | `GET /videos/{videoId}/questions` | 없음 | 200 `Question[]`, 교수 |
| Q3 | `GET /questions/{questionId}` | 없음 | 200 `Question`, 교수 |
| Q4 | `PUT /questions/{questionId}` | `QuestionUpdate` | 200 `Question`, 교수 |
| Q5 | `DELETE /questions/{questionId}` | 없음 | 204, 교수 |

`QuestionCreate = {type, title, content, timeLimitSec, choices?, answerIndex?, languages?, testCases?, maxScore?, triggerSec?}`. `QuestionUpdate`는 같은 필드에서 `type`만 뺀다. `type = MCQ | CODE | DRAWING`, `languages` 원소는 `PYTHON | C | JAVA`다. `testCases` 원소는 `{input, expectedOutput, sample}`이며 `answerIndex`는 0부터 시작한다. 유형별 필수 필드는 MCQ의 `choices`/`answerIndex`, CODE의 `languages`/`testCases`, DRAWING의 `maxScore`다. `title` 최대 255자, `content` 최대 4000자, `timeLimitSec` 1~3600초, `triggerSec` 0~86400초(선택)다.

`Question`은 요청 필드에 `questionId`, `videoId`, `createdAt`을 더한 교수용 응답이다. 유형과 무관한 필드, 설정하지 않은 `triggerSec`은 생략될 수 있다. 학생에게 전달되는 `StudentQuestion`은 `{questionId, type, title, content, timeLimitSec, choices?, languages?, sampleTestCases?, totalTestCaseCount?, maxScore?}`이며 정답과 비공개 테스트 케이스를 포함하지 않는다.

## L·T. 라이브 수업과 서버 시각

| ID | 메서드·경로 | 요청 | 성공 응답·권한 |
| --- | --- | --- | --- |
| L1 | `POST /live-sessions` | `{videoId, scheduledStartAt?}` (미래 시각) | 201 `LiveSession`, 교수 |
| L2 | `GET /live-sessions?courseId={id}&status={status?}` | `courseId` 필수, `status` 선택 | 200 `LiveSession[]`, 멤버 |
| L3 | `GET /live-sessions/{sessionId}` | 없음 | 200 `Snapshot`, 멤버 |
| L4 | `POST /live-sessions/{sessionId}/start` | 없음 | 200 `Snapshot`, 교수 |
| L5 | `POST /live-sessions/{sessionId}/playback` | `{action: "PLAY" \| "PAUSE" \| "SEEK", positionSec}` | 200 `Playback`, 교수 |
| L6 | `POST /live-sessions/{sessionId}/quizzes` | `{questionId}` | 201 `LiveQuiz`, 교수 |
| L7 | `POST /live-quizzes/{liveQuizId}/close` | 없음 | 200 `{liveQuizId, closedAt, reason}`, 교수 |
| L8 | `POST /live-sessions/{sessionId}/end` | 없음 | 200 `{sessionId, status, endedAt}`, 교수 |
| T1 | `GET /time` | 없음, 인증 불필요 | 200 `{serverTime}` |

`SessionStatus = WAITING | PLAYING | QUIZ_OPEN | QUIZ_CLOSED | ENDED`. `LiveSession = {sessionId, courseId, videoId, videoTitle, status, createdAt, scheduledStartAt, startedAt, endedAt}`. `Snapshot = {sessionId, courseId, videoId, hlsUrl, status, scheduledStartAt, playback, currentQuiz, serverTime}`. `Playback = {playing, positionSec, positionUpdatedAt}`. `currentQuiz`는 `QUIZ_OPEN`에서 `{liveQuizId, question, deadlineAt, mySubmissionId}`이고, 교수의 `question`은 `Question`, 학생의 `question`은 `StudentQuestion`이다. `LiveQuiz = {liveQuizId, questionId, positionSec, openedAt, deadlineAt}`. `reason`은 `TIMEOUT | MANUAL`이다. 입장/재접속 때 L3로 상태를 맞추고, 시각 차이 보정에는 T1을 쓴다.

## S. 실시간 답안·결과

| ID | 메서드·경로 | 요청 | 성공 응답·권한 |
| --- | --- | --- | --- |
| S1 | `POST /live-quizzes/{liveQuizId}/submissions` | MCQ JSON `{choiceIndex}`, CODE JSON `{language, sourceCode}`, DRAWING multipart `image` | MCQ/그림 201, 코드 202 `SubmissionCreated`, 학생 |
| S2 | `GET /submissions/{submissionId}/result` | 없음 | 200 `{submissionId, status, result}`, 본인 |
| S3 | `GET /submissions/{submissionId}` | 없음 | 200 `SubmissionDetail`, 본인·교수 |
| S4 | `GET /live-quizzes/{liveQuizId}/submissions` | 없음 | 200 `SubmissionSummary[]`, 교수 |
| S5 | `GET /live-quizzes/{liveQuizId}/results` | 없음 | 200 `QuizResults`, 교수 |
| S6 | `GET /live-quizzes/{liveQuizId}/submissions/me` | 없음 | 200 `SubmissionDetail`, 본인 (미제출 404) |
| S7 | `GET /submissions/{submissionId}/drawing` | 액세스 토큰 | 200 PNG, 본인·교수 |
| S8 | `PUT /submissions/{submissionId}/review` | `{score, comment?}` | 200 `DrawingDetail`, 교수 |

`SubmissionCreated = {submissionId, status, correct?, submittedAt}`. 코드 채점 `status = PENDING | RUNNING | DONE`, S2의 `result`는 완료 전 `null`이다. 완료 결과 `JudgeResult = {verdict, compileMessage, passedCount, totalCount, testCaseResults}`; 케이스 원소는 `{index, sample, verdict, timeMs, actualOutput}`다. `verdict = ACCEPTED | WRONG_ANSWER | COMPILE_ERROR | RUNTIME_ERROR | TIME_LIMIT_EXCEEDED | MEMORY_LIMIT_EXCEEDED`. 그림은 PNG 5 MB 이하. 마감 전 재제출이 가능하며 목록·집계는 학생마다 마지막 제출 기준이다.

`SubmissionDetail = {submissionId, liveQuizId, studentId, studentName, type, status, submittedAt, code?, mcq?, drawing?}`. 유형별 상세는 `code = {language, sourceCode, verdict, compileMessage, passedCount, totalCount, testCaseResults}`, `mcq = {choiceIndex, correct}`, `drawing = {imageUrl, score, comment, reviewedAt}`. `SubmissionSummary = {submissionId, studentId, studentName, submittedAt, status, correct, verdict, score}`. `QuizResults = {liveQuizId, type, closed, submittedCount, correctCount?, correctRate?, choiceCounts?, verdictCounts?, reviewedCount?, averageScore?}`. 문제 유형에 따라 집계 필드가 생략된다. 그림 점수는 0~문제 `maxScore`다.

## M·R. 채팅·다시보기

| ID | 메서드·경로 | 요청 | 성공 응답·권한 |
| --- | --- | --- | --- |
| M1 | `GET /live-sessions/{sessionId}/chat-messages` | `afterId?`, `size?` 쿼리 | 200 `{messages: ChatMessage[], hasNext}`, 멤버 |
| R1 | `GET /live-sessions/{sessionId}/replay` | 없음 | 200 `Replay`, 멤버 |
| R2 | `POST /live-quizzes/{liveQuizId}/practice` | MCQ `{choiceIndex}`, CODE `{language, sourceCode}` | MCQ 200 `{correct}`, CODE 202 `{practiceRunId}`, 학생 |
| R3 | `GET /practice-runs/{practiceRunId}` | 없음 | 200 `{practiceRunId, status, result}`, 본인 |

`ChatMessage = {messageId, sessionId, senderId, senderName, senderRole, content, sentAt}`. `Replay = {sessionId, videoId, videoTitle, hlsUrl, endedAt, quizzes}`; 퀴즈 원소는 `{liveQuizId, positionSec, question: StudentQuestion}`. R3의 `result`는 완료 전 `null`, 완료 뒤 `JudgeResult`다. 그림 다시 풀기는 지원하지 않는다.

## WebSocket / STOMP

- SockJS 엔드포인트 `/ws`. STOMP `CONNECT` 헤더에 `Authorization: Bearer <accessToken>`을 보낸다. 토큰 만료 시 연결을 갱신해야 한다.
- 방 이벤트 구독: `/topic/live-sessions.{sessionId}`. 메시지 `{type, sessionId, status, serverTime, payload}`. `type = SESSION_STARTED | PLAYBACK | QUIZ_OPENED | QUIZ_CLOSED | SESSION_ENDED`이며 payload는 순서대로 `{startedAt, playback}`, `Playback`, `{liveQuizId, question: StudentQuestion, deadlineAt, playback}`, `{liveQuizId, closedAt, reason}`, `{endedAt}`다.
- 채팅 구독: `/topic/live-sessions.{sessionId}.chat` → `ChatMessage`. 채팅 전송: `SEND /app/live-sessions/{sessionId}/chat`, 본문 `{content}`. 개인 오류 구독: `/user/queue/errors` → 공통 오류 JSON.
- `/topic` 주소에서 session ID 앞뒤는 `/`가 아니라 **점(`.`)** 이다. 방 구독은 해당 강의 멤버만 허용된다. 연결이 끊겼다가 복구되면 L3 스냅샷과 M1 채팅 기록으로 누락분을 맞춘다.

## 프런트 연동 현황

- [App](../frontend/src/App.tsx)은 Google ID 토큰을 A1에 보내고, A5로 현재 사용자를 읽으며, 미등록 사용자에게 A2 역할 선택을 표시한다. [API 클라이언트](../frontend/src/api/client.ts)는 Bearer 토큰과 A3 재발급을 처리한다.
- [화면 API](../frontend/src/api/api.ts)는 C1~C5, V1~V5, Q1/Q2/Q4/Q5, L1~L8, S1~S8, M1, R1~R3를 호출한다. 영상 화면은 업로드·상태 폴링·문제 편집을 제공한다.
- [라이브 화면](../frontend/src/pages/LiveSessionPage.tsx)은 방 상태와 인증된 HLS 재생, 교수 재생 제어·출제·채점, 학생 답안 제출, STOMP 채팅을 연결한다. [다시보기 화면](../frontend/src/pages/ReplayPage.tsx)은 영상과 객관식·코드 다시 풀기를 연결한다. 학생 홈은 C2의 `activeSessionId`와 L2 목록으로 활성 방을 찾는다.
- HLS 세그먼트에 Bearer 토큰이 필요하므로 기본 HLS만 지원하는 브라우저에서는 재생이 제한된다. Chrome·Edge의 hls.js 경로를 사용한다.

## 로컬 실행 확인

1. `frontend/.env.local`에 `VITE_GOOGLE_CLIENT_ID=<web.client_id>`를 설정한다. `client_secret`은 쓰지 않는다.
2. `backend/src/main/resources/application-example.yaml`을 참고해 Git에서 제외된 `application.yaml`에 DB, Redis, JWT, Google `client-id`, STOMP 설정을 채운다. Google `client-id`와 프런트의 값은 같아야 한다.
3. 백엔드가 `localhost:50202`에서 실행되고 `GET /api/v1/time`에 응답하는지 확인한 후 프런트에서 `npm run dev`를 실행한다. 개발 서버는 `/api`와 `/ws`를 백엔드로 전달한다. 실제 Google 로그인과 교수·학생 두 계정의 라이브 왕복 검증은 별도로 수행한다.
4. 2026-12-09 기준 운영 백엔드는 `https://quiz-live-wheat.vercel.app` 원본의 인증 요청 OPTIONS에 `403 Invalid CORS request`를 반환했다. 운영 `cors.allowed-origins`에 이 원본을 등록하고 백엔드를 재시작해야 배포 프런트에서 인증 요청을 보낼 수 있다. Google Cloud에도 같은 승인된 JavaScript 원본이 필요하다.

## 구현 기준 소스

[보안 설정](../backend/src/main/java/com/seohamin/quiz_live/global/config/SecurityConfig.java), [인증 DTO](../backend/src/main/java/com/seohamin/quiz_live/domain/auth/oauth2/dto/Oauth2ResponseDto.java), [강의 컨트롤러](../backend/src/main/java/com/seohamin/quiz_live/domain/course/controller/CourseController.java), [강의 DTO](../backend/src/main/java/com/seohamin/quiz_live/domain/course/dto/CourseResponse.java), [영상 컨트롤러](../backend/src/main/java/com/seohamin/quiz_live/domain/video/controller/VideoController.java), [문제 컨트롤러](../backend/src/main/java/com/seohamin/quiz_live/domain/question/controller/QuestionController.java), [라이브 컨트롤러](../backend/src/main/java/com/seohamin/quiz_live/domain/live/controller/LiveSessionController.java), [제출 컨트롤러](../backend/src/main/java/com/seohamin/quiz_live/domain/submission/controller/SubmissionController.java), [채팅 컨트롤러](../backend/src/main/java/com/seohamin/quiz_live/domain/chat/controller/ChatController.java), [다시보기 컨트롤러](../backend/src/main/java/com/seohamin/quiz_live/domain/replay/controller/ReplayController.java), [STOMP 설정](../backend/src/main/java/com/seohamin/quiz_live/global/config/WebSocketConfig.java).
