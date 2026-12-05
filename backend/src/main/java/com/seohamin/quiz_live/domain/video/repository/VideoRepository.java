package com.seohamin.quiz_live.domain.video.repository;

import com.seohamin.quiz_live.domain.video.entity.Video;
import org.springframework.data.jpa.repository.JpaRepository;

import com.seohamin.quiz_live.domain.video.entity.VideoStatus;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface VideoRepository extends JpaRepository<Video, Long> {

    List<Video> findAllByCourseIdOrderByCreatedAtDesc(Long courseId);

    // 서버 재시작 시 변환을 다시 맡길 영상
    @Query("select v.id from Video v where v.status in :statuses order by v.id")
    List<Long> findIdsByStatusIn(@Param("statuses") Collection<VideoStatus> statuses);
}
