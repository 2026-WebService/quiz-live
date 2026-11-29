# Git 협업 규칙

## 브랜치

| 브랜치 | 용도 |
| --- | --- |
| `main` | 검증된 코드. Vercel이 이 브랜치를 자동 배포한다 |
| `develop` | 기능을 모으는 통합 브랜치. 모든 PR은 여기로 보낸다 |
| `feature/*` | 기능 개발 브랜치. 예: `feature/question-crud`, `feature/live-session` |

## 작업 순서

1. Organization 저장소(`2026-WebService/quiz-live`)를 각자 계정으로 Fork 한다
2. Fork한 저장소를 Clone 하고, Organization 저장소를 `upstream`으로 등록한다
   ```bash
   git clone https://github.com/<내 계정>/quiz-live.git
   cd quiz-live
   git remote add upstream https://github.com/2026-WebService/quiz-live.git
   ```
3. 작업 전에 `upstream/develop`을 받아 `feature/*` 브랜치를 만든다
   ```bash
   git fetch upstream
   git switch -c feature/<기능명> upstream/develop
   ```
4. 작업 후 Commit 하고 내 Fork에 Push 한다
5. Organization 저장소의 `develop` 브랜치로 Pull Request를 만든다
6. 상대 팀원이 코드를 리뷰한다. 리뷰가 끝나기 전에는 Merge 하지 않는다
7. `develop`에서 정상 동작을 확인하면 `develop` → `main` PR로 반영한다

## Commit 메시지

형식: `type: 작업 내용`

| type | 의미 |
| --- | --- |
| `feat` | 기능 추가 |
| `fix` | 오류 수정 |
| `docs` | 문서 작성 |
| `refactor` | 코드 개선 |
| `test` | 테스트 |
| `chore` | 설정 작업 |

예: `feat: 문제 CRUD API 구현`

## PR 리뷰 기준

- 팀 컨벤션(final 변수, 계층 간 DTO 사용, 엔티티 Setter 금지, 시간은 Instant)을 지켰는지
- 요청 값 검증과 권한 확인이 빠지지 않았는지
- 테스트가 통과하는지
