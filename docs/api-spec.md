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
| 403 | `REPLAY_NOT_AVAILABLE` | 끝나지 않은 라이브 방의 다시보기 · 다시 풀기 |
| 403 | `ROLE_REQUIRED` | 역할을 아직 선택하지 않음 |
| 404 | `NOT_FOUND` | 리소스 없음 |
| 409 | `ALREADY_JOINED_COURSE` | 이미 참여한 수업 |
| 409 | `ROLE_ALREADY_SET` | 이미 역할을 선택함 |
| 409 | `VIDEO_NOT_READY` | 변환이 끝나지 않은 영상으로 라이브 방 생성 |
| 409 | `VIDEO_IN_USE` | 라이브 방에 사용된 영상 삭제 |
| 429 | `TOO_MANY_REQUESTS` | 다시 풀기 코드 실행 횟수 초과 (1분에 5회) |
| 413 | `FILE_TOO_LARGE` | 업로드 파일 크기 초과 (`video.upload.max-file-size`) |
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
| V1 | POST | `/videos` | 교수 | 영상 업로드 (202) | ✅ |
| V2 | GET | `/videos?courseId={courseId}` | 교수 | 영상 목록 | ✅ |
| V3 | GET | `/videos/{videoId}` | 교수 | 영상 상세 | ✅ |
| V4 | GET | `/videos/{videoId}/status` | 교수 | 변환 상태 (폴링) | ✅ |
| V5 | DELETE | `/videos/{videoId}` | 교수 | 영상 삭제 | ✅ |
| V6 | GET | `/videos/{videoId}/hls/**` | 시청 권한 | HLS 재생 파일 | ✅ |
| Q1 | POST | `/videos/{videoId}/questions` | 교수 | 문제 등록 | ✅ |
| Q2 | GET | `/videos/{videoId}/questions` | 교수 | 문제 목록 | ✅ |
| Q3 | GET | `/questions/{questionId}` | 교수 | 문제 상세 | ✅ |
| Q4 | PUT | `/questions/{questionId}` | 교수 | 문제 수정 | ✅ |
| Q5 | DELETE | `/questions/{questionId}` | 교수 | 문제 삭제 | ✅ |
| L1 | POST | `/live-sessions` | 교수 | 라이브 방 생성 | ✅ |
| L2 | GET | `/live-sessions?courseId={courseId}` | 멤버 | 라이브 방 목록 (`&status=`) | ✅ |
| L3 | GET | `/live-sessions/{sessionId}` | 멤버 | 현재 상태 스냅샷 | ✅ |
| L4 | POST | `/live-sessions/{sessionId}/start` | 교수 | 수업 시작 | ✅ |
| L5 | POST | `/live-sessions/{sessionId}/playback` | 교수 | 재생 제어 | ✅ |
| L6 | POST | `/live-sessions/{sessionId}/quizzes` | 교수 | 퀴즈 출제 | ✅ |
| L7 | POST | `/live-quizzes/{liveQuizId}/close` | 교수 | 퀴즈 조기 마감 | ✅ |
| L8 | POST | `/live-sessions/{sessionId}/end` | 교수 | 수업 종료 | ✅ |
| T1 | GET | `/time` | 공개 | 서버 시각 | ✅ |
| S1 | POST | `/live-quizzes/{liveQuizId}/submissions` | 학생 | 답안 제출 | ✅ |
| S2 | GET | `/submissions/{submissionId}/result` | 본인 | 코드 채점 결과 (폴링) | ✅ |
| S3 | GET | `/submissions/{submissionId}` | 본인·교수 | 제출 상세 | ✅ |
| S4 | GET | `/live-quizzes/{liveQuizId}/submissions` | 교수 | 학생별 제출 목록 | ✅ |
| S5 | GET | `/live-quizzes/{liveQuizId}/results` | 교수 | 결과 집계 | ✅ |
| S6 | GET | `/live-quizzes/{liveQuizId}/submissions/me` | 학생 | 내 제출 결과 | ✅ |
| S7 | GET | `/submissions/{submissionId}/drawing` | 본인·교수 | 그림 이미지 | ✅ |
| S8 | PUT | `/submissions/{submissionId}/review` | 교수 | 그림 점수·코멘트 | ✅ |
| M1 | GET | `/live-sessions/{sessionId}/chat-messages` | 멤버 | 채팅 기록 | ✅ |
| R1 | GET | `/live-sessions/{sessionId}/replay` | 멤버 | 다시보기 정보 | ✅ |
| R2 | POST | `/live-quizzes/{liveQuizId}/practice` | 학생 | 다시 풀기 | ✅ |
| R3 | GET | `/practice-runs/{practiceRunId}` | 본인 | 다시 풀기 실행 결과 (폴링) | ✅ |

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
  "triggerSec": 754,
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
- 라이브 방에서 한 번이라도 출제된 문제는 Q4 수정 · Q5 삭제 불가 (`409 QUESTION_ALREADY_USED`). 다시보기 · 제출 기록이 그 문제를 가리키기 때문
- `triggerSec`(선택, 0 이상 정수): 라이브 방에서 영상의 이 위치(초)에 서버가 자동 출제한다. 없으면 자동 출제 안 함 (L6으로 직접 출제는 가능). 영상 길이를 알면 그보다 작아야 한다 (`INVALID_QUESTION_OPTION`). Q4에서 빼고 보내면 자동 출제가 해제된다
- 학생에게는 정답(`answerIndex`)과 비공개 테스트케이스를 뺀 형식으로 보낸다

