package org.example.artemisstomp;

import com.zaxxer.hikari.HikariDataSource;
import org.jgroups.JChannel;
import org.jgroups.protocols.JDBC_PING2;
import java.time.Duration;

import org.apache.activemq.artemis.api.core.RoutingType;
import org.apache.activemq.artemis.api.core.SimpleString;
import org.apache.activemq.artemis.core.server.embedded.EmbeddedActiveMQ;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.messaging.simp.stomp.StompBrokerRelayMessageHandler;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;

@SpringBootTest(properties = {
        "spring.artemis.embedded.cluster-password=integration-test-only",
        "artemis.cluster.host=127.0.0.1",
        "artemis.cluster.port=46116",
        "artemis.cluster.discovery.port=49876",
        "spring.datasource.url=jdbc:h2:mem:discovery;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password="
})
class ArtemisStompApplicationTests {

    @Test
    void stompUsesDistinctTopicAndQueuePrefixes(@Autowired EmbeddedActiveMQ broker) {
        var acceptor = broker.getActiveMQServer().getRemotingService().getAcceptor("stomp");
        var prefixes = acceptor.getProtocolHandler().getProtocol("STOMP").getPrefixes();
        assertEquals(RoutingType.MULTICAST, prefixes.get(SimpleString.of("/topic/")));
        assertEquals(RoutingType.ANYCAST, prefixes.get(SimpleString.of("/queue/")));
    }

    @Test
    void registersBrokerInDiscoveryDatabase(@Autowired HikariDataSource pool, @Autowired JChannel channel) {
        JDBC_PING2 discovery = channel.getProtocolStack().findProtocol(JDBC_PING2.class);
        assertSame(pool, discovery.getDataSource());
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            try (var connection = pool.getConnection();
                 var statement = connection.createStatement();
                 var result = statement.executeQuery("select count(*) from jgroups where cluster='artemis-stomp'")) {
                result.next();
                assertEquals(1, result.getInt(1));
            }
        });
    }

    @Test
    void relayConnectsToEmbeddedArtemis(@Autowired EmbeddedActiveMQ broker,
                                        @Autowired StompBrokerRelayMessageHandler relay) {
        assertFalse(broker.getActiveMQServer().getConfiguration().isPersistenceEnabled());
        await().atMost(Duration.ofSeconds(10)).until(() -> broker.getActiveMQServer()
                .getRemotingService().getAcceptor("stomp").isStarted());
        await().atMost(Duration.ofSeconds(10)).until(relay::isBrokerAvailable);
    }
}
