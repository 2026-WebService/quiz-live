package com.seohamin.quiz_live.domain.judge.config;

import com.seohamin.quiz_live.domain.question.entity.Language;
import lombok.Getter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 코드 실행기 설정 (application.yaml의 judge.*), 값이 없으면 기본값을 쓴다
 */
@Component
@Getter
public class JudgeProperties {

    // isolate: 격리 실행 (운영), local: 격리 없이 바로 실행 (맥 개발용, 운영 금지)
    private final String runner;

    private final String isolatePath;
    // isolate 박스 번호 시작값 (start ~ start + maxConcurrent - 1 을 쓴다)
    private final int boxIdStart;
    // 동시에 채점할 수 (나머지는 대기열)
    private final int maxConcurrent;

    // 실행 파일 경로 (isolate 안에서는 /etc가 안 보이므로 시작할 때 실제 경로로 바꿔서 쓴다)
    private final String python3Path;
    private final String gccPath;
    private final String javacPath;
    private final String javaPath;

    // 컴파일 제한
    private final double compileTimeSec;
    private final int compileMemoryMb;

    // 출력 파일 크기 제한 (프로그램이 만드는 파일 하나당)
    private final int outputLimitKb;

    // 언어별 실행 제한 (테스트 케이스 하나당)
    private final Map<Language, Limit> limits;

    public JudgeProperties(
            @Value("${judge.runner:isolate}") final String runner,
            @Value("${judge.isolate-path:isolate}") final String isolatePath,
            @Value("${judge.box-id-start:100}") final int boxIdStart,
            @Value("${judge.max-concurrent:2}") final int maxConcurrent,
            @Value("${judge.paths.python3:/usr/bin/python3}") final String python3Path,
            @Value("${judge.paths.gcc:/usr/bin/gcc}") final String gccPath,
            @Value("${judge.paths.javac:/usr/bin/javac}") final String javacPath,
            @Value("${judge.paths.java:/usr/bin/java}") final String javaPath,
            @Value("${judge.compile.time-sec:10}") final double compileTimeSec,
            @Value("${judge.compile.memory-mb:512}") final int compileMemoryMb,
            @Value("${judge.output-limit-kb:16384}") final int outputLimitKb,
            @Value("${judge.limits.python.time-sec:3}") final double pythonTimeSec,
            @Value("${judge.limits.python.memory-mb:256}") final int pythonMemoryMb,
            @Value("${judge.limits.c.time-sec:1}") final double cTimeSec,
            @Value("${judge.limits.c.memory-mb:256}") final int cMemoryMb,
            @Value("${judge.limits.java.time-sec:3}") final double javaTimeSec,
            @Value("${judge.limits.java.memory-mb:512}") final int javaMemoryMb
    ) {
        if (!"isolate".equals(runner) && !"local".equals(runner)) {
            throw new IllegalArgumentException("judge.runner는 isolate 또는 local이어야 합니다: " + runner);
        }
        if (maxConcurrent < 1) {
            throw new IllegalArgumentException("judge.max-concurrent는 1 이상이어야 합니다.");
        }

        this.runner = runner;
        this.isolatePath = isolatePath;
        this.boxIdStart = boxIdStart;
        this.maxConcurrent = maxConcurrent;
        this.python3Path = python3Path;
        this.gccPath = gccPath;
        this.javacPath = javacPath;
        this.javaPath = javaPath;
        this.compileTimeSec = compileTimeSec;
        this.compileMemoryMb = compileMemoryMb;
        this.outputLimitKb = outputLimitKb;
        this.limits = Map.of(
                Language.PYTHON, new Limit(pythonTimeSec, pythonMemoryMb),
                Language.C, new Limit(cTimeSec, cMemoryMb),
                Language.JAVA, new Limit(javaTimeSec, javaMemoryMb)
        );
    }

    public boolean isIsolate() {
        return "isolate".equals(runner);
    }

    public Limit limitOf(final Language language) {
        return limits.get(language);
    }

    /**
     * @param timeSec CPU 시간 제한
     * @param memoryMb 메모리 제한
     */
    public record Limit(double timeSec, int memoryMb) {
    }
}