### 수업 응답 (C1 ~ C4)

- `activeSessionId`: 수업의 진행 중인(종료되지 않은, 대기 `WAITING` 포함) 라이브 방 ID, 없으면 `null`. 학생은 수업 목록에서 바로 방에 입장한다

### 영상 API

V1 업로드 `multipart/form-data`: `courseId`(필수, 내가 만든 수업), `file`(영상 파일), `title`(필수, 255자 이하), `description`(선택, 1000자 이하) → `202 { "videoId": 7, "status": "PENDING" }`

- 서버가 ffprobe로 열어 영상 스트림이 있는지 확인한다. 읽을 수 없거나 아래 형식이 아니면 `400 UNSUPPORTED_VIDEO_FORMAT`
  - 받는 형식: mp4 · mov, mkv · webm, avi, wmv(asf), flv, mpeg-ts, mpeg-ps, ogg
  - HLS 재생목록 · concat 목록처럼 다른 파일을 참조하는 형식은 받지 않는다 (서버 파일을 읽게 하는 공격 방지)
- 업로드되면 변환 대기열에 들어간다 (`PENDING` → `TRANSCODING` → `READY` / `FAILED`). 동시에 `video.transcode.max-concurrent`개씩 변환
- 화질: 1080p · 720p · 480p 중 원본 이하만 만든다 (세로 영상은 짧은 쪽 기준). 원본이 480p보다 작으면 원본 크기 하나
- 변환이 끝나면 원본은 지운다. 서버가 재시작되면 끝나지 않은 영상을 처음부터 다시 변환한다
- 영상 길이(`durationSec`)는 업로드할 때 읽어 둔다 → 문제의 `triggerSec` 검사, 라이브 방 영상 끝 자동 종료에 사용

| API | 응답 |
| --- | --- |
| V2 목록 | `[{ videoId, title, status, durationSec, createdAt }]` 최신순 |
| V3 상세 | `{ videoId, courseId, title, description, status, durationSec, renditions, hlsUrl, failureReason, createdAt }` |
| V4 상태 | `{ videoId, status, progress, failureReason }` (`progress` 0~100, 3초마다 폴링) |

- `durationSec` · `renditions` · `hlsUrl`은 `READY`일 때만, `failureReason`은 `FAILED`일 때만 값이 있다
- V5 삭제: 라이브 방에 사용된 영상은 `409 VIDEO_IN_USE`. 영상에 등록된 문제도 함께 삭제. 변환 중이면 변환을 멈추고 삭제
- V6 HLS: `hlsUrl`(`/api/v1/videos/{videoId}/hls/master.m3u8`)부터 플레이어가 `{화질}/index.m3u8` → `{화질}/seg_00000.ts` 순으로 요청한다
  - 시청 권한: 수업의 교수, 또는 이 영상으로 라이브 방이 시작된(진행 중 · 종료) 수업의 학생. 대기(`WAITING`) 중에는 학생이 미리 볼 수 없다
  - 인증: hls.js의 `xhrSetup`으로 요청마다 `Authorization` 헤더를 붙인다

