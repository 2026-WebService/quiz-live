package com.seohamin.quiz_live.global.config;

import com.seohamin.quiz_live.global.auth.interceptor.StompAuthChannelInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

import java.util.List;

@Configuration
@EnableWebSocketMessageBroker
@RequiredArgsConstructor
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    @Value("${stomp.relay.host}")
    private String RELAY_HOST;

    @Value("${stomp.relay.port}")
    private Integer RELAY_PORT;

    @Value("${stomp.relay.username}")
    private String RELAY_USERNAME;

    @Value("${stomp.relay.password}")
    private String RELAY_PASSWORD;

    // 허용할 프론트 주소 목록 (HTTP CORS와 같은 값 사용)
    @Value("${cors.allowed-origins}")
    private List<String> ALLOWED_ORIGINS;

    private final StompAuthChannelInterceptor stompAuthChannelInterceptor;

    // 엔트포인트 등록
    @Override
    public void registerStompEndpoints(final StompEndpointRegistry stompEndpointRegistry){
        // 한 연결에서 보낸 메시지를 보낸 순서대로 처리 (기본은 여러 스레드가 동시에 처리해서 채팅 순서가 섞일 수 있다)
        stompEndpointRegistry.setPreserveReceiveOrder(true);
        stompEndpointRegistry.addEndpoint("/ws")
                .setAllowedOriginPatterns(ALLOWED_ORIGINS.toArray(String[]::new)) //cors 설정
                .withSockJS();
    }

    @Override
    public void configureMessageBroker(final MessageBrokerRegistry messageBrokerRegistry){

        // 클라이언트 -> 서버
        messageBrokerRegistry.setApplicationDestinationPrefixes("/app");

        // 서버 -> 클라이언트
        // 한 연결로 가는 메시지를 순서대로 전송 (채팅 · 방 이벤트 순서 보장)
        messageBrokerRegistry.setPreservePublishOrder(true);
        messageBrokerRegistry.setUserDestinationPrefix("/user"); //개인 에러 전송용
        messageBrokerRegistry.enableStompBrokerRelay("/topic", "/queue")
                .setRelayHost(RELAY_HOST)
                .setRelayPort(RELAY_PORT)
                .setSystemLogin(RELAY_USERNAME)
                .setSystemPasscode(RELAY_PASSWORD)
                .setClientLogin(RELAY_USERNAME)
                .setClientPasscode(RELAY_PASSWORD);
    }

    // 웹소켓에서 인증 인가를 처리하기 위함
    // 필터와 비슷한 역할
    @Override
    public void configureClientInboundChannel(final ChannelRegistration registration) {
        registration.interceptors(stompAuthChannelInterceptor);
    }
}
