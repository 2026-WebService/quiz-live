package com.seohamin.quiz_live.domain.judge.sandbox;

import lombok.extern.slf4j.Slf4j;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

/**
 * 격리 없이 바로 실행 (맥 등 isolate를 쓸 수 없는 개발 환경용)
 * 학생 코드가 서버 권한으로 그대로 실행되므로 운영에서 절대 쓰면 안 된다
 * 시간 제한은 경과 시간으로 재고, 메모리 · 프로세스 제한은 하지 않는다
 */
@Slf4j
public class LocalSandbox implements Sandbox {

    private final Map<Integer, Path> workDirs = new ConcurrentHashMap<>();

    public LocalSandbox() {
        log.warn("judge.runner=local: 학생 코드를 격리 없이 실행합니다. 개발용이며 운영 서버에서 쓰면 안 됩니다.");
    }

    @Override
    public Path open(final int slot) {
        close(slot);
        try {
            final Path dir = Files.createTempDirectory("quiz-live-judge-" + slot + "-");
            workDirs.put(slot, dir);
            return dir;
        } catch (final IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    @Override
    public SandboxResult run(final int slot, final SandboxCommand cmd) {
        final Path dir = workDirs.get(slot);
        final ProcessBuilder builder = new ProcessBuilder(cmd.command())
                .directory(dir.toFile())
                .redirectInput(dir.resolve(cmd.stdinFile()).toFile())
                .redirectOutput(dir.resolve(cmd.stdoutFile()).toFile());
        if (cmd.stderrFile() == null) {
            builder.redirectErrorStream(true);
        } else {
            builder.redirectError(dir.resolve(cmd.stderrFile()).toFile());
        }

        final long start = System.nanoTime();
        try {
            final Process process = builder.start();
            final boolean finished = process.waitFor((long) (cmd.timeSec() * 1000), TimeUnit.MILLISECONDS);
            final long timeMs = (System.nanoTime() - start) / 1_000_000;
            if (!finished) {
                process.destroyForcibly();
                process.waitFor(5, TimeUnit.SECONDS);
                return new SandboxResult(SandboxResult.Outcome.TIME_LIMIT, timeMs, -1);
            }
            final int exitCode = process.exitValue();
            return new SandboxResult(
                    exitCode == 0 ? SandboxResult.Outcome.OK : SandboxResult.Outcome.RUNTIME_ERROR,
                    timeMs,
                    exitCode
            );
        } catch (final IOException ex) {
            throw new SandboxException("실행할 수 없습니다: " + cmd.command().getFirst(), ex);
        } catch (final InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new SandboxException("실행이 중단되었습니다.", ex);
        }
    }

    @Override
    public void close(final int slot) {
        final Path dir = workDirs.remove(slot);
        if (dir == null) {
            return;
        }
        try (Stream<Path> paths = Files.walk(dir)) {
            paths.sorted(Comparator.reverseOrder()).map(Path::toFile).forEach(File::delete);
        } catch (final IOException ex) {
            log.warn("judge work dir delete failed: {}", dir, ex);
        }
    }
}