### 라이브 방 생성 (L1)

```json
{ "videoId": 3, "scheduledStartAt": "2026-12-08T01:00:00Z" }
```

- 수업은 영상이 속한 수업으로 정해진다 (해당 수업을 만든 교수만 가능). 없는 영상 `404`, 내 수업의 영상이 아니면 `403`
- `scheduledStartAt`(선택): 예약 시작 시각. 그 시각에 서버가 수업을 시작한다 (`SESSION_STARTED`). 현재보다 미래여야 한다 (`INVALID_REQUEST`)
- 예약했어도 교수가 L4로 먼저 시작할 수 있고, 시작 전에 L8로 취소(종료)할 수 있다
- L1 · L2 응답과 L3 스냅샷에 `scheduledStartAt`이 포함된다 (대기 화면 카운트다운용, 예약 안 했으면 `null`)

### 답안 제출 · 결과 (S1 ~ S8)

S1 `POST /live-quizzes/{liveQuizId}/submissions` (학생)

| 유형 | 요청 | 응답 |
| --- | --- | --- |
| 객관식 | JSON `{ "choiceIndex": 2 }` | `201 { submissionId, status: DONE, correct, submittedAt }` |
| 코드 | JSON `{ "language": "PYTHON", "sourceCode": "..." }` | `202 { submissionId, status: PENDING, submittedAt }` → S2 폴링 |
| 그림 | multipart `image` (PNG, 5MB 이하) | `201 { submissionId, status: DONE, submittedAt }` |

- 마감 전까지 여러 번 제출 가능, 학생의 마지막 제출이 최종. 마감 판단은 서버가 요청을 받은 시각 기준
- 마감됨: `409 QUIZ_CLOSED`, 허용하지 않은 언어: `UNSUPPORTED_LANGUAGE`, 유형에 맞지 않는 요청 · 보기 범위 초과 · PNG 아님: `INVALID_REQUEST`, 수업 학생이 아님: `FORBIDDEN`
- 코드 채점은 라이브 우선순위로 처리 (다시 풀기보다 먼저). 서버가 재시작되면 채점이 끝나지 않은 제출을 다시 채점한다
- 채점기 자체 오류면 `status: DONE`, `verdict: null`, `compileMessage`에 안내 문구 (학생은 다시 제출)

| API | 권한 | 내용 |
| --- | --- | --- |
| S2 `GET /submissions/{id}/result` | 본인 | `{ submissionId, status, result }`, `result`는 R3와 같은 형식, DONE 전에는 `null`. 코드 제출만 (그 외 `INVALID_REQUEST`) |
| S3 `GET /submissions/{id}` | 본인 · 교수 | `{ submissionId, liveQuizId, studentId, studentName, type, status, submittedAt, code \| mcq \| drawing }` (유형에 맞는 것 하나) |
| S4 `GET /live-quizzes/{id}/submissions` | 교수 | 학생마다 마지막 제출 1건 `[{ submissionId, studentId, studentName, submittedAt, status, correct, verdict, score }]` |
| S5 `GET /live-quizzes/{id}/results` | 교수 | 학생별 마지막 제출 기준 집계, 마감 전에도 가능 |
| S6 `GET /live-quizzes/{id}/submissions/me` | 학생 | S3 형식 (내 마지막 제출), 없으면 `404` |
| S7 `GET /submissions/{id}/drawing` | 본인 · 교수 | `image/png` |
| S8 `PUT /submissions/{id}/review` | 교수 | `{ score, comment }` → S3의 `drawing` 형식. 그림 제출만, `score`는 0 ~ `maxScore`, 다시 하면 덮어씀 |

