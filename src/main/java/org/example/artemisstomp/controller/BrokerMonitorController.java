package org.example.artemisstomp.controller;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.apache.activemq.artemis.core.server.embedded.EmbeddedActiveMQ;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class BrokerMonitorController {

    private final EmbeddedActiveMQ broker;

    public BrokerMonitorController(EmbeddedActiveMQ broker) {
        this.broker = broker;
    }

    @GetMapping("/api/monitor")
    public ResponseEntity<Snapshot> snapshot() {
        var server = broker.getActiveMQServer();
        if (server == null || !server.isActive()) {
            return ResponseEntity.status(503).cacheControl(CacheControl.noStore()).build();
        }
        var control = server.getActiveMQServerControl();
        var queues = new ArrayList<QueueStats>();
        for (String name : control.getQueueNames()) {
            var queue = server.locateQueue(name);
            // A temporary STOMP subscription may disappear between enumeration and lookup.
            if (queue != null) {
                queues.add(new QueueStats(name, queue.getAddress().toString(), queue.getRoutingType().name(),
                        queue.isDurable(), queue.getConsumerCount(), queue.getMessageCount(), queue.getDeliveringCount()));
            }
        }
        queues.sort(Comparator.comparing(QueueStats::address).thenComparing(QueueStats::name));
        var snapshot = new Snapshot(control.getNodeID(), control.getVersion(), control.getConnectionCount(),
                control.getSessionCount(), queues, control.getTotalMessagesAdded(), control.getTotalMessagesAcknowledged());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(snapshot);
    }

    public record Snapshot(String nodeId, String version, int connections, int sessions, List<QueueStats> queues,
                           long messagesAdded, long messagesAcknowledged) {}

    public record QueueStats(String name, String address, String routingType, boolean durable, int consumers,
                             long messages, int delivering) {}
}
