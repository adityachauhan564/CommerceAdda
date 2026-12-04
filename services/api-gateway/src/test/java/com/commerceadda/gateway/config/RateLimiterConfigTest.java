package com.commerceadda.gateway.config;

import com.commerceadda.gateway.filter.GatewayJwtAuthWebFilter;
import java.net.InetSocketAddress;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimiterConfigTest {

    private final KeyResolver resolver = new RateLimiterConfig().userOrIpKeyResolver();

    @Test
    void prefersAuthenticatedUserIdOverIp() {
        var exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/orders")
                        .header(GatewayJwtAuthWebFilter.USER_ID_HEADER, "user-123")
                        .header("X-Forwarded-For", "203.0.113.10")
                        .build()
        );
        assertThat(resolver.resolve(exchange).block()).isEqualTo("user:user-123");
    }

    @Test
    void fallsBackToForwardedOrRemoteIpForAnonymousRequests() {
        var forwarded = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/auth/login")
                        .header("X-Forwarded-For", "198.51.100.7, 10.0.0.1")
                        .build()
        );
        assertThat(resolver.resolve(forwarded).block()).isEqualTo("ip:198.51.100.7");

        var direct = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/products")
                        .remoteAddress(new InetSocketAddress("127.0.0.1", 5000))
                        .build()
        );
        assertThat(resolver.resolve(direct).block()).isEqualTo("ip:127.0.0.1");
    }
}