- S3 `code`: `{ language, sourceCode, verdict, compileMessage, passedCount, totalCount, testCaseResults }`, 비공개 테스트 케이스의 `actualOutput`은 `null`
- S3 `mcq`: `{ choiceIndex, correct }`, `drawing`: `{ imageUrl, score, comment, reviewedAt }` (채점 전이면 점수 · 코멘트 `null`)
- S5 객관식: `correctCount`, `correctRate`, `choiceCounts`(보기별 선택 수) / 코드: `correctCount`(ACCEPTED 수), `correctRate`, `verdictCounts` / 그림: `reviewedCount`, `averageScore`(채점한 것만, 없으면 생략)

### 다시보기

R1 `GET /live-sessions/{sessionId}/replay` (멤버)

```json
{
  "sessionId": 12,
  "videoId": 7,
  "videoTitle": "3주차 자료구조",
  "hlsUrl": "/api/v1/videos/7/hls/master.m3u8",
  "endedAt": "2026-11-24T08:00:00Z",
  "quizzes": [
    { "liveQuizId": 31, "positionSec": 754.2, "question": { "...": "학생용 문제 형식" } }
  ]
}
```

- 끝난(`ENDED`) 방만 가능, 아니면 `403 REPLAY_NOT_AVAILABLE`
- `quizzes`: 라이브 때 출제된 퀴즈를 영상 위치(`positionSec`) 순으로. 다시보기 중 이 위치에 오면 문제를 띄운다
- 영상은 `hlsUrl`로 재생 (V6, 끝난 방의 학생은 시청 가능). 채팅은 M1을 `afterId` 없이 처음부터 읽는다

R2 `POST /live-quizzes/{liveQuizId}/practice` (학생)

- 객관식: `{ "choiceIndex": 1 }` → `200 { "correct": false }`. 보기 범위를 벗어나면 `INVALID_REQUEST`
- 연습이라 저장하지 않고 라이브 결과 · 집계에 영향 없음
- 끝나지 않은 방: `REPLAY_NOT_AVAILABLE`, 교수 · 다른 수업 학생: `FORBIDDEN`
- 그림 문제: `INVALID_REQUEST` (화면에서 그려보기만)
- 코드: `{ "language": "PYTHON", "sourceCode": "..." }` → `202 { "practiceRunId": "uuid" }`, 결과는 R3 폴링
  - 문제에서 허용하지 않은 언어: `UNSUPPORTED_LANGUAGE`, 코드가 비었거나 64KB 초과: `INVALID_REQUEST`
  - 사용자당 1분에 5회 (`429 TOO_MANY_REQUESTS`). 라이브 채점이 연습보다 먼저 처리된다

R3 `GET /practice-runs/{practiceRunId}` (본인) → `{ "practiceRunId", "status", "result" }`

- `status`: `PENDING` → `RUNNING` → `DONE`, `DONE`이 될 때까지 `result`는 `null` (1초마다 폴링)
- `result`: `{ verdict, compileMessage, passedCount, totalCount, testCaseResults: [{ index, sample, verdict, timeMs, actualOutput }] }`
  - `verdict`: 모두 통과하면 `ACCEPTED`, 아니면 처음 틀린 테스트 케이스의 결과
  - `COMPILE_ERROR`면 `compileMessage`에 컴파일러 메시지, `testCaseResults`는 빈 배열
  - `actualOutput`: 공개(sample) 테스트 케이스만 값이 있고 비공개는 `null`
  - 출력 비교는 줄 끝 공백과 끝의 빈 줄을 무시한다
- 다른 사람의 실행 · 없는 실행 · 끝나고 10분 지난 실행: `404`. 서버 재시작 시 사라진다
- 실행기 오류(샌드박스 고장)면 `500 INTERNAL_SERVER_ERROR`

### 코드 실행기

S2(라이브 채점)와 R2 · R3(다시 풀기)가 같이 쓴다 (`domain/judge`)

