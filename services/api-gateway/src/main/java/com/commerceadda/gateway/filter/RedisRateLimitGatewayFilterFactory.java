package com.commerceadda.gateway.filter;

import com.commerceadda.gateway.web.GatewayProblemSupport;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.factory.AbstractGatewayFilterFactory;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.cloud.gateway.filter.ratelimit.RedisRateLimiter;
import org.springframework.cloud.gateway.route.Route;
import org.springframework.cloud.gateway.support.ServerWebExchangeUtils;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Delegates token-bucket rate limiting to Spring Cloud Gateway's RedisRateLimiter
 * and renders RFC 7807 ProblemDetail payloads when the rate limit is exceeded.
 */
@Component
public class RedisRateLimitGatewayFilterFactory
        extends AbstractGatewayFilterFactory<RedisRateLimitGatewayFilterFactory.Config> {

    private static final Logger log = LoggerFactory.getLogger(RedisRateLimitGatewayFilterFactory.class);

    private final ObjectProvider<RedisRateLimiter> redisRateLimiterProvider;
    private final KeyResolver keyResolver;
    private final GatewayProblemSupport problemSupport;

    @Value("${app.rate-limit.enabled:true}")
    private boolean rateLimitEnabled;

    public RedisRateLimitGatewayFilterFactory(
            ObjectProvider<RedisRateLimiter> redisRateLimiterProvider,
            KeyResolver keyResolver,
            GatewayProblemSupport problemSupport
    ) {
        super(Config.class);
        this.redisRateLimiterProvider = redisRateLimiterProvider;
        this.keyResolver = keyResolver;
        this.problemSupport = problemSupport;
    }

    @Override
    public GatewayFilter apply(Config config) {
        return (exchange, chain) -> {
            RedisRateLimiter rateLimiter = redisRateLimiterProvider.getIfAvailable();
            if (!rateLimitEnabled || rateLimiter == null) {
                return chain.filter(exchange);
            }

            Route route = exchange.getAttribute(ServerWebExchangeUtils.GATEWAY_ROUTE_ATTR);
            String routeId = route != null ? route.getId() : "default";
            rateLimiter.getConfig().computeIfAbsent(routeId, id -> new RedisRateLimiter.Config()
                    .setReplenishRate(config.getReplenishRate())
                    .setBurstCapacity(config.getBurstCapacity())
                    .setRequestedTokens(config.getRequestedTokens()));

            return keyResolver.resolve(exchange)
                    .defaultIfEmpty("anonymous")
                    .flatMap(key -> rateLimiter.isAllowed(routeId, key))
                    .flatMap(response -> {
                        for (Map.Entry<String, String> header : response.getHeaders().entrySet()) {
                            exchange.getResponse().getHeaders().set(header.getKey(), header.getValue());
                        }
                        if (response.isAllowed()) {
                            return chain.filter(exchange);
                        }
                        return problemSupport.writeProblem(
                                exchange,
                                HttpStatus.TOO_MANY_REQUESTS,
                                "rate-limit-exceeded",
                                "Too many requests. Please slow down and try again shortly."
                        );
                    })
                    .onErrorResume(ex -> {
                        log.warn("Redis rate limiter unavailable for routeId={}; failing open: {}", routeId, ex.getMessage());
                        return chain.filter(exchange);
                    });
        };
    }

    public static class Config {
        private int replenishRate = 20;
        private int burstCapacity = 40;
        private int requestedTokens = 1;

        public int getReplenishRate() {
            return replenishRate;
        }

        public void setReplenishRate(int replenishRate) {
            this.replenishRate = replenishRate;
        }

        public int getBurstCapacity() {
            return burstCapacity;
        }

        public void setBurstCapacity(int burstCapacity) {
            this.burstCapacity = burstCapacity;
        }

        public int getRequestedTokens() {
            return requestedTokens;
        }

        public void setRequestedTokens(int requestedTokens) {
            this.requestedTokens = requestedTokens;
        }
    }
}
