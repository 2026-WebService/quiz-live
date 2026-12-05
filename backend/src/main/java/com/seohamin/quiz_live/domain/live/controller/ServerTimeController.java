package com.seohamin.quiz_live.domain.live.controller;

import com.seohamin.quiz_live.domain.live.dto.ServerTimeResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Tag(name = "Time", description = "서버 시각")
@RestController
@RequestMapping("/api/v1")
public class ServerTimeController {

    @Operation(summary = "T1 서버 시각 (공개)", description = "offset = serverTime - (요청 보낸 시각 + 응답 받은 시각) / 2")
    @GetMapping("/time")
    public ResponseEntity<ServerTimeResponse> getServerTime() {
        return ResponseEntity.ok(new ServerTimeResponse(Instant.now().truncatedTo(ChronoUnit.MILLIS)));
    }
}
