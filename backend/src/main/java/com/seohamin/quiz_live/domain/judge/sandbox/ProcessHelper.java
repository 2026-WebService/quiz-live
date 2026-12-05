package com.seohamin.quiz_live.domain.judge.sandbox;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 짧은 외부 명령 실행 (isolate 호출용)
 * 출력은 작다고 가정하고 모두 읽는다
 */
final class ProcessHelper {

    private ProcessHelper() {
    }

    record Result(int exitCode, String stdout, String stderr, boolean timedOut) {
    }

    static Result run(final List<String> command, final long timeoutMillis) {
        final Process process;
        try {
            process = new ProcessBuilder(command)
                    .redirectInput(ProcessBuilder.Redirect.from(new File("/dev/null")))
                    .start();
        } catch (final IOException ex) {
            throw new SandboxException("실행할 수 없습니다: " + command.getFirst(), ex);
        }

        final StringBuilder stdout = new StringBuilder();
        final StringBuilder stderr = new StringBuilder();
        final Thread outReader = Thread.ofVirtual().start(() -> readAll(process.getInputStream(), stdout));
        final Thread errReader = Thread.ofVirtual().start(() -> readAll(process.getErrorStream(), stderr));
        try {
            final boolean finished = process.waitFor(timeoutMillis, TimeUnit.MILLISECONDS);
            if (!finished) {
                process.destroyForcibly();
                process.waitFor(5, TimeUnit.SECONDS);
            }
            outReader.join(2000);
            errReader.join(2000);
            return new Result(finished ? process.exitValue() : -1, stdout.toString(), stderr.toString(), !finished);
        } catch (final InterruptedException ex) {
            process.destroyForcibly();
            Thread.currentThread().interrupt();
            throw new SandboxException("실행이 중단되었습니다.", ex);
        }
    }

    private static void readAll(final InputStream stream, final StringBuilder target) {
        try (stream) {
            final String text = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            synchronized (target) {
                target.append(text);
            }
        } catch (final IOException ignored) {
            // 프로세스가 강제 종료되면 스트림이 닫힌다
        }
    }
}
