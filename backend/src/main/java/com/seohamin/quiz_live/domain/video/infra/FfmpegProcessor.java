package com.seohamin.quiz_live.domain.video.infra;

import com.seohamin.quiz_live.domain.video.config.H264Encoder;
import com.seohamin.quiz_live.domain.video.config.HwAccel;
import com.seohamin.quiz_live.domain.video.config.VideoProperties;
import com.seohamin.quiz_live.global.exception.CustomException;
import com.seohamin.quiz_live.global.exception.constants.ExceptionCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * ffprobe · ffmpeg 실행
 * ProcessBuilder에 인자를 리스트로 넘기고, 인코더 · 가속 옵션은 enum에서만 오므로 명령어 인젝션은 없다
 * 업로드 파일은 신뢰할 수 없으므로 입력을 로컬 파일로만 읽고(-protocol_whitelist file),
 * 재생목록 · concat 같은 다른 파일을 참조하는 형식은 받지 않는다 (서버 파일 읽기 · 외부 요청 방지)
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class FfmpegProcessor {

    // 받는 컨테이너 형식 (ffprobe format_name 기준, 콤마로 여러 이름이 오면 하나라도 맞으면 허용)
    private static final Set<String> ALLOWED_FORMATS = Set.of(
            "mov", "mp4", "matroska", "webm", "avi", "asf", "flv", "mpegts", "mpeg", "ogg"
    );

    private static final int HLS_SEGMENT_SEC = 6;
    private static final int PROBE_TIMEOUT_SEC = 30;
    // 변환 제한 시간 = 영상 길이 × 배수 + 여유 (느린 CPU 인코딩도 끝날 수 있게 넉넉히)
    private static final int TRANSCODE_TIMEOUT_FACTOR = 10;
    private static final int TRANSCODE_TIMEOUT_EXTRA_SEC = 600;
    private static final int STDERR_TAIL_LINES = 20;
    private static final int FAILURE_REASON_MAX = 500;

    private final VideoProperties videoProperties;
    private final JsonMapper jsonMapper;

    /**
     * 영상 파일 분석, 영상으로 읽을 수 없으면 UNSUPPORTED_VIDEO_FORMAT
     */
    public VideoMediaInfo probe(final Path file) {
        final List<String> command = List.of(
                videoProperties.getFfprobe(),
                "-v", "error",
                "-protocol_whitelist", "file",
                "-show_format",
                "-show_streams",
                "-of", "json",
                "file:" + file
        );

        final ProcessResult result = run(command, PROBE_TIMEOUT_SEC, null, null);
        if (result.exitCode() != 0) {
            log.info("ffprobe rejected file: {} {}", file, result.stderrTail());
            throw new CustomException(ExceptionCode.UNSUPPORTED_VIDEO_FORMAT);
        }

        final FfprobeResult probe;
        try {
            probe = jsonMapper.readValue(result.stdout(), FfprobeResult.class);
        } catch (final RuntimeException ex) {
            throw new CustomException(ExceptionCode.UNSUPPORTED_VIDEO_FORMAT);
        }

        if (probe.format() == null || !isAllowedFormat(probe.format().formatName()) || probe.streams() == null) {
            throw new CustomException(ExceptionCode.UNSUPPORTED_VIDEO_FORMAT);
        }
        final FfprobeResult.Stream video = probe.streams().stream()
                .filter(FfprobeResult.Stream::isVideo)
                .filter(stream -> stream.width() != null && stream.height() != null
                        && stream.width() > 0 && stream.height() > 0)
                .findFirst()
                .orElseThrow(() -> new CustomException(ExceptionCode.UNSUPPORTED_VIDEO_FORMAT));
        final double durationSec = parseDuration(probe.format().duration());

        return new VideoMediaInfo(
                durationSec,
                video.width(),
                video.height(),
                probe.streams().stream().anyMatch(FfprobeResult.Stream::isAudio)
        );
    }

    /**
     * 화질별 HLS로 변환 (한 번의 ffmpeg 실행으로 모든 화질을 만들고 master.m3u8을 쓴다)
     * @param onProgress 진행률(0~99) 콜백
     * @param onStart 실행된 프로세스 (영상 삭제 시 중단하는 데 사용)
     * @throws TranscodeException 실패 (메시지는 사용자에게 보여줄 실패 이유)
     */
    public void transcodeToHls(
            final Path source,
            final Path hlsDir,
            final List<Rendition> renditions,
            final VideoMediaInfo info,
            final IntConsumer onProgress,
            final Consumer<Process> onStart
    ) {
        final List<String> command = buildHlsCommand(source, hlsDir, renditions, info.hasAudio());
        final long timeoutSec = (long) info.durationSec() * TRANSCODE_TIMEOUT_FACTOR + TRANSCODE_TIMEOUT_EXTRA_SEC;
        final long durationUs = Math.max(1, (long) (info.durationSec() * 1_000_000));

        final ProcessResult result = run(command, timeoutSec, onStart, line -> {
            // -progress 출력: out_time_us=12345678
            if (line.startsWith("out_time_us=")) {
                try {
                    final long outUs = Long.parseLong(line.substring("out_time_us=".length()).trim());
                    onProgress.accept((int) Math.max(0, Math.min(99, outUs * 100 / durationUs)));
                } catch (final NumberFormatException ignored) {
                    // 시작 직후에는 N/A가 올 수 있다
                }
            }
        });

        if (result.timedOut()) {
            throw new TranscodeException("영상 변환 시간이 너무 오래 걸려 중단했습니다.");
        }
        if (result.exitCode() != 0) {
            log.error("ffmpeg transcode failed: exit={}, stderr={}", result.exitCode(), result.stderrTail());
            throw new TranscodeException(failureReason(result.stderrTail()));
        }
    }

    List<String> buildHlsCommand(
            final Path source,
            final Path hlsDir,
            final List<Rendition> renditions,
            final boolean hasAudio
    ) {
        final H264Encoder encoder = videoProperties.getH264Encoder();
        final List<String> command = new ArrayList<>(List.of(
                videoProperties.getFfmpeg(),
                "-hide_banner", "-nostdin", "-y",
                "-loglevel", "error",
                "-progress", "pipe:1", "-nostats"
        ));
        if (videoProperties.getHwAccel() != HwAccel.NONE) {
            command.addAll(List.of("-hwaccel", videoProperties.getHwAccel().getFfmpegValue()));
        }
        command.addAll(List.of("-protocol_whitelist", "file", "-i", "file:" + source));

        // [0:v:0]split=2[s0][s1];[s0]scale=-2:1080[v0];[s1]scale=-2:720[v1]
        final StringBuilder filter = new StringBuilder("[0:v:0]split=").append(renditions.size());
        for (int i = 0; i < renditions.size(); i++) {
            filter.append("[s").append(i).append(']');
        }
        for (int i = 0; i < renditions.size(); i++) {
            filter.append(";[s").append(i).append("]scale=-2:").append(renditions.get(i).height())
                    .append(",format=yuv420p[v").append(i).append(']');
        }
        command.addAll(List.of("-filter_complex", filter.toString()));

        final List<String> streamMap = new ArrayList<>();
        for (int i = 0; i < renditions.size(); i++) {
            final Rendition rendition = renditions.get(i);
            final int bitrate = rendition.videoBitrateK();
            command.addAll(List.of(
                    "-map", "[v" + i + "]",
                    "-c:v:" + i, encoder.getFfmpegValue(),
                    "-b:v:" + i, bitrate + "k",
                    "-maxrate:v:" + i, (bitrate * 107 / 100) + "k",
                    "-bufsize:v:" + i, (bitrate * 3 / 2) + "k"
            ));
            streamMap.add(hasAudio
                    ? "v:" + i + ",a:" + i + ",name:" + rendition.name()
                    : "v:" + i + ",name:" + rendition.name());
        }
        command.addAll(encoderOptions(encoder));
        // 모든 화질이 같은 시각에 키프레임을 갖도록 맞춰서 화질을 바꿔도 끊기지 않게 한다
        command.addAll(List.of("-force_key_frames", "expr:gte(t,n_forced*" + HLS_SEGMENT_SEC + ")"));

        if (hasAudio) {
            for (int i = 0; i < renditions.size(); i++) {
                command.addAll(List.of("-map", "0:a:0"));
            }
            command.addAll(List.of("-c:a", "aac", "-b:a", "128k", "-ac", "2"));
        }

        command.addAll(List.of(
                "-f", "hls",
                "-hls_time", String.valueOf(HLS_SEGMENT_SEC),
                "-hls_playlist_type", "vod",
                "-hls_flags", "independent_segments",
                "-hls_segment_type", "mpegts",
                "-hls_segment_filename", hlsDir.resolve("%v").resolve("seg_%05d.ts").toString(),
                "-master_pl_name", "master.m3u8",
                "-var_stream_map", String.join(" ", streamMap),
                hlsDir.resolve("%v").resolve("index.m3u8").toString()
        ));
        return command;
    }

    // 인코더별 옵션 (VOD 변환이므로 실시간용 옵션 대신 화질 · 속도 균형을 맞춘다)
    private List<String> encoderOptions(final H264Encoder encoder) {
        return switch (encoder) {
            case LIBX264 -> List.of("-preset", videoProperties.getPreset(), "-profile:v", "high", "-sc_threshold", "0");
            case H264_NVENC -> List.of("-preset", "p4", "-forced-idr", "1");
            case H264_QSV -> List.of("-preset", "veryfast");
            case H264_VIDEOTOOLBOX -> List.of("-allow_sw", "1");
            case H264_V4L2M2M -> List.of();
        };
    }

    private static boolean isAllowedFormat(final String formatName) {
        return formatName != null
                && Arrays.stream(formatName.split(",")).map(String::trim).anyMatch(ALLOWED_FORMATS::contains);
    }

    private static double parseDuration(final String duration) {
        try {
            final double value = Double.parseDouble(duration);
            if (!Double.isFinite(value) || value <= 0) {
                throw new CustomException(ExceptionCode.UNSUPPORTED_VIDEO_FORMAT);
            }
            return value;
        } catch (final NumberFormatException | NullPointerException ex) {
            throw new CustomException(ExceptionCode.UNSUPPORTED_VIDEO_FORMAT);
        }
    }

    private static String failureReason(final String stderrTail) {
        final String lastLine = stderrTail.lines().reduce((first, second) -> second).orElse("").trim();
        final String reason = lastLine.isEmpty()
                ? "영상 변환에 실패했습니다."
                : "영상 변환에 실패했습니다: " + lastLine;
        return reason.length() > FAILURE_REASON_MAX ? reason.substring(0, FAILURE_REASON_MAX) : reason;
    }

    /**
     * 프로세스 실행
     * stdout · stderr를 별도 스레드에서 읽어 버퍼가 차서 멈추지 않게 하고, 제한 시간이 지나면 강제 종료한다
     * @param onStdoutLine stdout 한 줄마다 호출 (null이면 stdout 전체를 모아서 돌려준다)
     */
    private ProcessResult run(
            final List<String> command,
            final long timeoutSec,
            final Consumer<Process> onStart,
            final Consumer<String> onStdoutLine
    ) {
        final Process process;
        try {
            process = new ProcessBuilder(command).start();
        } catch (final IOException ex) {
            throw new CustomException(ExceptionCode.INTERNAL_SERVER_ERROR, ex);
        }
        if (onStart != null) {
            onStart.accept(process);
        }

        final StringBuilder stdout = new StringBuilder();
        final Deque<String> stderrTail = new ArrayDeque<>();
        final Thread stdoutReader = Thread.ofVirtual().start(() -> readLines(process.getInputStream(), line -> {
            if (onStdoutLine != null) {
                onStdoutLine.accept(line);
            } else {
                stdout.append(line).append('\n');
            }
        }));
        final Thread stderrReader = Thread.ofVirtual().start(() -> readLines(process.getErrorStream(), line -> {
            synchronized (stderrTail) {
                if (stderrTail.size() == STDERR_TAIL_LINES) {
                    stderrTail.removeFirst();
                }
                stderrTail.addLast(line);
            }
        }));

        try {
            final boolean finished = process.waitFor(timeoutSec, TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                process.waitFor(10, TimeUnit.SECONDS);
            }
            stdoutReader.join(5000);
            stderrReader.join(5000);
            synchronized (stderrTail) {
                return new ProcessResult(
                        finished ? process.exitValue() : -1,
                        !finished,
                        stdout.toString(),
                        String.join("\n", stderrTail)
                );
            }
        } catch (final InterruptedException ex) {
            process.destroyForcibly();
            Thread.currentThread().interrupt();
            throw new TranscodeException("영상 변환이 중단되었습니다.", ex);
        }
    }

    private static void readLines(final InputStream stream, final Consumer<String> consumer) {
        try (final BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                consumer.accept(line);
            }
        } catch (final IOException ignored) {
            // 프로세스가 강제 종료되면 스트림이 닫힌다
        }
    }

    private record ProcessResult(
            int exitCode,
            boolean timedOut,
            String stdout,
            String stderrTail
    ) {
    }
}
