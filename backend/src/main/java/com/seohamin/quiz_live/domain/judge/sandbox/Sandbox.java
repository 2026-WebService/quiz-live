package com.seohamin.quiz_live.domain.judge.sandbox;

import java.nio.file.Path;

/**
 * 코드를 격리해서 실행하는 환경
 * 채점 스레드 하나가 slot 하나를 맡아서 open → run(여러 번) → close 순으로 쓴다
 */
public interface Sandbox {

    /**
     * 비어 있는 작업 폴더를 준비한다
     * @return 호스트에서 본 작업 폴더 (여기에 소스 · 입력 파일을 넣는다)
     */
    Path open(int slot);

    SandboxResult run(int slot, SandboxCommand command);

    void close(int slot);
}
