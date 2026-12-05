package com.seohamin.quiz_live.domain.judge.config;

import com.seohamin.quiz_live.domain.judge.sandbox.IsolateSandbox;
import com.seohamin.quiz_live.domain.judge.sandbox.LocalSandbox;
import com.seohamin.quiz_live.domain.judge.sandbox.Sandbox;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class JudgeConfig {

    // isolate가 없어도 서버는 뜬다 (시작할 때 에러 로그를 남기고, 채점할 때 실패한다)
    @Bean
    public Sandbox sandbox(final JudgeProperties properties) {
        return properties.isIsolate() ? new IsolateSandbox(properties) : new LocalSandbox();
    }
}
