package app.lyle.gateway;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.factory.AbstractGatewayFilterFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

@Component
public final class ClientRateLimitGatewayFilterFactory
        extends AbstractGatewayFilterFactory<ClientRateLimitGatewayFilterFactory.Config> {

    private static final byte[] REJECTION_BODY = """
            {"error":"rate_limit_exceeded","message":"Too many requests. Try again later."}
            """.getBytes(StandardCharsets.UTF_8);

    public ClientRateLimitGatewayFilterFactory() {
        super(Config.class);
    }

    @Override
    public GatewayFilter apply(Config config) {
        int capacity = config.getCapacity();
        int refillPerSecond = config.getRefillPerSecond();
        if (capacity < 1 || refillPerSecond < 1) {
            throw new IllegalArgumentException("Capacity and refill rate must be positive integers");
        }

        // An expired bucket would already have refilled to capacity.
        Duration idleTimeout = Duration.ofSeconds(Math.max(60, (capacity + (long) refillPerSecond - 1)
                / refillPerSecond));
        Cache<String, TokenBucket> clients = Caffeine.newBuilder()
                .maximumSize(10_000)
                .expireAfterAccess(idleTimeout)
                .build();

        return (exchange, chain) -> {
            InetSocketAddress remote = exchange.getRequest().getRemoteAddress();
            String client = remote == null ? "unknown" : remote.getHostString();
            TokenBucket bucket = clients.get(client,
                    ignored -> new TokenBucket(capacity, refillPerSecond, System::nanoTime));
            long retryAfter = bucket.tryConsume();
            if (retryAfter == 0) {
                return chain.filter(exchange);
            }

            ServerHttpResponse response = exchange.getResponse();
            response.setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
            response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
            response.getHeaders().set(HttpHeaders.RETRY_AFTER, Long.toString(retryAfter));
            response.getHeaders().setCacheControl("no-store");
            return response.writeWith(Mono.just(response.bufferFactory().wrap(REJECTION_BODY)));
        };
    }

    public static final class Config {
        private int capacity = 5;
        private int refillPerSecond = 1;

        public int getCapacity() {
            return capacity;
        }

        public void setCapacity(int capacity) {
            this.capacity = capacity;
        }

        public int getRefillPerSecond() {
            return refillPerSecond;
        }

        public void setRefillPerSecond(int refillPerSecond) {
            this.refillPerSecond = refillPerSecond;
        }
    }
}
