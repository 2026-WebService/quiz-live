# Frontend Backend Integration Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 기존 프런트의 인증·강의·문제 화면을 실제 백엔드 API에 연결하고 라이브 수업 정보를 서버에서 읽는다.

**Architecture:** `api/client.ts`가 JWT 보관·재발급·공통 오류를 처리한다. `api/api.ts`가 화면별 REST 호출을 담당한다. `App`이 Google ID 토큰 로그인과 현재 사용자/역할 선택을 관리하고, 기존 페이지는 실제 API 함수를 사용한다.

**Tech Stack:** React 19, TypeScript, Vite, Vitest, Spring Boot REST.

**Spec:** `docs/frontend-api-contract.md`

## Global Constraints

- `client_secret`은 브라우저 번들에 넣지 않는다. 프런트에는 공개 `client_id`만 환경 변수로 전달한다.
- 백엔드 계약의 `Course.activeSessionId`, `VideoSummary.durationSec | null`, `SessionStatus`를 그대로 사용한다.
- 현재 화면에 없는 라이브 퀴즈·채팅 전체 UI는 이 변경에서 새로 만들지 않는다. 라이브 방 입장은 서버 스냅샷 확인까지 연결한다.
- 사용자가 직접 커밋하므로 커밋하지 않는다.

## Review Focus

- 만료된 액세스 토큰에서 재발급과 리프레시 토큰 교체가 함께 일어나는가.
- 재발급 실패 후 잘못된 사용자 화면이 남지 않는가.
- 강의 목록 실패가 영구 로딩으로 보이지 않는가.
- 강의 `activeSessionId`가 없는 학생 화면에 가짜 라이브가 표시되지 않는가.
- 문제 생성의 CODE 입력이 테스트용 고정값을 전송하지 않는가.

### Task 1: API 클라이언트와 인증

**Files:** `frontend/src/api/client.ts`, `frontend/src/api/auth.ts`, `frontend/src/api/client.test.ts`, `frontend/src/App.tsx`, `frontend/.env.example`, `frontend/src/types.ts`.

**Interfaces:** `request<T>(path, init?)`, `loginWithGoogle(idToken)`, `selectRole(role)`, `getMe()`, `logout()`, 토큰 저장·알림.

- [x] 실패 테스트: Bearer 요청, 401 재발급, 실패 시 로그아웃, 로그인 응답 사용.
- [x] 테스트 실패 확인.
- [x] 클라이언트·인증·Google 버튼·사용자 복원 구현.
- [x] 테스트 통과 확인.

### Task 2: 강의와 라이브 정보

**Files:** `frontend/src/api/api.ts`, `frontend/src/api/api.test.ts`, `frontend/src/pages/CourseListPage.tsx`, `frontend/src/pages/CourseDetailPage.tsx`, `frontend/src/components/StudentLivePanel.tsx`.

**Interfaces:** C1~C5, L3 기본 조회를 실제 호출로 제공한다.

- [x] 실패 테스트: C2/C3/C5 경로·응답, 학생의 `activeSessionId` 조회, 오류 화면.
- [x] 테스트 실패 확인.
- [x] 페이지 API 교체, 라이브 정보·상태 스냅샷 연결.
- [x] 테스트 통과 확인.

### Task 3: 영상·문제 관리와 전체 확인

**Files:** `frontend/src/pages/QuestionManagePage.tsx`, `frontend/src/api/api.ts`, 기존 mock 관련 파일과 테스트.

**Interfaces:** V2, Q1/Q2/Q5 실제 API 호출.

- [x] 실패 테스트: 영상 목록, 문제 조회·생성·삭제의 경로·본문 및 CODE 사용자 입력.
- [x] 테스트 실패 확인.
- [x] mock 제거, 영상·문제 관리 연결 및 오류 처리.
- [x] 테스트, 린트, 빌드 실행.

## Decision record

- 기존 프런트에 라이브 방 본문 UI가 없어 이번 연결은 홈의 실제 방 표시와 스냅샷 입장으로 한정한다. 이후 라이브 재생·퀴즈·채팅은 별도 화면 작업이 필요하다.
