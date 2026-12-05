package org.example.artemisstomp.config;

import java.security.Principal;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.support.DefaultHandshakeHandler;
import org.springframework.boot.artemis.autoconfigure.ArtemisProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

@Configuration(proxyBeanMethods = false)
@EnableWebSocketMessageBroker
@EnableConfigurationProperties(ArtemisProperties.class)
public class StompWebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private final ArtemisProperties artemis;
    @Value("${artemis.cluster.host}")
    private String host;
    @Value("${artemis.cluster.port}")
    private Integer port;

    public StompWebSocketConfig(ArtemisProperties artemis) {
        this.artemis = artemis;
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/stomp").setHandshakeHandler(new DefaultHandshakeHandler() {
            @Override
            protected Principal determineUser(ServerHttpRequest request, WebSocketHandler handler,
                                              Map<String, Object> attributes) {
                String id = UUID.randomUUID().toString();
                return () -> id;
            }
        });
    }


    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {

        registry.setApplicationDestinationPrefixes("/app");
        registry.setUserDestinationPrefix("/user");
        registry.enableStompBrokerRelay("/topic/")
                .setRelayHost(host)
                .setRelayPort(port)
                .setClientLogin(artemis.getUser())
                .setClientPasscode(artemis.getPassword())
                .setSystemLogin(artemis.getUser())
                .setSystemPasscode(artemis.getPassword())
                .setSystemHeartbeatSendInterval(10000)
                .setSystemHeartbeatReceiveInterval(10000)
                .setUserRegistryBroadcast("/topic/internal.user-registry")
                .setUserDestinationBroadcast("/topic/internal.unresolved-user");
    }

}
