package com.seohamin.quiz_live.domain.video.infra;

import com.seohamin.quiz_live.domain.video.config.VideoProperties;
import com.seohamin.quiz_live.global.exception.CustomException;
import com.seohamin.quiz_live.global.exception.constants.ExceptionCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * 영상 파일 저장소 (로컬 디스크)
 * {storage-path}/temp/              업로드 임시 파일 (multipart 포함)
 * {storage-path}/videos/{id}/source 원본 (변환이 끝나면 지운다)
 * {storage-path}/videos/{id}/hls/   HLS (master.m3u8, {화질}/index.m3u8, {화질}/seg_00000.ts)
 */
@Component
@Slf4j
public class VideoStorage {

    // 플레이어가 요청할 수 있는 HLS 파일 (그 외 경로는 404)
    private static final Pattern HLS_FILE =
            Pattern.compile("^(master\\.m3u8|\\d{2,4}p/(index\\.m3u8|seg_\\d{5}\\.ts))$");

    private static final String SOURCE_FILE = "source";
    private static final String HLS_DIR = "hls";

    private final Path tempDir;
    private final Path videosDir;

    public VideoStorage(final VideoProperties videoProperties) {
        final Path root = Path.of(videoProperties.getStoragePath()).toAbsolutePath().normalize();
        this.tempDir = root.resolve("temp");
        this.videosDir = root.resolve("videos");

        try {
            Files.createDirectories(tempDir);
            Files.createDirectories(videosDir);
        } catch (final IOException ex) {
            throw new UncheckedIOException("영상 저장 폴더를 만들 수 없습니다: " + root, ex);
        }
        // 서버가 꺼질 때 처리 중이던 업로드 임시 파일은 다시 쓸 일이 없으므로 지운다
        deleteChildren(tempDir);
    }

    public Path getTempDir() {
        return tempDir;
    }

    /**
     * 업로드 파일을 임시 폴더에 저장 (MultipartFile은 요청이 끝나면 사라지므로 요청 스레드에서 호출)
     */
    public Path saveTemporarily(final MultipartFile file) {
        final Path path = tempDir.resolve(UUID.randomUUID().toString());
        try {
            file.transferTo(path);
            return path;
        } catch (final IOException ex) {
            deleteQuietly(path);
            throw new CustomException(ExceptionCode.INTERNAL_SERVER_ERROR, ex);
        }
    }

    /**
     * 임시 파일을 영상의 원본 위치로 옮긴다
     */
    public void moveToSource(final Path tempFile, final Long videoId) {
        final Path target = sourcePath(videoId);
        try {
            Files.createDirectories(target.getParent());
            try {
                Files.move(tempFile, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (final AtomicMoveNotSupportedException ex) {
                Files.move(tempFile, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (final IOException ex) {
            throw new CustomException(ExceptionCode.INTERNAL_SERVER_ERROR, ex);
        }
    }

    public Path sourcePath(final Long videoId) {
        return videoDir(videoId).resolve(SOURCE_FILE);
    }

    public Path hlsDir(final Long videoId) {
        return videoDir(videoId).resolve(HLS_DIR);
    }

    /**
     * 플레이어가 요청한 HLS 파일 경로, 허용하지 않는 경로거나 파일이 없으면 empty
     * @param relativePath hls/ 아래 경로 (예: 720p/seg_00001.ts)
     */
    public Optional<Path> resolveHlsFile(final Long videoId, final String relativePath) {
        if (relativePath == null || !HLS_FILE.matcher(relativePath).matches()) {
            return Optional.empty();
        }
        final Path hlsDir = hlsDir(videoId);
        final Path file = hlsDir.resolve(relativePath).normalize();
        if (!file.startsWith(hlsDir) || !Files.isRegularFile(file)) {
            return Optional.empty();
        }
        return Optional.of(file);
    }

    public void deleteSource(final Long videoId) {
        deleteQuietly(sourcePath(videoId));
    }

    public void deleteHls(final Long videoId) {
        deleteRecursively(hlsDir(videoId));
    }

    // 영상의 모든 파일 삭제
    public void deleteAll(final Long videoId) {
        deleteRecursively(videoDir(videoId));
    }

    public void deleteQuietly(final Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (final IOException ex) {
            log.warn("video file delete failed: {}", path, ex);
        }
    }

    private Path videoDir(final Long videoId) {
        return videosDir.resolve(String.valueOf(videoId));
    }

    private void deleteRecursively(final Path dir) {
        if (!Files.exists(dir)) {
            return;
        }
        try (final Stream<Path> paths = Files.walk(dir)) {
            paths.sorted(Comparator.reverseOrder()).forEach(this::deleteQuietly);
        } catch (final IOException ex) {
            log.warn("video directory delete failed: {}", dir, ex);
        }
    }

    private void deleteChildren(final Path dir) {
        try (final Stream<Path> children = Files.list(dir)) {
            children.forEach(this::deleteRecursively);
        } catch (final IOException ex) {
            log.warn("video temp cleanup failed: {}", dir, ex);
        }
    }
}
