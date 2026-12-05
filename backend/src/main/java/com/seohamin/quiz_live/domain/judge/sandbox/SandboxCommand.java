package com.seohamin.quiz_live.domain.judge.sandbox;

import java.util.List;

/**
 * 샌드박스에서 실행할 명령
 * 파일 이름은 모두 작업 폴더 기준 (isolate에서는 /box)
 * @param stdinFile 표준 입력 파일
 * @param stdoutFile 표준 출력 파일
 * @param stderrFile 표준 에러 파일, null이면 표준 출력에 합친다
 * @param processes 최대 프로세스 · 스레드 수
 * @param bindEtc /etc를 읽기 전용으로 보이게 할지 (JDK 설정 파일이 /etc를 가리켜서 Java에 필요)
 */
public record SandboxCommand(
        List<String> command,
        String stdinFile,
        String stdoutFile,
        String stderrFile,
        double timeSec,
        int memoryMb,
        int processes,
        boolean bindEtc
) {
    public SandboxCommand {
        command = List.copyOf(command);
    }
}
