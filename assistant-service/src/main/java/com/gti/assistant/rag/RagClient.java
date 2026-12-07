package com.gti.assistant.rag;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import com.gti.assistant.config.AssistantProperties;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Calls rag-service. The instance is looked up through Eureka (DiscoveryClient) on every call and a plain HTTP client
 * is used, so no load-balanced client bean interferes with the Eureka client itself.
 */
@Component
public class RagClient {

    public record Passage(String docId, String title, String source, Integer version, Integer pageFrom,
            Integer pageTo, int chunkFrom, int chunkTo, double score, String header, String text) {
    }

    public record Result(String query, String normalizedQuery, List<String> queriesUsed, boolean grounded,
            double bestScore, List<Passage> passages, List<String> warnings, long latencyMs) {
    }

    public record Filters(String query, String commodity, String category, String country, Integer yearFrom) {
    }

    private final DiscoveryClient discovery;
    private final AssistantProperties props;
    private final RestClient client;

    public RagClient(DiscoveryClient discovery, AssistantProperties props) {
        this.discovery = discovery;
        this.props = props;
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory();
        factory.setReadTimeout(Duration.ofSeconds(props.ragTimeoutSeconds()));
        this.client = RestClient.builder().requestFactory(factory).build();
    }

    public Result search(Filters request) {
        List<ServiceInstance> instances = discovery.getInstances(props.ragServiceId());
        if (instances.isEmpty()) {
            throw new IllegalStateException("No running instance of " + props.ragServiceId() + " in Eureka");
        }
        URI base = instances.get(ThreadLocalRandom.current().nextInt(instances.size())).getUri();
        return client.post().uri(base + "/api/rag/search").body(request).retrieve().body(Result.class);
    }
}