- 운영은 isolate(IOI 샌드박스)로 격리 실행: 제출마다 별도 사용자 · 네임스페이스, 네트워크 차단, cgroup으로 CPU 시간 · 메모리 · 프로세스 수 · 파일 크기 제한
- 언어: Python(`Main.py`), C(`main.c`, `gcc -O2 -std=gnu11 -lm`), Java(`Main.java`, `public class Main`)
- 제한은 언어별 서버 설정 (`judge.limits.*`, 기본 C 1초 · Python 3초 · Java 3초, 메모리 256 · 256 · 512MB)
- 대기열: `judge.max-concurrent`개씩 채점, 라이브 제출(`LIVE`)이 연습(`PRACTICE`)보다 먼저
- 사용: `judgeQueue.submit(JudgeRequest, JudgePriority.LIVE, onStart)` → `CompletableFuture<JudgeResult>`

## WebSocket (STOMP)

- 연결: `/ws` (SockJS + STOMP), CONNECT 프레임에서 JWT 인증
- 교수의 제어 명령(시작, 재생, 출제, 마감, 종료)은 REST로 보내고, 서버가 상태를 바꾼 뒤 이벤트로 알린다
- 예약 시작(L1 `scheduledStartAt`) 또는 수업 시작(L4) 뒤에는 서버가 자동으로 진행하므로 교수가 아무것도 하지 않아도 된다 (아래 "자동 진행")

| Destination | 방향 | 설명 |
| --- | --- | --- |
| `/topic/live-sessions.{sessionId}` | 구독 | 방 상태, 재생, 퀴즈 이벤트 |
| `/topic/live-sessions.{sessionId}.chat` | 구독 | 채팅 메시지 |
| `/app/live-sessions/{sessionId}/chat` | 전송 | 채팅 보내기 (500자 이하) |
| `/user/queue/errors` | 구독 | 내가 보낸 요청의 에러 |

- 구독 주소는 `/` 대신 `.`으로 구분한다. RabbitMQ STOMP는 `/topic/` 뒤에 `/`가 더 있으면 `Invalid destination`으로 거부한다
- 방 이벤트 · 채팅 구독은 해당 수업의 멤버만 가능. 아니면 `/user/queue/errors`로 `FORBIDDEN`(방이 없으면 `NOT_FOUND`)이 오고 구독되지 않는다
- 와일드카드(`*`, `#`) 구독, 위 표에 없는 주소 구독, `/app/**` 외의 주소로 SEND는 `FORBIDDEN`

### 채팅

보내기 `SEND /app/live-sessions/{sessionId}/chat` → `{ "content": "질문 있습니다" }`

받기 `/topic/live-sessions.{sessionId}.chat` (M1 메시지 형식과 같음)

```json
{
  "messageId": 501,
  "sessionId": 12,
  "senderId": 5,
  "senderName": "홍길동",
  "senderRole": "STUDENT",
  "content": "질문 있습니다",
  "sentAt": "2026-11-24T07:05:00.000Z"
}
```

- 수업 멤버(교수 · 학생)만 보낼 수 있고, 서버가 DB에 저장한 뒤 방 전체에 보낸다 (보낸 사람도 받는다)
- 에러는 보낸 사람의 `/user/queue/errors`로 온다
  - 비었거나 500자 초과: `INVALID_REQUEST` (길이는 JS `length`와 같은 UTF-16 기준, 이모지는 2자)
  - 종료된 방: `INVALID_SESSION_STATE`
  - 멤버 아님: `FORBIDDEN`, 없는 방: `NOT_FOUND`
- 한 연결에서 보낸 메시지는 보낸 순서대로 처리 · 전송된다

M1 `GET /live-sessions/{sessionId}/chat-messages?afterId=&size=` → `{ "messages": [...], "hasNext": false }`

- 오래된 순. `afterId` 없으면 처음부터, `size` 기본 50 (1~100, 벗어나면 `INVALID_REQUEST`)
- 라이브 재접속: 마지막으로 받은 `messageId`를 `afterId`로 넣어 놓친 메시지를 받는다. `hasNext`면 마지막 `messageId`로 이어서 요청
- 종료된 방도 읽을 수 있다 (다시보기)
- 입장 순서: 채팅 구독 → M1로 기록 조회 → 겹친 메시지는 `messageId`로 중복 제거

