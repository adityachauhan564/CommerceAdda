package com.commerceadda.gateway.web;

import com.commerceadda.gateway.config.SecurityConfig;
import com.commerceadda.gateway.filter.CorrelationIdWebFilter;
import com.commerceadda.gateway.security.GatewayJwtService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.WebFluxTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;

@WebFluxTest(controllers = HealthController.class)
@Import({SecurityConfig.class, GatewayProblemSupport.class, CorrelationIdWebFilter.class})
class HealthControllerTest {

    @Autowired
    private WebTestClient webTestClient;

    @MockitoBean
    private GatewayJwtService gatewayJwtService;

    @Test
    void healthEndpointReturnsUpForCommerceAdda() {
        webTestClient.get()
                .uri("/api/v1/health")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().exists("X-Correlation-Id")
                .expectBody()
                .jsonPath("$.service").isEqualTo("api-gateway")
                .jsonPath("$.platform").isEqualTo("CommerceAdda")
                .jsonPath("$.status").isEqualTo("UP");
    }
}
