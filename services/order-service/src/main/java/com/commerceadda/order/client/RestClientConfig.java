package com.commerceadda.order.client;

import com.commerceadda.order.config.ClientProperties;
import com.commerceadda.order.web.CorrelationIdFilter;
import java.time.Duration;
import org.slf4j.MDC;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class RestClientConfig {

    @Bean
    public RestClient catalogRestClient(ClientProperties properties) {
        return buildRestClient(properties.catalogUrl(), properties);
    }

    @Bean
    public RestClient cartRestClient(ClientProperties properties) {
        return buildRestClient(properties.cartUrl(), properties);
    }

    @Bean
    public RestClient inventoryRestClient(ClientProperties properties) {
        return buildRestClient(properties.inventoryUrl(), properties);
    }

    @Bean
    public RestClient identityRestClient(ClientProperties properties) {
        return buildRestClient(properties.identityUrl(), properties);
    }

    @Bean
    public RestClient paymentRestClient(ClientProperties properties) {
        return buildRestClient(properties.paymentUrl(), properties);
    }

    private RestClient buildRestClient(String baseUrl, ClientProperties properties) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofMillis(properties.connectTimeoutMs()));
        requestFactory.setReadTimeout(Duration.ofMillis(properties.readTimeoutMs()));

        ClientHttpRequestInterceptor correlationInterceptor = (request, body, execution) -> {
            String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);
            if (correlationId != null && !correlationId.isBlank()) {
                request.getHeaders().set(CorrelationIdFilter.CORRELATION_ID_HEADER, correlationId);
            }
            return execution.execute(request, body);
        };

        return RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .requestInterceptor(correlationInterceptor)
                .build();
    }
}
