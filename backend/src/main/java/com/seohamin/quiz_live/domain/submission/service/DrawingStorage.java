package com.seohamin.quiz_live.domain.submission.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 그림 제출 이미지 저장소 (로컬 디스크, {submission.storage-path}/drawings/{submissionId}.png)
 */
@Component
@Slf4j
public class DrawingStorage {

    private final Path drawingsDir;

    public DrawingStorage(@Value("${submission.storage-path:./submission-data}") final String storagePath) {
        this.drawingsDir = Path.of(storagePath).toAbsolutePath().normalize().resolve("drawings");
        try {
            Files.createDirectories(drawingsDir);
        } catch (final IOException ex) {
            throw new UncheckedIOException("그림 저장 폴더를 만들 수 없습니다: " + drawingsDir, ex);
        }
    }

    /**
     * @return 저장소 기준 상대 경로 (Submission.imagePath)
     */
    public String save(final Long submissionId, final byte[] png) {
        final String name = submissionId + ".png";
        try {
            Files.write(drawingsDir.resolve(name), png);
        } catch (final IOException ex) {
            throw new UncheckedIOException(ex);
        }
        return name;
    }

    public Path resolve(final String imagePath) {
        final Path file = drawingsDir.resolve(imagePath).normalize();
        if (!file.startsWith(drawingsDir)) {
            throw new IllegalArgumentException("잘못된 그림 경로: " + imagePath);
        }
        return file;
    }

    public void delete(final String imagePath) {
        try {
            Files.deleteIfExists(resolve(imagePath));
        } catch (final IOException ex) {
            log.warn("drawing delete failed: {}", imagePath, ex);
        }
    }
}
