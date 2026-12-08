package com.seohamin.quiz_live.domain.judge.service;

import com.seohamin.quiz_live.domain.judge.config.JudgeProperties;
import com.seohamin.quiz_live.domain.judge.dto.JudgeRequest;
import com.seohamin.quiz_live.domain.judge.dto.JudgeResult;
import com.seohamin.quiz_live.domain.judge.dto.JudgeTestCase;
import com.seohamin.quiz_live.domain.judge.dto.TestCaseResult;
import com.seohamin.quiz_live.domain.judge.dto.Verdict;
import com.seohamin.quiz_live.domain.judge.sandbox.Sandbox;
import com.seohamin.quiz_live.domain.judge.sandbox.SandboxCommand;
import com.seohamin.quiz_live.domain.judge.sandbox.SandboxResult;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * 코드 하나를 채점한다: 컴파일 → 테스트 케이스마다 실행 → 출력 비교
 * 샌드박스 slot 하나를 쓰므로 같은 slot으로 동시에 부르면 안 된다 (JudgeQueue가 slot을 나눠 준다)
 */
@Component
@RequiredArgsConstructor
public class CodeJudge {

    // 결과에 남기는 실제 출력 · 컴파일 메시지 최대 길이
    private static final int OUTPUT_PREVIEW_MAX = 4096;
    private static final int COMPILE_MESSAGE_MAX = 8192;

    private static final String COMPILE_OUTPUT = "compile.txt";
    private static final String EMPTY_INPUT = "empty.txt";

    private final JudgeProperties properties;
    private final Sandbox sandbox;

    public JudgeResult judge(final int slot, final JudgeRequest request) {
        final LanguageSpec spec = LanguageSpec.of(request.language(), properties);
        final JudgeProperties.Limit limit = properties.limitOf(request.language());
        final int total = request.testCases().size();

        final Path dir = sandbox.open(slot);
        try {
            write(dir.resolve(spec.sourceFile()), request.sourceCode());

            if (spec.compileCommand() != null) {
                write(dir.resolve(EMPTY_INPUT), "");
                final SandboxResult compiled = sandbox.run(slot, new SandboxCommand(
                        spec.compileCommand(), EMPTY_INPUT, COMPILE_OUTPUT, null,
                        properties.getCompileTimeSec(), properties.getCompileMemoryMb(),
                        LanguageSpec.COMPILE_PROCESSES, spec.bindEtc()
                ));
                if (compiled.outcome() != SandboxResult.Outcome.OK) {
                    final String message = compiled.outcome() == SandboxResult.Outcome.TIME_LIMIT
                            ? "컴파일 시간이 초과되었습니다."
                            : read(dir.resolve(COMPILE_OUTPUT), COMPILE_MESSAGE_MAX).strip();
                    return JudgeResult.compileError(message, total);
                }
            }

            final List<TestCaseResult> results = new ArrayList<>();
            for (int i = 0; i < total; i++) {
                results.add(runTestCase(slot, dir, spec, limit, i, request.testCases().get(i)));
            }

            final int passed = (int) results.stream().filter(r -> r.verdict() == Verdict.ACCEPTED).count();
            final Verdict verdict = results.stream()
                    .map(TestCaseResult::verdict)
                    .filter(v -> v != Verdict.ACCEPTED)
                    .findFirst()
                    .orElse(Verdict.ACCEPTED);
            return new JudgeResult(verdict, null, passed, total, results);
        } finally {
            sandbox.close(slot);
        }
    }

    private TestCaseResult runTestCase(
            final int slot,
            final Path dir,
            final LanguageSpec spec,
            final JudgeProperties.Limit limit,
            final int index,
            final JudgeTestCase testCase
    ) {
        final String input = "in" + index + ".txt";
        final String output = "out" + index + ".txt";
        write(dir.resolve(input), testCase.input());

        final SandboxResult run = sandbox.run(slot, new SandboxCommand(
                spec.runCommand(), input, output, "err" + index + ".txt",
                limit.timeSec(), limit.memoryMb(), spec.runProcesses(), spec.bindEtc()
        ));

        final String actual = Files.exists(dir.resolve(output)) ? read(dir.resolve(output), Integer.MAX_VALUE) : "";
        final Verdict verdict = switch (run.outcome()) {
            case OK -> OutputComparator.matches(actual, testCase.expectedOutput()) ? Verdict.ACCEPTED : Verdict.WRONG_ANSWER;
            case TIME_LIMIT -> Verdict.TIME_LIMIT_EXCEEDED;
            case MEMORY_LIMIT -> Verdict.MEMORY_LIMIT_EXCEEDED;
            case RUNTIME_ERROR -> Verdict.RUNTIME_ERROR;
        };
        return new TestCaseResult(
                index + 1,
                testCase.sample(),
                verdict,
                run.timeMs(),
                // 비공개 테스트 케이스의 출력은 남기지 않는다 (정답 유출 방지)
                testCase.sample() ? truncate(actual, OUTPUT_PREVIEW_MAX) : null
        );
    }

    private static void write(final Path path, final String content) {
        try {
            Files.writeString(path, content == null ? "" : content, StandardCharsets.UTF_8);
        } catch (final IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    // 프로그램 출력은 UTF-8이 아닐 수 있으므로 깨진 바이트는 대체 문자로 읽는다
    private static String read(final Path path, final int maxChars) {
        try (InputStream in = Files.newInputStream(path)) {
            final String text = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPLACE)
                    .onUnmappableCharacter(CodingErrorAction.REPLACE)
                    .decode(java.nio.ByteBuffer.wrap(in.readAllBytes()))
                    .toString();
            return truncate(text, maxChars);
        } catch (final IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    private static String truncate(final String text, final int maxChars) {
        return text.length() > maxChars ? text.substring(0, maxChars) : text;
    }
}