### 방 이벤트

모든 이벤트는 같은 형식으로 감싼다. `status`는 이벤트가 반영된 뒤의 방 상태

```json
{
  "type": "PLAYBACK",
  "sessionId": 12,
  "status": "PLAYING",
  "serverTime": "2026-11-24T07:20:00.000Z",
  "payload": { "playing": true, "positionSec": 600.0, "positionUpdatedAt": "2026-11-24T07:20:00.000Z" }
}
```

| 이벤트 | 발생 시점 | payload |
| --- | --- | --- |
| `SESSION_STARTED` | L4 수업 시작, 예약 시작 시각 도달 | `startedAt`, `playback` |
| `PLAYBACK` | L5 재생 제어, 퀴즈 마감 뒤 자동 재생 | `playing`, `positionSec`, `positionUpdatedAt` |
| `QUIZ_OPENED` | L6 퀴즈 출제, 출제 위치 도달 | `liveQuizId`, `question`(학생용 문제 형식), `deadlineAt`, `playback` |
| `QUIZ_CLOSED` | 제한 시간 종료, L7, L8 | `liveQuizId`, `closedAt`, `reason`(`TIMEOUT` / `MANUAL`) |
| `SESSION_ENDED` | L8 수업 종료, 영상 끝 도달 | `endedAt` |

- L8로 진행 중인 퀴즈가 함께 마감되면 `QUIZ_CLOSED`(`reason: MANUAL`) → `SESSION_ENDED` 순으로 오고, 둘 다 `status`는 `ENDED`
- 자동 이벤트도 형식은 같다. 클라이언트는 누가 일으켰는지 구분하지 않고 이벤트대로 화면을 맞추면 된다
- 재생 위치: `playing`이면 현재 위치 = `positionSec` + (서버 현재 시각 − `positionUpdatedAt`). 서버 현재 시각 = 내 시각 + offset (T1)

### 자동 진행

방을 만들 때 `scheduledStartAt`을 넣으면 그 시각에 시작하고, 시작되면 서버가 영상 시간에 맞춰 아래를 반복한다. 교수는 아무것도 하지 않아도 된다

1. 재생 중 영상이 다음 문제의 `triggerSec`에 도달하면 그 위치에서 멈추고 출제 (`QUIZ_OPENED`, `playback.positionSec` = `triggerSec`)
2. `deadlineAt`에 마감 (`QUIZ_CLOSED`, `reason: TIMEOUT`)
3. 3초 뒤(`live.quiz-resume-delay-sec`) 멈춘 위치부터 이어서 재생 (`PLAYBACK`)
4. 출제할 문제가 더 없으면 영상 끝(영상 길이)에서 수업 종료 (`SESSION_ENDED`)

- 같은 위치에 문제가 여러 개면 문제 ID 순으로 하나씩 출제한다
- 한 방에서 이미 출제된 문제는 다시 자동 출제하지 않는다 (L6으로 직접 낸 문제 포함)
- 교수가 직접 제어하면 그 상태를 기준으로 이어간다
  - L5 PAUSE: 자동 진행 멈춤, PLAY하면 다시 진행
  - L5 SEEK으로 건너뛴 위치의 문제는 출제하지 않는다
  - L7 조기 마감 뒤에도 3초 뒤 이어서 재생. 마감 뒤 교수가 SEEK · PAUSE 하면 자동 재생하지 않고 교수의 PLAY를 기다린다
- 영상 길이를 모르면(영상 변환에서 아직 기록 안 함) 자동 종료하지 않으므로 L8로 끝낸다
- 서버가 재시작되면 진행 중인 방을 다시 예약한다 (시각이 이미 지났으면 바로 처리)

## 폴링

| API | 용도 | 주기 | 멈추는 조건 |
| --- | --- | --- | --- |
| V4 | 영상 변환 진행 상황 | 3초 | `READY` 또는 `FAILED` |
| S2 | 라이브 코드 채점 결과 | 1초 | `DONE` |
| R3 | 다시 풀기 코드 실행 결과 | 1초 | `DONE` |
