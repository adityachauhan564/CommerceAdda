package com.commerceadda.gateway.config;

import com.commerceadda.gateway.filter.GatewayJwtAuthWebFilter;
import com.commerceadda.gateway.security.GatewayJwtService;
import com.commerceadda.gateway.web.GatewayProblemSupport;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.SecurityWebFiltersOrder;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.context.NoOpServerSecurityContextRepository;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsConfigurationSource;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;

@Configuration
@EnableWebFluxSecurity
public class SecurityConfig {

    @Value("${app.cors.allowed-origins:http://localhost:5173,http://localhost:3000}")
    private List<String> allowedOrigins;

    @Bean
    public SecurityWebFilterChain springSecurityFilterChain(
            ServerHttpSecurity http,
            GatewayJwtService jwtService,
            GatewayProblemSupport problemSupport
    ) {
        return http
                .csrf(ServerHttpSecurity.CsrfSpec::disable)
                .httpBasic(ServerHttpSecurity.HttpBasicSpec::disable)
                .formLogin(ServerHttpSecurity.FormLoginSpec::disable)
                .logout(ServerHttpSecurity.LogoutSpec::disable)
                .securityContextRepository(NoOpServerSecurityContextRepository.getInstance())
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((exchange, authEx) -> problemSupport.writeProblem(
                                exchange,
                                HttpStatus.UNAUTHORIZED,
                                "unauthorized",
                                "Valid Bearer authentication token is required"
                        ))
                        .accessDeniedHandler((exchange, deniedEx) -> problemSupport.writeProblem(
                                exchange,
                                HttpStatus.FORBIDDEN,
                                "forbidden",
                                "You do not have permission to access this resource"
                        ))
                )
                .authorizeExchange(exchanges -> exchanges
                        .pathMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .pathMatchers(
                                "/api/v1/health",
                                "/actuator/health",
                                "/actuator/prometheus",
                                "/v3/api-docs/**",
                                "/swagger-ui.html",
                                "/swagger-ui/**",
                                "/webjars/**"
                        ).permitAll()
                        .pathMatchers(HttpMethod.POST,
                                "/api/v1/auth/register",
                                "/api/v1/auth/login",
                                "/api/v1/auth/refresh",
                                "/api/v1/auth/logout",
                                "/api/v1/webhooks/payments/**"
                        ).permitAll()
                        .pathMatchers(HttpMethod.GET,
                                "/api/v1/products/**",
                                "/api/v1/categories/**",
                                "/api/v1/inventory/products/**",
                                "/api/v1/inventory/availability",
                                "/api/v1/inventory/availability/**"
                        ).permitAll()
                        .pathMatchers("/api/v1/inventory/reservations/**").hasAnyRole("ADMIN", "OPERATIONS", "SYSTEM")
                        .pathMatchers("/api/v1/admin/users/**").hasRole("ADMIN")
                        .pathMatchers("/api/v1/admin/**").hasAnyRole("ADMIN", "OPERATIONS")
                        .pathMatchers("/api/v1/seller/**").hasRole("SELLER")
                        .anyExchange().authenticated()
                )
                .addFilterAt(new GatewayJwtAuthWebFilter(jwtService), SecurityWebFiltersOrder.AUTHENTICATION)
                .build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(allowedOrigins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-Correlation-Id", "Idempotency-Key"));
        config.setExposedHeaders(List.of("X-Correlation-Id", "X-RateLimit-Remaining"));
        config.setAllowCredentials(true);
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
