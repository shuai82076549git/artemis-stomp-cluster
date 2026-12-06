package org.example.artemisstomp.config;

import java.net.InetAddress;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.sql.DataSource;

import org.apache.activemq.artemis.api.core.BroadcastGroupConfiguration;
import org.apache.activemq.artemis.api.core.DiscoveryGroupConfiguration;
import org.apache.activemq.artemis.api.core.ChannelBroadcastEndpointFactory;
import org.apache.activemq.artemis.api.core.TransportConfiguration;
import org.apache.activemq.artemis.core.remoting.impl.netty.NettyAcceptorFactory;
import org.apache.activemq.artemis.core.remoting.impl.netty.TransportConstants;
import org.apache.activemq.artemis.core.server.cluster.impl.MessageLoadBalancingType;
import org.apache.activemq.artemis.core.settings.impl.AddressFullMessagePolicy;
import org.apache.activemq.artemis.core.settings.impl.AddressSettings;
import org.jgroups.JChannel;
import org.jgroups.protocols.FD_ALL3;
import org.jgroups.protocols.FRAG2;
import org.jgroups.protocols.JDBC_PING2;
import org.jgroups.protocols.MERGE3;
import org.jgroups.protocols.TCP;
import org.jgroups.protocols.UNICAST3;
import org.jgroups.protocols.pbcast.GMS;
import org.jgroups.protocols.pbcast.NAKACK2;
import org.jgroups.protocols.pbcast.STABLE;
import org.apache.activemq.artemis.core.config.ClusterConnectionConfiguration;
import org.apache.activemq.artemis.core.security.Role;
import org.apache.activemq.artemis.core.server.embedded.EmbeddedActiveMQ;
import org.apache.activemq.artemis.spi.core.security.ActiveMQSecurityManagerImpl;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.artemis.autoconfigure.ArtemisConfigurationCustomizer;
import org.springframework.boot.artemis.autoconfigure.ArtemisProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "spring.artemis.embedded.enabled", havingValue = "true", matchIfMissing = true)
public class EmbeddedArtemisConfig {

    @Value("${artemis.cluster.host}")
    private String host;
    @Value("${artemis.cluster.port}")
    private Integer port;

    @Bean(destroyMethod = "close")
    JChannel discoveryChannel(DataSource dataSource) throws Exception {
        var tcp = new TCP();
        tcp.setBindAddress(InetAddress.getByName(host)).setBindPort(port + 1).setPortRange(0);
        var discovery = new JDBC_PING2().setDataSource(dataSource);
        var reliableMulticast = new NAKACK2().useMcastXmit(false);
        return new JChannel(tcp, discovery, new MERGE3(), new FD_ALL3(), reliableMulticast, new UNICAST3(), new STABLE(), new GMS(), new FRAG2());
    }

    @Bean
    ArtemisConfigurationCustomizer chatBrokerConfiguration(JChannel discoveryChannel) {
        String local = "tcp://" + host + ":" + port;
        return broker -> {
            Map<String, Object> transport = Map.of(
                    TransportConstants.HOST_PROP_NAME, host,
                    TransportConstants.PORT_PROP_NAME, port,
                    TransportConstants.PROTOCOLS_PROP_NAME, "STOMP,CORE");
            broker.addAcceptorConfiguration(new TransportConfiguration(
                    NettyAcceptorFactory.class.getName(), transport, "stomp",
                    Map.of("multicastPrefix", "/topic/", "anycastPrefix", "/queue/")));
            try {
                broker.addConnectorConfiguration("local-core", local);
            } catch (Exception ex) {
                throw new IllegalStateException("Failed to configure Artemis CORE connector", ex);
            }
            var endpoint = new ChannelBroadcastEndpointFactory(discoveryChannel, "artemis-stomp");

            broker.getBroadcastGroupConfigurations()
                    .add(new BroadcastGroupConfiguration()
                    .setName("broadcast")
                    .setConnectorInfos(List.of("local-core"))
                    .setEndpointFactory(endpoint));

            String discoveryGroup = "discovery";
            broker.getDiscoveryGroupConfigurations()
                    .put(discoveryGroup, new DiscoveryGroupConfiguration()
                    .setName(discoveryGroup)
                    .setBroadcastEndpointFactory(endpoint));

            broker.addClusterConfiguration(new ClusterConnectionConfiguration()
                    .setName("cluster")
                    .setConnectorName("local-core")
                    .setDiscoveryGroupName(discoveryGroup)
                    .setMessageLoadBalancingType(MessageLoadBalancingType.ON_DEMAND)
                    .setRetryInterval(1000));
            // 删除默认队列
            broker.getQueueConfigurations().clear();

            // 删除默认地址
            broker.getAddressConfigurations().clear();

            // 取消死信地址和过期消息地址
            broker.getAddressSettings().values().forEach(settings -> {
                settings.setDeadLetterAddress(null);
                settings.setExpiryAddress(null);
            });

            broker.setJMXManagementEnabled(true);

            //内存满载策略,丢弃新消息
            broker.addAddressSetting("#",
                    new AddressSettings()
                            .setAddressFullMessagePolicy(AddressFullMessagePolicy.DROP));
            broker.setSecurityEnabled(false);
        };
    }
}
