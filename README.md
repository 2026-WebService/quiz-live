# Quiz Live

교수가 강의 영상으로 '라이브 수업 방'을 열면 학생들의 재생 위치를 교수 화면에 맞추고, 영상 중간에 객관식·코드 실행·그림 문제를 내서 바로 채점하는 강의 플랫폼입니다.

## URL

| 구분 | 주소 |
| --- | --- |
| Frontend (Vercel) | https://quiz-live-wheat.vercel.app/ |
| Backend (Render) | https://test.seohamin.com |
| Swagger UI (로컬) | http://localhost:50202/api/swagger |

## 폴더 구조

```
quiz-live/
├─ frontend/   React 19 + TypeScript + Vite
├─ backend/    Spring Boot 4 + JPA + MariaDB
└─ docs/       ERD, API 명세, Git 협업 규칙
```

## 실행 방법

### Backend

필요: Java 25, MariaDB, Redis, RabbitMQ (STOMP 플러그인)

1. MariaDB에 데이터베이스와 계정을 만든다
   ```sql
   CREATE DATABASE quiz_live;
   CREATE USER 'quiz_live'@'localhost' IDENTIFIED BY '<비밀번호>';
   GRANT ALL ON quiz_live.* TO 'quiz_live'@'localhost';
   ```
2. RabbitMQ를 실행하고 STOMP 플러그인을 켠다 (WebSocket 메시지 브로커로 사용)
   ```bash
   docker run -d --name quiz-live-rabbitmq \
     -p 61613:61613 -p 15672:15672 \
     -e RABBITMQ_DEFAULT_USER=quiz_live \
     -e RABBITMQ_DEFAULT_PASS=<비밀번호> \
     rabbitmq:4-management
   docker exec quiz-live-rabbitmq rabbitmq-plugins enable rabbitmq_stomp
   ```
   - 61613은 STOMP 포트, 15672는 관리 화면(http://localhost:15672) 포트
   - 기본 계정 `guest`는 localhost에서만 접속되므로 계정을 따로 만든다
   - 컨테이너를 지우고 새로 만들면 플러그인을 다시 켜야 한다
3. Redis를 실행한다 (refresh token 저장에 사용)
   ```bash
   docker run -d --name quiz-live-redis \
     -p 6379:6379 \
     redis:7 redis-server --requirepass <비밀번호>
   ```
4. `backend/src/main/resources/application-example.yaml`을 같은 폴더에 `application.yaml`로 복사하고 DB 비밀번호, JWT 키, Redis 비밀번호(`spring.data.redis.password`), RabbitMQ 계정(`stomp.relay`)을 채운다
5. 서버 실행
   ```bash
   cd backend
   ./gradlew bootRun
   ```
6. 테스트 실행 (H2 사용, MariaDB 필요 없음)
   ```bash
   ./gradlew test
   ```

### Frontend

필요: Node.js 20.19 이상

```bash
cd frontend
npm install
npm run dev
```

http://localhost:5173 에서 확인할 수 있습니다. 프런트는 `/api/v1` 요청을 로컬 백엔드(`localhost:50202`)로 전달합니다. Google 로그인에는 `frontend/.env.local`의 `VITE_GOOGLE_CLIENT_ID`가 필요하며, 백엔드 `google.client-id`와 같은 값을 사용해야 합니다. `client_secret`은 프런트에 넣지 않습니다.

Vercel 프로덕션 빌드는 `frontend/.env.production`의 공개 Google 웹 클라이언트 ID와 `https://test.seohamin.com/api/v1` 주소를 사용합니다. 배포 프로젝트의 Root Directory는 `frontend`여야 하며, 파일 변경을 반영하려면 새 배포가 필요합니다. Google Cloud OAuth 웹 클라이언트의 승인된 JavaScript 원본에 `https://quiz-live-wheat.vercel.app`을 등록하고, 운영 백엔드의 `cors.allowed-origins`에도 같은 원본을 허용해야 실제 로그인이 됩니다. 2026-12-09 확인 결과 운영 백엔드는 이 원본의 CORS 사전 요청에 `403 Invalid CORS request`를 반환했습니다. Google 클라이언트 시크릿은 배포 환경 변수나 프런트 코드에 넣지 않습니다.

연동 확인: 백엔드 실행 후 `http://localhost:50202/api/v1/time`의 `serverTime` 응답을 확인하고, 프런트에서 Google 로그인 → 역할 선택 → 강의 목록/생성/참여/상세 → 참여 학생 또는 영상 업로드·문제 관리 → 라이브·제출·채팅 → 종료·다시보기를 순서대로 확인합니다. 브라우저 개발자 도구 Network에서 `/api/v1/...` 및 `/ws/...` 요청의 상태 코드와 응답을 검사합니다.

## 담당 기능

| 팀원 | 담당 |
| --- | --- |
| 서하민 ([ggm77](https://github.com/ggm77)) | 인증·사용자, 라이브 방과 동기 재생, WebSocket, 채팅, 다시보기, 공통 예외 처리 |
| 박찬 ([underground-man](https://github.com/underground-man)) | 수업, 영상 업로드와 HLS 변환, 문제, 제출과 채점 |

## 문서

- [ERD](docs/erd.png)
- [API 명세](docs/api-spec.md)
- [Git 협업 규칙](docs/git-workflow.md)
