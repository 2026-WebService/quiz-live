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

필요: Java 25, MariaDB

1. MariaDB에 데이터베이스와 계정을 만든다
   ```sql
   CREATE DATABASE quiz_live;
   CREATE USER 'quiz_live'@'localhost' IDENTIFIED BY '<비밀번호>';
   GRANT ALL ON quiz_live.* TO 'quiz_live'@'localhost';
   ```
2. `backend/src/main/resources/application-example.yaml`을 같은 폴더에 `application.yaml`로 복사하고 DB 비밀번호와 JWT 키를 채운다
3. 서버 실행
   ```bash
   cd backend
   ./gradlew bootRun
   ```
4. 테스트 실행 (H2 사용, MariaDB 필요 없음)
   ```bash
   ./gradlew test
   ```

로그인 기능을 붙이기 전까지는 API를 호출할 때 `X-User-Id` 헤더에 사용자 ID를 넣어야 합니다.

### Frontend

필요: Node.js 20.19 이상

```bash
cd frontend
npm install
npm run dev
```

http://localhost:5173 에서 확인할 수 있습니다. 지금은 Mock Data로 동작합니다.

## 담당 기능

| 팀원 | 담당 |
| --- | --- |
| 서하민 ([ggm77](https://github.com/ggm77)) | 인증·사용자, 라이브 방과 동기 재생, WebSocket, 채팅, 다시보기, 공통 예외 처리 |
| 박찬 ([underground-man](https://github.com/underground-man)) | 수업, 영상 업로드와 HLS 변환, 문제, 제출과 채점 |

## 문서

- [ERD](docs/erd.png)
- [API 명세](docs/api-spec.md)
- [Git 협업 규칙](docs/git-workflow.md)
