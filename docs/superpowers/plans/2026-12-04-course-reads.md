# Course Reads Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task by task.

**Goal:** Implement C2, C3, C5 in the backend and current frontend preview.

**Architecture:** JPA queries feed guarded service reads; React mock functions mirror the routes and feed a detail page.

**Tech Stack:** Spring Boot 4, JPA, React 19, TypeScript, Vitest.

**Spec:** `docs/superpowers/specs/2026-12-04-course-reads-design.md`

## Global Constraints

- API prefix `/api/v1`; no new dependencies; preserve C1/C4 and question management.

## Review Focus

- Role filtering, outsider 403, missing course 404, empty lists, newly created mock course navigation.

### Task 1: Backend reads

- [x] Write API tests for C2 filtering, C3 membership, C5 ownership, and empty lists.
- [x] Run tests to observe missing-route failures.
- [x] Add repository queries, response DTO, service methods, and GET routes.
- [x] Run course and API tests.

### Task 2: Frontend detail flow

- [x] Write tests for detail and member display, routing, and newly created courses.
- [x] Run tests to observe failures.
- [x] Add mock read functions, route, detail page, and list navigation.
- [x] Run frontend tests, type check, lint, and build.

### Task 3: Documentation and verification

- [x] Update API status and response examples.
- [x] Review diff and run final verification.
