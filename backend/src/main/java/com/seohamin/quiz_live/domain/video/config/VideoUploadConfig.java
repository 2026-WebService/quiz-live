package com.seohamin.quiz_live.domain.video.config;

import com.seohamin.quiz_live.domain.video.infra.VideoStorage;
import jakarta.servlet.MultipartConfigElement;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.unit.DataSize;

/**
 * 파일 업로드(multipart) 설정
 * 영상 업로드 크기 제한(video.upload.max-file-size)을 쓰고, 업로드 중인 파일은 영상 저장소의 임시 폴더에 둔다
 * (같은 디스크라 업로드가 끝난 파일을 복사 없이 옮길 수 있다)
 */
@Configuration
public class VideoUploadConfig {

    // 이 크기를 넘는 업로드는 메모리 대신 디스크에 쓴다
    private static final DataSize FILE_SIZE_THRESHOLD = DataSize.ofMegabytes(1);
    // 제목 · 설명 등 파일 외 필드 여유분
    private static final DataSize REQUEST_EXTRA = DataSize.ofMegabytes(1);

    @Bean
    public MultipartConfigElement multipartConfigElement(
            final VideoProperties videoProperties,
            final VideoStorage videoStorage
    ) {
        final long maxFileSize = videoProperties.getMaxFileSize().toBytes();
        return new MultipartConfigElement(
                videoStorage.getTempDir().toString(),
                maxFileSize,
                maxFileSize + REQUEST_EXTRA.toBytes(),
                (int) FILE_SIZE_THRESHOLD.toBytes()
        );
    }
}
