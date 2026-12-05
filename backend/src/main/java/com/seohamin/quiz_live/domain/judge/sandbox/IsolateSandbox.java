package com.seohamin.quiz_live.domain.judge.sandbox;

import com.seohamin.quiz_live.domain.judge.config.JudgeProperties;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * isolate(IOI 샌드박스)로 격리 실행 (운영용)
 * - 박스마다 별도 사용자 · 네임스페이스로 실행되고 네트워크가 막힌다
 * - cgroup 모드(--cg)로 CPU 시간 · 메모리 · 프로세스 수 · 파일 크기를 제한한다
 * 서버에 isolate가 설치되어 있고 isolate.service가 실행 중이어야 한다
 */
@Slf4j
public class IsolateSandbox implements Sandbox {

    private static final String PATH_ENV = "PATH=/usr/local/bin:/usr/bin:/bin";
    private static final String HOME_ENV = "HOME=/box";

    private final JudgeProperties properties;
    // 결과 파일(--meta)은 박스 밖에 둔다 (학생 코드가 조작하지 못하게)
    private final Path metaDir;
    // slot → 박스의 /box 폴더
    private final Map<Integer, Path> boxDirs = new ConcurrentHashMap<>();

    public IsolateSandbox(final JudgeProperties properties) {
        this.properties = properties;
        try {
            this.metaDir = Files.createTempDirectory("quiz-live-judge-meta-");
        } catch (final IOException ex) {
            throw new UncheckedIOException(ex);
        }
        checkInstalled();
    }

    @Override
    public Path open(final int slot) {
        // 이전에 비정상 종료돼 남은 박스가 있으면 정리
        isolate(slot, List.of("--cleanup"));
        final ProcessHelper.Result init = isolate(slot, List.of("--init"));
        if (init.exitCode() != 0) {
            throw new SandboxException("isolate --init 실패 (box " + boxId(slot) + "): " + init.stderr().strip());
        }
        final Path boxDir = Path.of(init.stdout().strip()).resolve("box");
        boxDirs.put(slot, boxDir);
        return boxDir;
    }

    @Override
    public SandboxResult run(final int slot, final SandboxCommand cmd) {
        final Path meta = metaDir.resolve("meta-" + boxId(slot) + ".txt");
        try {
            Files.deleteIfExists(meta);
        } catch (final IOException ex) {
            throw new UncheckedIOException(ex);
        }

        final List<String> args = new ArrayList<>(List.of(
                "--meta=" + meta,
                "--time=" + format(cmd.timeSec()),
                // 자식이 잠들어 있어도 끝나도록 경과 시간 제한을 따로 둔다
                "--wall-time=" + format(cmd.timeSec() * 2 + 2),
                "--cg-mem=" + (cmd.memoryMb() * 1024L),
                "--processes=" + cmd.processes(),
                "--fsize=" + properties.getOutputLimitKb(),
                "--stdin=" + cmd.stdinFile(),
                "--stdout=" + cmd.stdoutFile(),
                "--env=" + PATH_ENV,
                "--env=" + HOME_ENV
        ));
        args.add(cmd.stderrFile() == null ? "--stderr-to-stdout" : "--stderr=" + cmd.stderrFile());
        if (cmd.bindEtc()) {
            args.add("--dir=/etc");
        }
        args.add("--run");
        args.add("--");
        args.addAll(cmd.command());

        final long timeoutMillis = (long) ((cmd.timeSec() * 2 + 2) * 1000) + 10_000;
        final ProcessHelper.Result result = isolate(slot, args, timeoutMillis);
        if (result.timedOut()) {
            throw new SandboxException("isolate가 응답하지 않습니다 (box " + boxId(slot) + ")");
        }
        // 0: 정상 종료, 1: 프로그램이 비정상 종료(시간 초과 · 에러 등), 그 외: isolate 내부 오류
        if (result.exitCode() != 0 && result.exitCode() != 1) {
            throw new SandboxException("isolate 실행 오류 (box " + boxId(slot) + "): " + result.stderr().strip());
        }

        final Map<String, String> values = readMeta(meta);
        final long timeMs = Math.round(parseDouble(values.get("time")) * 1000);
        final int exitCode = values.containsKey("exitcode") ? (int) parseDouble(values.get("exitcode")) : -1;

        if (result.exitCode() == 0) {
            return new SandboxResult(SandboxResult.Outcome.OK, timeMs, 0);
        }
        if (values.containsKey("cg-oom-killed")) {
            return new SandboxResult(SandboxResult.Outcome.MEMORY_LIMIT, timeMs, exitCode);
        }
        return switch (values.getOrDefault("status", "")) {
            case "TO" -> new SandboxResult(SandboxResult.Outcome.TIME_LIMIT, timeMs, exitCode);
            case "RE", "SG" -> new SandboxResult(SandboxResult.Outcome.RUNTIME_ERROR, timeMs, exitCode);
            default -> throw new SandboxException("isolate 내부 오류 (box " + boxId(slot) + "): " + values.get("message"));
        };
    }

    @Override
    public void close(final int slot) {
        boxDirs.remove(slot);
        final ProcessHelper.Result result = isolate(slot, List.of("--cleanup"));
        if (result.exitCode() != 0) {
            log.warn("isolate --cleanup 실패 (box {}): {}", boxId(slot), result.stderr().strip());
        }
    }

    private void checkInstalled() {
        try {
            final ProcessHelper.Result result = ProcessHelper.run(List.of(properties.getIsolatePath(), "--version"), 5000);
            log.info("judge sandbox: {}", result.stdout().lines().findFirst().orElse("isolate"));
        } catch (final SandboxException ex) {
            // 서버가 뜨는 것은 막지 않는다 (채점할 때 실패로 처리)
            log.error("isolate를 실행할 수 없습니다. 코드 채점이 동작하지 않습니다: {}", properties.getIsolatePath());
        }
    }

    private int boxId(final int slot) {
        return properties.getBoxIdStart() + slot;
    }

    private ProcessHelper.Result isolate(final int slot, final List<String> args) {
        return isolate(slot, args, 30_000);
    }

    private ProcessHelper.Result isolate(final int slot, final List<String> args, final long timeoutMillis) {
        final List<String> command = new ArrayList<>(List.of(properties.getIsolatePath(), "--cg", "--box-id=" + boxId(slot)));
        command.addAll(args);
        return ProcessHelper.run(command, timeoutMillis);
    }

    private static Map<String, String> readMeta(final Path meta) {
        final Map<String, String> values = new HashMap<>();
        try {
            for (final String line : Files.readAllLines(meta)) {
                final int colon = line.indexOf(':');
                if (colon > 0) {
                    values.put(line.substring(0, colon), line.substring(colon + 1));
                }
            }
        } catch (final IOException ex) {
            throw new SandboxException("isolate 결과 파일을 읽을 수 없습니다: " + meta, ex);
        }
        return values;
    }

    private static double parseDouble(final String value) {
        if (value == null) {
            return 0;
        }
        try {
            return Double.parseDouble(value);
        } catch (final NumberFormatException ex) {
            return 0;
        }
    }

    private static String format(final double value) {
        return String.format(Locale.ROOT, "%.3f", value);
    }
}
