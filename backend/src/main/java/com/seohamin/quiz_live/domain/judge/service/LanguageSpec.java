package com.seohamin.quiz_live.domain.judge.service;

import com.seohamin.quiz_live.domain.judge.config.JudgeProperties;
import com.seohamin.quiz_live.domain.question.entity.Language;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/**
 * 언어별 소스 파일 이름 · 컴파일 · 실행 명령
 * @param compileCommand 컴파일이 필요 없으면 null
 * @param runProcesses 실행할 때 허용할 프로세스 · 스레드 수 (JVM은 스레드를 여러 개 쓴다)
 * @param bindEtc JDK는 설정 파일이 /etc를 가리켜서 /etc가 보여야 한다
 */
@Slf4j
record LanguageSpec(
        String sourceFile,
        List<String> compileCommand,
        List<String> runCommand,
        int runProcesses,
        boolean bindEtc
) {
    // 컴파일러는 하위 프로세스(cc1, as, ld)와 JVM 스레드를 쓴다
    static final int COMPILE_PROCESSES = 64;

    static LanguageSpec of(final Language language, final JudgeProperties properties) {
        final boolean isolate = properties.isIsolate();
        return switch (language) {
            case PYTHON -> new LanguageSpec(
                    "Main.py",
                    null,
                    List.of(binary(properties.getPython3Path(), isolate), "Main.py"),
                    8,
                    false
            );
            case C -> new LanguageSpec(
                    "main.c",
                    List.of(binary(properties.getGccPath(), isolate), "-O2", "-std=gnu11", "-o", "main", "main.c", "-lm"),
                    List.of("./main"),
                    1,
                    false
            );
            case JAVA -> {
                final int heapMb = Math.max(64, properties.limitOf(Language.JAVA).memoryMb() * 3 / 4);
                yield new LanguageSpec(
                        "Main.java",
                        List.of(binary(properties.getJavacPath(), isolate), "-J-Xmx384m", "-encoding", "UTF-8", "Main.java"),
                        List.of(binary(properties.getJavaPath(), isolate),
                                "-Xmx" + heapMb + "m", "-Xss64m", "-XX:+UseSerialGC", "-cp", ".", "Main"),
                        64,
                        true
                );
            }
        };
    }

    // isolate 안에서는 /etc/alternatives 같은 심볼릭 링크를 따라갈 수 없으므로 실제 경로를 쓴다
    private static String binary(final String path, final boolean isolate) {
        if (!isolate) {
            return path;
        }
        try {
            return Path.of(path).toRealPath().toString();
        } catch (final IOException ex) {
            log.warn("judge binary not found: {}", path);
            return path;
        }
    }
}
